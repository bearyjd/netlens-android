"""Runs the real :core:iperf:generateIperfNotices task against small stand-in source trees.

The task must fail the build when an expected license notice is missing, so an upstream change
cannot silently drop one from the APK. Needs the Android SDK and NDK, like any other Gradle build.
Set GRADLE_ARGS to pass extra options, e.g. GRADLE_ARGS="--offline --max-workers=2".

The task writes into core/iperf/build; the next build regenerates it from the real source.
"""

import os
import re
import shlex
import subprocess
import tempfile
import unittest
from pathlib import Path

ROOT = Path(__file__).resolve().parent.parent
VERSION = re.search(r'val iperfVersion = "([^"]+)"', (ROOT / "core/iperf/build.gradle.kts").read_text())[1]

# Listed here rather than read from the build script, so removing one from the task is noticed.
LICENSE_MARKERS = (
    "Lawrence Berkeley National Laboratory",
    "Dave Gamble",
    "Russ Cox",
    "Lucent Technologies",
    "Eric Jackson",
    "The Regents of the University of California",
    "University of Illinois",
)
DSCP_AUTHORS = ("Markus Friedl", "Damien Miller")
NETBSD_PHRASES = ("Christos Zoulas", "Redistributions in binary form")


class GenerateIperfNoticesTest(unittest.TestCase):
    def run_task(self, license_markers=LICENSE_MARKERS, dscp_authors=DSCP_AUTHORS, netbsd_phrases=NETBSD_PHRASES):
        with tempfile.TemporaryDirectory() as tmp:
            tree = Path(tmp)
            (tree / "src").mkdir()
            (tree / "configure.ac").write_text(f"AC_INIT([iperf],[{VERSION}])\n")
            (tree / "LICENSE").write_text("".join(f"Stand-in notice: {m}\n" for m in license_markers))
            (tree / "src/dscp.c").write_text(f"/* Stand-in header: {', '.join(dscp_authors)} */\n#include <stdio.h>\n")
            # Shaped like the real file: the notice sits between other code and comments.
            (tree / "src/iperf_util.c").write_text(
                "/* stand-in file header */\nint before;\n"
                "/*-\n * Copyright (c) 2011 The NetBSD Foundation, Inc.\n"
                + "".join(f" * {p}\n" for p in netbsd_phrases)
                + " */\nint after; /* trailing comment */\n"
            )
            (tree / "src/iperf_api.c").write_text("/* stand-in */\n")
            return subprocess.run(
                [str(ROOT / "gradlew"), "-p", str(ROOT), ":core:iperf:generateIperfNotices",
                 f"-Piperf.srcDir={tree}", *shlex.split(os.environ.get("GRADLE_ARGS", ""))],
                capture_output=True, text=True, timeout=900,
            )

    def assert_failed_with(self, result, message):
        output = result.stdout + result.stderr
        self.assertNotEqual(0, result.returncode, output)
        self.assertIn(message, output)

    def test_a_complete_tree_succeeds(self):
        # The control: without it, a broken stand-in tree would make the failure cases pass.
        result = self.run_task()
        self.assertEqual(0, result.returncode, result.stdout + result.stderr)
        notices = ROOT / "core/iperf/build/generated/assets/generateIperfNotices/open_source_notices_iperf.txt"
        text = notices.read_text()
        self.assertIn("Stand-in header", text)
        self.assertIn("The NetBSD Foundation", text)
        for phrase in NETBSD_PHRASES:
            self.assertIn(phrase, text)
        # Only the notice is copied out of iperf_util.c, not the code or comments around it.
        for outside in ("stand-in file header", "int before", "int after", "trailing comment"):
            self.assertNotIn(outside, text)

    def test_each_missing_license_marker_fails_the_build(self):
        for missing in LICENSE_MARKERS:
            with self.subTest(missing=missing):
                result = self.run_task(license_markers=[m for m in LICENSE_MARKERS if m != missing])
                self.assert_failed_with(result, f"iperf LICENSE no longer mentions '{missing}'")

    def test_each_missing_dscp_author_fails_the_build(self):
        for missing in DSCP_AUTHORS:
            with self.subTest(missing=missing):
                result = self.run_task(dscp_authors=[a for a in DSCP_AUTHORS if a != missing])
                self.assert_failed_with(result, "dscp.c header changed")

    def test_each_missing_netbsd_phrase_fails_the_build(self):
        for missing in NETBSD_PHRASES:
            with self.subTest(missing=missing):
                result = self.run_task(netbsd_phrases=[p for p in NETBSD_PHRASES if p != missing])
                self.assert_failed_with(result, "iperf_util.c NetBSD notice changed")


if __name__ == "__main__":
    unittest.main()
