"""Validate release notes for the version in gradle.properties."""

from __future__ import annotations

import argparse
from datetime import date
from pathlib import Path
import re
import sys


ROOT = Path(__file__).resolve().parents[1]
NOTES_DIR = Path("fastlane/metadata/android/en-US/changelogs")
STORE_NOTE_LIMIT = 500


def property_value(properties: str, key: str, pattern: str) -> str:
    values = re.findall(rf"^{re.escape(key)}=(.*)$", properties, re.MULTILINE)
    if len(values) != 1 or not re.fullmatch(pattern, values[0]):
        raise ValueError(f"gradle.properties needs exactly one valid {key}")
    return values[0]


def validate_release_notes(root: Path, tag: str | None = None) -> tuple[str, str]:
    properties = (root / "gradle.properties").read_text(encoding="utf-8")
    version = property_value(properties, "netlens.versionName", r"[0-9]+\.[0-9]+\.[0-9]+")
    code = property_value(properties, "netlens.versionCode", r"[1-9][0-9]*")
    if tag is not None and tag != f"v{version}":
        raise ValueError(f"Tag {tag} does not match gradle.properties (v{version})")

    changelog = (root / "CHANGELOG.md").read_text(encoding="utf-8")
    headings = list(re.finditer(r"^## +(.+)$", changelog, re.MULTILINE))
    prefix = f"[{version}]"
    matches = [
        index for index, heading in enumerate(headings)
        if heading.group(1).strip().startswith(prefix)
    ]
    if len(matches) != 1:
        raise ValueError(f"CHANGELOG.md needs exactly one dated section for {version}")
    index = matches[0]
    heading = headings[index]
    match = re.fullmatch(re.escape(prefix) + r" - ([0-9]{4}-[0-9]{2}-[0-9]{2})", heading.group(1).strip())
    if match is None:
        raise ValueError(f"CHANGELOG.md heading must be '## [{version}] - YYYY-MM-DD'")
    try:
        date.fromisoformat(match.group(1))
    except ValueError as error:
        raise ValueError(f"CHANGELOG.md has an invalid release date for {version}") from error
    end = headings[index + 1].start() if index + 1 < len(headings) else len(changelog)
    entries = changelog[heading.end():end]
    if not re.search(r"^[ \t]*-[ \t]+\S", entries, re.MULTILINE):
        raise ValueError(f"CHANGELOG.md section {version} needs at least one release entry")

    path = NOTES_DIR / f"{code}.txt"
    try:
        note = (root / path).read_text(encoding="utf-8").rstrip("\n")
    except FileNotFoundError as error:
        raise ValueError(f"Missing store note for version code {code}: {path}") from error
    if not note.strip():
        raise ValueError(f"Store note is empty: {path}")
    if len(note) > STORE_NOTE_LIMIT:
        raise ValueError(f"Store note has {len(note)} characters; limit is {STORE_NOTE_LIMIT}: {path}")
    return version, code


def main() -> int:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--tag", help="Also require this tag to match the version (for example v1.7.0)")
    args = parser.parse_args()
    try:
        version, code = validate_release_notes(ROOT, args.tag)
    except (OSError, ValueError) as error:
        print(f"Release notes check failed: {error}", file=sys.stderr)
        return 1
    print(f"Release notes verified for v{version} (version code {code})")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
