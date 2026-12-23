#!/usr/bin/env python3
"""A small Cloudflare R2 (S3 API) client with AWS Signature V4, Python standard library only (P6-07a).

Used by migrate_to_r2.py and, with `--target r2`, by upload_media.py and the intake `load` commands. It does five things:
HEAD, GET, PUT (one request, files are at most 10 MB), list (ListObjectsV2) and nothing else, so a token with Object Read and
Write on the media bucket is enough. It never deletes or overwrites by itself: callers decide (keys are immutable).

Why no boto3: every script in scripts/media/ runs on a bare Python 3.9+ with no pip install, and the owner's Mac has to run
them without setting up an environment. boto3 is maintained and would work too; signing five request types by hand is about
80 lines and was checked in P6-07a against a local S3-compatible server (moto, pip install "moto[server]"): copy, resume, tamper, header drift and --deep cases (recorded in the P6-07a commit messages).

Credentials come from the repo's .env file only (never the process environment, never arguments), and are never printed:
R2_ACCOUNT_ID, R2_ACCESS_KEY_ID, R2_SECRET_ACCESS_KEY, R2_BUCKET, R2_PUBLIC_BASE_URL (a note only: no script reads it).
R2_ENDPOINT is optional and only accepted for http://127.0.0.1 or http://localhost, so a test server can stand in for R2.
"""
import datetime
import hashlib
import hmac
import re
import urllib.error
import urllib.parse
import urllib.request
import xml.etree.ElementTree as ET
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
REGION = "auto"  # R2 accepts "auto" (and us-east-1)
ENV_NAMES = ("R2_ACCOUNT_ID", "R2_ACCESS_KEY_ID", "R2_SECRET_ACCESS_KEY", "R2_BUCKET", "R2_PUBLIC_BASE_URL", "R2_ENDPOINT")
LOCAL_ENDPOINT = re.compile(r"^http://(127\.0\.0\.1|localhost)(:\d+)?$")
ACCOUNT_ID = re.compile(r"^[0-9a-f]{32}$")
BUCKET_NAME = re.compile(r"^[a-z0-9][a-z0-9-]{1,61}[a-z0-9]$")
IMMUTABLE_CACHE_CONTROL = "public, max-age=31536000, immutable"


class NoRedirect(urllib.request.HTTPRedirectHandler):
    """A redirect would re-send signed headers to wherever it points; refuse it."""

    def redirect_request(self, req, fp, code, msg, headers, newurl):
        raise urllib.error.HTTPError(req.full_url, code, f"redirect to {newurl} refused", headers, fp)


OPENER = urllib.request.build_opener(NoRedirect)


def read_env(path):
    values = {}
    if not Path(path).is_file():
        return values
    for line in Path(path).read_text(encoding="utf-8").splitlines():
        line = line.strip()
        if not line or line.startswith("#") or "=" not in line:
            continue
        name, _, value = line.partition("=")
        if name.strip() in ENV_NAMES:
            values[name.strip()] = value.strip().strip("'\"")
    return values


def _hmac(key, text):
    return hmac.new(key, text.encode("utf-8"), hashlib.sha256).digest()


class R2Error(Exception):
    pass


