"""Exercise the notes gate without tagging or publishing a release."""

from pathlib import Path
from tempfile import TemporaryDirectory
import unittest

import check_release_notes as releases


class ReleaseNotesTest(unittest.TestCase):
    def setUp(self):
        temporary = TemporaryDirectory()
        self.addCleanup(temporary.cleanup)
        self.root = Path(temporary.name)
        self.changelog = self.root / "CHANGELOG.md"
        self.note = self.root / releases.NOTES_DIR / "28.txt"
        self.note.parent.mkdir(parents=True)
        self.write(self.root / "gradle.properties", "netlens.versionName=1.8.0\nnetlens.versionCode=28\n")
        self.write(self.changelog, "## [1.8.0] - 2026-12-07\n\n### Fixed\n- A fix.\n")
        self.write(self.note, "A fix.\n")

    def write(self, path: Path, text: str):
        path.write_text(text, encoding="utf-8")

    def test_accepts_matching_tag_and_500_unicode_characters(self):
        self.write(self.note, "é" * 500 + "\n")
        self.assertEqual(("1.8.0", "28"), releases.validate_release_notes(self.root, "v1.8.0"))

    def test_rejects_nonmatching_tag(self):
        with self.assertRaisesRegex(ValueError, "Tag v1.7.0 does not match"):
            releases.validate_release_notes(self.root, "v1.7.0")

    def test_unreleased_does_not_count_as_a_release_entry(self):
        self.write(self.changelog, "## [Unreleased]\n- A fix.\n")
        with self.assertRaisesRegex(ValueError, "exactly one dated section"):
            releases.validate_release_notes(self.root)

    def test_rejects_duplicate_or_invalid_release_headings(self):
        for changelog, message in [
            (self.changelog.read_text() * 2, "exactly one dated section"),
            ("## [1.8.0] - 2026-02-30\n- A fix.\n", "invalid release date"),
            ("## [1.8.0]\n- A fix.\n", "heading must be"),
        ]:
            with self.subTest(changelog=changelog):
                self.write(self.changelog, changelog)
                with self.assertRaisesRegex(ValueError, message):
                    releases.validate_release_notes(self.root)

    def test_rejects_empty_release_even_if_a_different_release_has_entries(self):
        self.write(self.changelog, "## [1.8.0] - 2026-12-07\n\n### Added\n- \n## [1.7.0] - 2026-12-05\n- A fix.\n")
        with self.assertRaisesRegex(ValueError, "at least one release entry"):
            releases.validate_release_notes(self.root)

    def test_rejects_missing_empty_and_oversized_store_notes(self):
        self.note.unlink()
        with self.assertRaisesRegex(ValueError, "Missing store note for version code 28"):
            releases.validate_release_notes(self.root)
        self.write(self.note, " \n")
        with self.assertRaisesRegex(ValueError, "Store note is empty"):
            releases.validate_release_notes(self.root)
        self.write(self.note, "é" * 501)
        with self.assertRaisesRegex(ValueError, "501 characters; limit is 500"):
            releases.validate_release_notes(self.root)

    def test_rejects_ambiguous_or_invalid_version_codes(self):
        properties = self.root / "gradle.properties"
        for codes in ["netlens.versionCode=0\n", "netlens.versionCode=28\nnetlens.versionCode=29\n"]:
            with self.subTest(codes=codes):
                self.write(properties, "netlens.versionName=1.8.0\n" + codes)
                with self.assertRaisesRegex(ValueError, "exactly one valid netlens.versionCode"):
                    releases.validate_release_notes(self.root)


if __name__ == "__main__":
    unittest.main()
