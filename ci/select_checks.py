"""Select CI jobs from the complete PR or push diff. Run from the repo root."""
import os
import subprocess
import sys

MOBILE = {"android", "ios"}
ALL = MOBILE | {"database"}


def jobs_for(path):
    # CI, unfamiliar inputs and changes to the selector itself take the safe path.
    if path == "ci/check-kernels.swift":
        return {"ios"}
    if path.startswith((".github/", "ci/")) or path == "scripts/check-secrets.sh":
        return ALL
    if path.startswith(("supabase/", "content/intake/", "scripts/media/")):
        return {"database"}

    # Both notice generators scan model assets in all source sets. iOS also
    # consumes Android's notices and dependency metadata. Android checks strings.
    if path.endswith((".tflite", ".task", ".bin", ".gradle.kts", ".gradle")):
        return MOBILE
    if path.startswith("engine/video/kernels/"):
        return MOBILE if path.startswith("engine/video/kernels/shared_") else {"ios"}
    if path.startswith("androidApp/license-config/"):
        return MOBILE
    if path.startswith("iosApp/"):
        if path == "iosApp/Info.plist" or path.endswith("/InfoPlist.strings"):
            return MOBILE
        return {"ios"}
    if path.startswith(("androidApp/", "baselineprofile/", "l10n/", "scripts/l10n/")):
        return {"android"}
    if path.startswith(("composeApp/", "core/", "engine/", "feature/", "platform/")):
        if "/src/androidMain/" in path or "/src/androidHostTest/" in path:
            return {"android"}
        if "/src/iosMain/" in path:
            return MOBILE if "/composeResources/values" in path or "/res/values" in path else {"ios"}
        return MOBILE
    if path.startswith(("gradle/", "build-logic/")) or path in {"gradlew", "gradlew.bat", "gradle.properties"}:
        return MOBILE

    # These have no build or database consumers. The cheap checks still run.
    if path.startswith(("docs/", "design/", "site/", "content/", ".agents/", ".claude/", "scripts/site/")):
        return set()
    if path == "scripts/validate-agent-skills.py" or ("/" not in path and path.endswith(".md")):
        return set()
    return ALL


def select(event, base, head):
    if event not in {"pull_request", "push"} or not base or not head:
        return ALL
    # Keep both sides of moves, even across platforms. NUL separates Git paths
    # containing whitespace or newlines. No API pagination or path filter limit.
    span = f"{base}...{head}" if event == "pull_request" else f"{base}..{head}"
    try:
        paths = subprocess.check_output(
            ["git", "diff", "--name-only", "--no-renames", "-z", span, "--"]
        )
    except subprocess.CalledProcessError:
        print("Could not compare revisions. Running all jobs.", file=sys.stderr)
        return ALL
    if not paths or not paths.endswith(b"\0"):
        return ALL
    jobs = set()
    for path in paths[:-1].split(b"\0"):
        jobs.update(jobs_for(os.fsdecode(path)))
    return jobs


if __name__ == "__main__":
    selected = select(os.environ["GITHUB_EVENT_NAME"], os.environ.get("BASE_SHA"), os.environ.get("HEAD_SHA"))
    for job in sorted(ALL):
        print(f"{job}={'true' if job in selected else 'false'}")