class R2Client:
    def __init__(self, env):
        account, self.bucket = env.get("R2_ACCOUNT_ID", ""), env.get("R2_BUCKET", "")
        self._access, self._secret = env.get("R2_ACCESS_KEY_ID", ""), env.get("R2_SECRET_ACCESS_KEY", "")
        endpoint = env.get("R2_ENDPOINT", "").rstrip("/")
        if endpoint:
            if not LOCAL_ENDPOINT.match(endpoint):
                raise R2Error("R2_ENDPOINT is only accepted for http://127.0.0.1 or http://localhost (a test server).")
            self.endpoint = endpoint
        else:
            if not ACCOUNT_ID.match(account):
                raise R2Error("R2_ACCOUNT_ID in .env must be the 32-character account id (Cloudflare dashboard, R2 overview).")
            self.endpoint = f"https://{account}.r2.cloudflarestorage.com"
        if not BUCKET_NAME.match(self.bucket):
            raise R2Error("R2_BUCKET in .env must be the bucket name (lowercase letters, digits, hyphens).")
        if not self._access or not self._secret:
            raise R2Error("Set R2_ACCESS_KEY_ID and R2_SECRET_ACCESS_KEY in .env (docs/CREDENTIALS.md).")
        self.host = urllib.parse.urlsplit(self.endpoint).netloc

    # ---- signing
    def _sign(self, method, path, query, headers, payload_hash):
        now = datetime.datetime.now(datetime.timezone.utc)
        stamp, day = now.strftime("%Y%m%dT%H%M%SZ"), now.strftime("%Y%m%d")
        headers = {k.lower(): str(v).strip() for k, v in headers.items()}
        headers.update({"host": self.host, "x-amz-date": stamp, "x-amz-content-sha256": payload_hash})
        names = sorted(headers)
        canonical_query = "&".join(f"{urllib.parse.quote(k, safe='-_.~')}={urllib.parse.quote(v, safe='-_.~')}" for k, v in sorted(query.items()))
        canonical = "\n".join([method, path, canonical_query, "".join(f"{n}:{headers[n]}\n" for n in names), ";".join(names), payload_hash])
        scope = f"{day}/{REGION}/s3/aws4_request"
        to_sign = "\n".join(["AWS4-HMAC-SHA256", stamp, scope, hashlib.sha256(canonical.encode()).hexdigest()])
        key = _hmac(_hmac(_hmac(_hmac(("AWS4" + self._secret).encode(), day), REGION), "s3"), "aws4_request")
        signature = hmac.new(key, to_sign.encode(), hashlib.sha256).hexdigest()
        headers["authorization"] = f"AWS4-HMAC-SHA256 Credential={self._access}/{scope}, SignedHeaders={';'.join(names)}, Signature={signature}"
        return headers, canonical_query

    def _request(self, method, key, query=None, headers=None, body=None):
        path = "/" + self.bucket + ("/" + urllib.parse.quote(key, safe="/-_.~") if key else "")
        payload_hash = hashlib.sha256(body or b"").hexdigest()
        signed, canonical_query = self._sign(method, path, query or {}, headers or {}, payload_hash)
        url = self.endpoint + path + ("?" + canonical_query if canonical_query else "")
        request = urllib.request.Request(url, data=body, method=method, headers=signed)
        try:
            with OPENER.open(request, timeout=120) as response:
                return response.status, response.headers, response.read()
        except urllib.error.HTTPError as error:
            return error.code, error.headers or {}, error.read() if error.fp else b""
        except (urllib.error.URLError, TimeoutError, OSError) as error:
            return 0, {}, str(getattr(error, "reason", error)).encode()

    # ---- operations
    def head(self, key):
        """None when the key is absent; else {size, content_type, cache_control, etag, sha256}. Raises R2Error on any other answer."""
        status, headers, _ = self._request("HEAD", key)
        if status == 404:
            return None
        if status != 200:
            raise R2Error(f"HEAD {key}: HTTP {status}{' (check the token and bucket name)' if status in (401, 403) else ''}")
        return {"size": int(headers.get("Content-Length", -1)), "content_type": headers.get("Content-Type"),
                "cache_control": headers.get("Cache-Control"), "etag": (headers.get("ETag") or "").strip('"'),
                "sha256": headers.get("x-amz-meta-sha256")}

    def get(self, key):
        status, _, body = self._request("GET", key)
        if status != 200:
            raise R2Error(f"GET {key}: HTTP {status}")
        return body

    def put(self, key, data, content_type, cache_control=IMMUTABLE_CACHE_CONTROL):
        """One PUT; returns the ETag (the MD5 of the body for a single-part upload). Stores the SHA-256 as metadata."""
        headers = {"Content-Type": content_type, "Cache-Control": cache_control, "x-amz-meta-sha256": hashlib.sha256(data).hexdigest()}
        status, response, body = self._request("PUT", key, headers=headers, body=data)
        if status != 200:
            raise R2Error(f"PUT {key}: HTTP {status} {body[:200].decode('utf-8', 'replace')}")
        return (response.get("ETag") or "").strip('"')

    def list_keys(self, prefix=""):
        """Every key and size in the bucket (ListObjectsV2, paged)."""
        found, token = {}, None
        while True:
            query = {"list-type": "2", "max-keys": "1000"}
            if prefix:
                query["prefix"] = prefix
            if token:
                query["continuation-token"] = token
            status, _, body = self._request("GET", "", query=query)
            if status != 200:
                raise R2Error(f"LIST: HTTP {status}")
            root = ET.fromstring(body)
            ns = {"s": root.tag.split("}")[0].strip("{")} if root.tag.startswith("{") else {}
            find = (lambda node, name: node.find(f"s:{name}", ns)) if ns else (lambda node, name: node.find(name))
            for item in (root.findall("s:Contents", ns) if ns else root.findall("Contents")):
                found[find(item, "Key").text] = int(find(item, "Size").text)
            truncated = find(root, "IsTruncated")
            if truncated is None or truncated.text != "true":
                return found
            token = find(root, "NextContinuationToken").text


def from_env(env_path):
    """An R2Client from the .env file, or an R2Error naming what is missing (never the values)."""
    return R2Client(read_env(env_path))
