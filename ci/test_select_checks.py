"""Infrastructure tests for the CI job selector. Run with python3 ci/test_select_checks.py."""
import subprocess
import unittest
from unittest.mock import patch

from select_checks import jobs_for, select


class SelectionTest(unittest.TestCase):
    def test_consumers(self):
        cases = {
            "": ["README.md", "docs/PRD.md", "design/tokens.json", "site/index.html",
                 ".agents/skills/example/SKILL.md", ".claude/settings.json",
                 "scripts/validate-agent-skills.py"],
            "database": ["supabase/migrations/001.sql", "supabase/checks/run.sh",
                         "content/intake/fixtures/load.sql", "supabase/functions/account/index.ts"],
            "android": ["androidApp/src/main/AndroidManifest.xml", "baselineprofile/src/main/A.kt",
                        "engine/video/src/androidMain/A.kt", "core/data/src/androidHostTest/A.kt",
                        "l10n/allow-same-as-english.txt"],
            "ios": ["iosApp/iosApp/iOSApp.swift", "composeApp/src/iosMain/A.kt",
                    "ci/check-kernels.swift", "engine/video/kernels/blend.cikernel"],
            "android ios": ["core/data/src/commonMain/A.sq", "feature/home/src/commonMain/A.kt",
                            "androidApp/build.gradle.kts", "gradle/libs.versions.toml",
                            "androidApp/license-config/bundled-notices.json",
                            "iosApp/Info.plist", "iosApp/iosApp/id.lproj/InfoPlist.strings",
                            "engine/video/kernels/shared_effect.cikernel",
                            "engine/segmentation/src/androidMain/resources/memix/model.task"],
            "android ios database": [".github/workflows/ci.yml", "scripts/check-secrets.sh",
                                     "ci/select_checks.py", "unknown/input"],
        }
        for expected, paths in cases.items():
            for path in paths:
                with self.subTest(path=path):
                    self.assertEqual(jobs_for(path), set(expected.split()))

    @patch("select_checks.subprocess.check_output")
    def test_range_and_union(self, diff):
        diff.return_value = b"docs/notes\nwith space.md\0iosApp/A.swift\0supabase/checks/run.sh\0"
        for event, span in [("pull_request", "a...b"), ("push", "a..b")]:
            self.assertEqual(select(event, "a", "b"), {"ios", "database"})
            diff.assert_called_with(["git", "diff", "--name-only", "--no-renames", "-z", span, "--"])

    @patch("select_checks.subprocess.check_output")
    def test_full_run(self, diff):
        full = {"android", "ios", "database"}
        self.assertEqual(select("workflow_dispatch", None, None), full)
        self.assertEqual(select("push", "", "b"), full)
        diff.assert_not_called()
        for output in (b"", b"docs/truncated"):
            diff.return_value = output
            self.assertEqual(select("push", "a", "b"), full)
        diff.side_effect = subprocess.CalledProcessError(1, "git")
        self.assertEqual(select("pull_request", "a", "b"), full)


if __name__ == "__main__":
    unittest.main()
