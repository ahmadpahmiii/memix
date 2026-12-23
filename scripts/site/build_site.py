#!/usr/bin/env python3
"""Builds the static site in site/ from the PM's Markdown in docs/pm/policy/ (P6-04a). Python 3.9+, standard library only.

    python3 scripts/site/build_site.py                      # writes site/ (committed, so "upload the folder" works)
    python3 scripts/site/build_site.py --check-publish      # also exit 1 while any [PLACEHOLDER], "(unverified ...)" mark or the
                                                            # placeholder publisher ID is still in the output (run before publishing)
    python3 scripts/site/build_site.py --publisher-id pub-1234567890123456 --out /some/dir   # fill the AdMob ID without committing it

Pages: /privacy (privacy-policy.md), /support (support.md), /app-ads.txt (the line in hosting-and-app-ads.md), /, /404.
Placeholders in [SQUARE BRACKETS] and "(unverified ...)" marks are never filled in here: they are shown in an orange box on the
page so nobody publishes one by accident. The PM edits the Markdown; the generator converts a small subset (headings, paragraphs,
bold, italic, inline code, links, bullet and numbered lists, tables, fenced code, HTML comments dropped). No scripts, no external
fonts, no trackers: one stylesheet, system fonts, colors from design/tokens.json (dark neutral, one blue).
"""
import argparse
import html
import re
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
POLICY = ROOT / "docs/pm/policy"
PLACEHOLDER_ID = "pub-0000000000000000"
PAGES = (("privacy", "privacy-policy.md", "Memix privacy policy"), ("support", "support.md", "Memix support"))

CSS = """:root{color-scheme:dark}
*{box-sizing:border-box}
body{margin:0;background:#111111;color:#F2F2F2;font:17px/1.6 system-ui,-apple-system,"Segoe UI",Roboto,"Helvetica Neue",Arial,sans-serif}
header,main,footer{max-width:42rem;margin:0 auto;padding:0 20px}
header{padding-top:20px;padding-bottom:4px;display:flex;justify-content:space-between;align-items:center;border-bottom:1px solid #393939}
header a.brand{padding:10px 0;color:#F2F2F2;font-weight:700;font-size:1.25rem;text-decoration:none;letter-spacing:.02em}
nav a{display:inline-block;padding:12px 0;margin-left:20px}
main{padding-top:24px;padding-bottom:40px}
h1{font-size:1.8rem;line-height:1.25;text-wrap:balance;margin:.4em 0 .6em}
h2{font-size:1.3rem;margin:1.8em 0 .5em}
h3{font-size:1.1rem;margin:1.5em 0 .4em}
p,ul,ol,table,pre{margin:.8em 0}
a{color:#2BB3F3}
a:focus-visible{outline:2px solid #FFFFFF;outline-offset:2px}
li{margin:.3em 0}
code,pre{font-family:ui-monospace,"SFMono-Regular",Menlo,Consolas,monospace;background:#2C2C2C;border-radius:4px}
code{padding:.1em .35em;font-size:.92em}
pre{padding:12px;overflow-x:auto}
pre code{padding:0;background:none}
.table{overflow-x:auto;margin:.8em 0}
table{border-collapse:collapse;width:100%;min-width:30rem;margin:0}
th,td{text-align:left;vertical-align:top;padding:8px 10px;border-bottom:1px solid #393939}
th{background:#1B1B1B;color:#A6A6A6;font-weight:600}
mark.todo{background:#E78E40;color:#111111;padding:.05em .3em;border-radius:3px;font-weight:600}
footer{padding-top:16px;padding-bottom:32px;border-top:1px solid #393939;color:#A6A6A6;font-size:.9rem}
footer a{display:inline-block;padding:4px 0;color:#A6A6A6}
"""

PLACEHOLDER = re.compile(r"\[[^\[\]\n]*(?:[A-Z]{2,}|@DOMAIN)[^\[\]\n]*\](?!\()")
UNVERIFIED = re.compile(r"\(unverified[^)]*\)")


def inline(text):
    parts = re.split(r"(`[^`]+`)", text)
    out = []
    for i, part in enumerate(parts):
        if i % 2:
            out.append(f"<code>{html.escape(part[1:-1])}</code>")
            continue
        s = html.escape(part, quote=False)
        s = PLACEHOLDER.sub(lambda m: f'<mark class="todo">{m.group(0)}</mark>', s)
        s = UNVERIFIED.sub(lambda m: f'<mark class="todo">{m.group(0)}</mark>', s)
        s = re.sub(r"\[([^\]]+)\]\((https://[^)\s]+|mailto:[^)\s]+|/[^)\s]*)\)", r'<a href="\2">\1</a>', s)
        s = re.sub(r"\*\*(.+?)\*\*", r"<strong>\1</strong>", s)
        s = re.sub(r"(?<![\w*])\*([^*\n]+)\*(?![\w*])", r"<em>\1</em>", s)
        out.append(s)
    return "".join(out)


def cells(line):
    return [c.strip() for c in line.strip().strip("|").split("|")]


