#!/usr/bin/env python3
"""Builds the website into a folder: python3 site/build.py [out]. Standard library only.

The privacy page and the pictures come from their originals in this repo, so the site cannot
drift from docs/PRIVACY_POLICY.md or from the store screenshots.
"""
import html
import re
import shutil
import sys
from pathlib import Path

BASE = "https://bearyjd.github.io/netlens-android/"
SITE = Path(__file__).resolve().parent
ROOT = SITE.parent
IMAGES = ROOT / "fastlane/metadata/android/en-US/images"


def inline(text: str) -> str:
    text = html.escape(text, quote=False)
    text = re.sub(r"`([^`]+)`", r"<code>\1</code>", text)
    text = re.sub(r"\*\*([^*]+)\*\*", r"<b>\1</b>", text)
    text = re.sub(r"&lt;(https://[^&\s]+)&gt;", r'<a href="\1">\1</a>', text)
    return re.sub(r"\b([\w.]+@[\w.]+\w)\b", r'<a href="mailto:\1">\1</a>', text)


def markdown(source: str) -> str:
    """The Markdown the privacy policy uses. Anything else stops the build instead of looking wrong."""
    out = []
    for block in re.split(r"\n\s*\n", source.strip()):
        lines = block.split("\n")
        if heading := re.fullmatch(r"(#{1,2}) (.+)", block):
            out.append(f"<h{len(heading[1])}>{inline(heading[2])}</h{len(heading[1])}>")
        elif lines[0].startswith("|"):
            rows = [[inline(c.strip()) for c in line.strip("|").split("|")] for line in lines]
            head = "".join(f"<th>{c}</th>" for c in rows[0])
            body = "".join("<tr>" + "".join(f"<td>{c}</td>" for c in r) + "</tr>" for r in rows[2:])
            out.append(f'<div class="scroll"><table><thead><tr>{head}</tr></thead><tbody>{body}</tbody></table></div>')
        elif lines[0].startswith("- "):
            items = re.split(r"\n- ", block[2:])
            out.append("<ul>" + "".join(f"<li>{inline(' '.join(i.split()))}</li>" for i in items) + "</ul>")
        elif re.match(r"[#>*+]|\d+\. |```|\s", block) and not block.startswith("**"):
            raise SystemExit(f"site/build.py cannot render this Markdown: {lines[0]!r}")
        else:
            text = " ".join(block.split())
            dated = re.fullmatch(r"_(.+)_", text)
            out.append(f'<p class="lead">{inline(dated[1])}</p>' if dated else f"<p>{inline(text)}</p>")
    page = "\n".join(out)
    if re.search(r"\]\(|\*\*|`", page):
        raise SystemExit("site/build.py left some Markdown unrendered in the privacy policy")
    return page


def privacy(index: str) -> str:
    policy = markdown((ROOT / "docs/PRIVACY_POLICY.md").read_text(encoding="utf-8"))
    footer = re.search(r"<footer>.*?</footer>", index, re.S)[0]
    logo = re.search(r'<a class="logo".*?</a>', index, re.S)[0].replace('href="#top" id="top"', 'href="index.html"')
    return f"""<!DOCTYPE html>
<html lang="en">
<head>
<meta charset="utf-8">
<title>NetLens privacy policy</title>
<meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="description" content="What the NetLens Android app accesses, stores and sends.">
<meta name="theme-color" content="#2c6155">
<link rel="canonical" href="{BASE}privacy.html">
<link rel="icon" href="img/icon.png">
<link rel="stylesheet" href="style.css">
</head>
<body>
<header class="hero"><div class="in"><nav class="nav" aria-label="Main">{logo}<a href="index.html#tools">Tools</a><a href="index.html#get">Get the app</a></nav></div></header>
<main class="in doc">
{policy}
</main>
{footer}
</body>
</html>
"""


def main() -> None:
    out = Path(sys.argv[1] if len(sys.argv) > 1 else ROOT / "build/site").resolve()
    if out.exists():
        # Only ever clear a folder this script made.
        if not (out / "index.html").exists() and any(out.iterdir()):
            raise SystemExit(f"{out} exists and is not a built site")
        shutil.rmtree(out)
    (out / "img").mkdir(parents=True)
    index = (SITE / "index.html").read_text(encoding="utf-8").replace("{{BASE}}", BASE)
    (out / "index.html").write_text(index, encoding="utf-8")
    (out / "privacy.html").write_text(privacy(index), encoding="utf-8")
    shutil.copy(SITE / "style.css", out)
    shutil.copytree(SITE / "fonts", out / "fonts")
    shutil.copy(IMAGES / "featureGraphic.png", out / "img/feature.png")
    shutil.copy(IMAGES / "icon.png", out / "img/icon.png")
    for name in re.findall(r'src="img/([^"]+)"', index):
        shutil.copy(IMAGES / "phoneScreenshots" / name, out / "img" / name)
    print(f"Built {out}")


if __name__ == "__main__":
    main()
