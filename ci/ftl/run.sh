#!/usr/bin/env bash
# Only the owner-triggered main workflow can assume the dedicated Test Lab identity.
set -euo pipefail
[[ $PROJECT =~ ^[a-z][a-z0-9-]{4,28}[a-z0-9]$ && $NUMBER =~ ^[0-9]+$ ]]
[[ $MODEL =~ ^[A-Za-z0-9][A-Za-z0-9_.-]*$ && $API =~ ^[0-9]{2}$ && $API -ge 31 ]]
[[ $MODE == check || $MODE == compare ]]
export CLOUDSDK_CORE_PROJECT="$PROJECT"
export CLOUDSDK_CORE_DISABLE_PROMPTS=1

require_unlinked_project() {
  gcloud billing projects describe "$PROJECT" --format=json |
    jq -e --arg project "$PROJECT" '.projectId == $project and .billingEnabled == false
      and (.billingAccountName // "") == ""' >/dev/null || {
        echo 'Billing linked or unverified. Stopping before submission.' >&2
        exit 1
      }
}

require_unlinked_project
test "$(gcloud projects describe "$PROJECT" --format='value(projectNumber)')" = "$NUMBER"
gcloud firebase test android models describe "$MODEL" --format=json |
  jq -e --arg api "$API" '.form == "PHYSICAL" and (.supportedVersionIds | index($api) != null)' >/dev/null ||
  { echo 'Select a physical model and supported API level.' >&2; exit 1; }
echo "Billing unlinked. Physical model $MODEL, API $API." >> "$GITHUB_STEP_SUMMARY"
[[ $MODE == compare ]] || exit 0

default_bucket() {
  local bucket
  bucket=$(gcloud auth print-access-token | sed 's/^/Authorization: Bearer /' |
    curl -fsS -H @- "https://toolresults.googleapis.com/toolresults/v1beta3/projects/$PROJECT/settings" |
    jq -er '.defaultBucket') || return 1
  [[ $bucket =~ ^[a-z0-9][a-z0-9._-]+$ ]] || return 1
  printf '%s' "$bucket"
}

print_junit_failures() {
  local label=$1 output=$2 bucket xml
  bucket=$(default_bucket 2>/dev/null) || return 0
  gcloud storage ls "gs://$bucket/$output/**" > "$label.objects" 2>/dev/null || return 0
  xml=$(grep -F "gs://$bucket/$output/" "$label.objects" | grep -m1 -E '/test_result_[0-9]+\.xml$' || true)
  [[ -n $xml && $xml == "gs://$bucket/$output/"* ]] || return 0
  # Print only JUnit failure summaries; keep raw captures, logcat and device metadata private in Test Lab.
  gcloud storage cat -- "$xml" 2>/dev/null |
    REDACT_PROJECT="$PROJECT" REDACT_NUMBER="$NUMBER" REDACT_BUCKET="$bucket" python3 -c '
import os, re, sys, xml.etree.ElementTree as ET
LIMIT = 1_048_576
raw = sys.stdin.buffer.read(LIMIT + 1)
if len(raw) > LIMIT:
    print("JUnit XML omitted: exceeds 1 MiB limit; inspect full logs in Test Lab.", file=sys.stderr)
    sys.exit(0)
text = raw.decode("utf-8", errors="replace")
if not text.strip():
    sys.exit(0)
def scrub(value, one_line=False):
    if one_line:
        value = " ".join(value.splitlines())
    for key in ("REDACT_PROJECT", "REDACT_NUMBER", "REDACT_BUCKET"):
        token = os.environ.get(key, "")
        if token:
            value = value.replace(token, "<redacted>")
    value = re.sub(r"gs://\S+", "gs://<redacted>", value)
    value = value.replace("::", ": :")
    return value[:300]
try:
    root = ET.fromstring(text)
except ET.ParseError:
    print("JUnit XML omitted: could not parse result XML; inspect full logs in Test Lab.", file=sys.stderr)
    sys.exit(0)
for case in root.iter("testcase"):
    for tag in ("failure", "error"):
        node = case.find(tag)
        if node is None:
            continue
        cls = scrub(case.attrib.get("classname", ""), one_line=True)
        name = scrub(case.attrib.get("name", ""), one_line=True)
        msg = scrub(node.attrib.get("message", ""), one_line=True)
        print(f"JUnit {tag}: {cls}#{name}" + (f" — {msg}" if msg else ""), file=sys.stderr)
        body = [scrub(line) for line in (node.text or "").splitlines() if line.strip()][:25]
        for line in body:
            print("  " + line, file=sys.stderr)
' || true
}

cmp packages/effects-{base,pr40}/fixtures.sha256
for label in base pr40; do
  dir="packages/effects-$label"
  output="memix/$GITHUB_RUN_ID-$GITHUB_RUN_ATTEMPT/$label"
  require_unlinked_project
  set +e
  gcloud firebase test android run --type=instrumentation \
    --app="$dir/androidApp.apk" --test="$dir/baselineprofile.apk" \
    --device="model=$MODEL,version=$API,locale=en,orientation=portrait" \
    --test-targets="class app.memix.baselineprofile.EffectsBenchmark" \
    --environment-variables=androidx.benchmark.output.enable=true \
    --no-auto-google-login --no-record-video --no-performance-metrics --no-use-orchestrator \
    --num-flaky-test-attempts=0 --timeout=8m --results-dir="$output" \
    --directories-to-pull=/sdcard/Android/media/app.memix.baselineprofile
  rc=$?
  set -e
  if [[ $rc -ne 0 ]]; then
    print_junit_failures "$label" "$output" || true
    echo "Test Lab run '$label' failed (exit $rc). Stopping before next execution; inspect full logs in Test Lab." >> "$GITHUB_STEP_SUMMARY"
    exit "$rc"
  fi

  # Keep raw captures, logs and device metadata in Test Lab. Pass auth to curl via stdin.
  bucket=$(default_bucket)
  gcloud storage ls "gs://$bucket/$output/**" > "$label.objects"
  test "$(grep -c -- '-benchmarkData.json$' "$label.objects")" -eq 1
  test "$(grep -c '\.perfetto-trace$' "$label.objects")" -ge 10
  gcloud storage cat "$(grep -- '-benchmarkData.json$' "$label.objects")" > "$label.json"
  # Don't spend the next execution if the first run did not produce usable samples.
  python3 ci/ftl/report.py "$API" "$label.json"
done
python3 ci/ftl/report.py "$API" base.json pr40.json | tee -a "$GITHUB_STEP_SUMMARY"