def markdown(source):
    source = re.sub(r"<!--.*?-->", "", source, flags=re.S)
    lines, out, i = source.split("\n"), [], 0
    while i < len(lines):
        line = lines[i]
        if not line.strip():
            i += 1
        elif line.startswith("```"):
            code = []
            i += 1
            while i < len(lines) and not lines[i].startswith("```"):
                code.append(lines[i])
                i += 1
            i += 1
            out.append(f"<pre><code>{html.escape(chr(10).join(code))}</code></pre>")
        elif re.match(r"#{1,4} ", line):
            level = len(line) - len(line.lstrip("#"))
            out.append(f"<h{level}>{inline(line[level + 1:].strip())}</h{level}>")
            i += 1
        elif line.startswith("|") and i + 1 < len(lines) and re.match(r"\|[\s:|-]+\|?\s*$", lines[i + 1]):
            head = cells(line)
            i += 2
            rows = []
            while i < len(lines) and lines[i].startswith("|"):
                rows.append(cells(lines[i]))
                i += 1
            th = "".join(f"<th>{inline(c)}</th>" for c in head)
            body = "".join("<tr>" + "".join(f"<td>{inline(c)}</td>" for c in r) + "</tr>" for r in rows)
            out.append(f'<div class="table"><table><thead><tr>{th}</tr></thead><tbody>{body}</tbody></table></div>')
        elif re.match(r"(- |\* |\d+\. )", line):
            ordered = bool(re.match(r"\d+\. ", line))
            items = []
            while i < len(lines) and re.match(r"(- |\* |\d+\. )", lines[i]):
                item = re.sub(r"^(- |\* |\d+\. )", "", lines[i])
                i += 1
                while i < len(lines) and lines[i].startswith("  ") and lines[i].strip():  # a wrapped item
                    item += " " + lines[i].strip()
                    i += 1
                items.append(f"<li>{inline(item)}</li>")
            tag = "ol" if ordered else "ul"
            out.append(f"<{tag}>{''.join(items)}</{tag}>")
        else:
            para = [line.strip()]
            i += 1
            while i < len(lines) and lines[i].strip() and not re.match(r"(#{1,4} |- |\* |\d+\. |\||```)", lines[i]):
                para.append(lines[i].strip())
                i += 1
            text = para[0]
            for prev, nxt in zip(para, para[1:]):  # a line starting in bold, or following a fully bold line, starts a new line
                whole_bold = prev.startswith("**") and prev.endswith("**")
                text += ("\n" if nxt.startswith("**") or whole_bold else " ") + nxt
            out.append(f"<p>{inline(text).replace(chr(10), '<br>')}</p>")
    return "\n".join(out)


def page(title, body, description):
    return f"""<!doctype html>
<html lang="en">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<meta name="color-scheme" content="dark">
<meta name="description" content="{html.escape(description)}">
<title>{html.escape(title)}</title>
<link rel="stylesheet" href="/style.css">
</head>
<body>
<header><a class="brand" href="/">Memix</a><nav><a href="/privacy">Privacy</a><a href="/support">Support</a></nav></header>
<main>
{body}
</main>
<footer>Memix: Meme Video &amp; Photo &middot; <a href="/privacy">Privacy policy</a> &middot; <a href="/support">Support</a></footer>
</body>
</html>
"""


def app_ads_line():
    text = (POLICY / "hosting-and-app-ads.md").read_text(encoding="utf-8")
    section = text.split("## app-ads.txt", 1)[1]
    found = re.search(r"```\n(google\.com, pub-\d{16}, DIRECT, [0-9a-f]{16})\n```", section)
    if not found:
        sys.exit("hosting-and-app-ads.md: the app-ads.txt line (a fenced block under '## app-ads.txt') was not found.")
    return found.group(1)


def main():
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("--out", type=Path, default=ROOT / "site")
    parser.add_argument("--publisher-id", help="the AdMob publisher ID (pub-<16 digits>) for app-ads.txt; never commit the output of this")
    parser.add_argument("--check-publish", action="store_true", help="exit 1 if a placeholder or '(unverified)' mark is still in the output")
    args = parser.parse_args()
    if args.publisher_id and not re.fullmatch(r"pub-\d{16}", args.publisher_id):
        sys.exit("--publisher-id must look like pub-1234567890123456")
    args.out.mkdir(parents=True, exist_ok=True)
    written = {}
    written["style.css"] = CSS
    for slug, source, title in PAGES:
        body = markdown((POLICY / source).read_text(encoding="utf-8"))
        written[f"{slug}.html"] = page(title, body, title + " for Android")
    written["index.html"] = page("Memix: Meme Video & Photo", """<h1>Memix: Meme Video &amp; Photo</h1>
<p>Memix is a meme maker for Android: a video meme editor, a photo meme editor, a library of meme sounds, and templates. Everything is made on your phone, and you don't need an account.</p>
<ul><li><a href="/support">Support and common questions</a></li><li><a href="/privacy">Privacy policy</a></li></ul>""", "Memix: Meme Video & Photo, a meme maker for Android")
    written["404.html"] = page("Page not found", """<h1>Page not found</h1>
<p>That page doesn't exist. Try the <a href="/">Memix home page</a>, <a href="/support">support</a> or the <a href="/privacy">privacy policy</a>.</p>""", "Page not found")
    line = app_ads_line()
    if args.publisher_id:
        line = re.sub(r"pub-\d{16}", args.publisher_id, line)
    written["app-ads.txt"] = line + "\n"
    for name, content in written.items():
        (args.out / name).write_text(content, encoding="utf-8", newline="\n")
    print(f"Wrote {len(written)} files to {args.out}: {', '.join(sorted(written))}")

    todo = []
    for name, content in written.items():
        if name.endswith(".html"):
            todo += [f"{name}: {m}" for m in re.findall(r'<mark class="todo">(.*?)</mark>', content)]
    if PLACEHOLDER_ID in written["app-ads.txt"]:
        todo.append(f"app-ads.txt: placeholder publisher ID {PLACEHOLDER_ID}")
    if todo:
        print(f"\n{len(todo)} placeholder(s) still to fill or confirm before publishing:")
        for item in todo:
            print("  " + item)
    return 1 if (todo and args.check_publish) else 0


if __name__ == "__main__":
    sys.exit(main())
