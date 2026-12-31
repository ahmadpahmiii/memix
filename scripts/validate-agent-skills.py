"""Read-only consistency checks for Memix instructions. Run with Python 3.9+."""
import json
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
SKILLS = ROOT / ".agents/skills"
CLAUDE = ROOT / ".claude"
# Each role preloads its first workflow, except security-reviewer which reads it directly.
ROUTES = {
    "backend-engineer": ("backend-supabase", "dependency-license-review"),
    "memix-ux-researcher": ("ux-research",),
    "principal-mobile-engineer": (
        "kmp-architecture", "android-engineering", "ios-engineering", "compose-ui-engineering",
        "media-engineering", "performance-review", "code-review", "engineering-simplicity-review",
    ),
    "product-manager": (
        "product-scope-guard", "memix-product-strategy", "product-validation", "agent-retrospective",
    ),
    "qa-engineer": ("qa-verification", "release-readiness"),
    "security-reviewer": ("security-review",),
    "ux-designer": (
        "ux-design", "ux-research", "design-system-maintenance", "design-quality-review",
        "accessibility-review",
    ),
}
REQUIRED = {name for routes in ROUTES.values() for name in routes}
ALIASES = {
    "android-media-engine": "android-engineering",
    "background-removal": "media-engineering",
    "code-standards": "code-review",
    "content-intake": "backend-supabase",
    "design-tokens": "design-system-maintenance",
    "ios-port": "ios-engineering",
    "media-effect": "media-engineering",
    "memix-architecture": "kmp-architecture",
    "mobile-performance": "performance-review",
    "new-feature": "kmp-architecture",
    "play-release": "release-readiness",
    "product-acceptance": "product-validation",
    "retro": "agent-retrospective",
    "screen-spec": "ux-design",
    "supabase-change": "backend-supabase",
    "ticket-workflow": "product-scope-guard",
}
SECTIONS = ("Context", "Workflow", "Constraints", "Deliverables and evidence",
            "Completion", "Escalation")
errors = []


def fail(path, problem):
    errors.append(f"{path.relative_to(ROOT)}: {problem}")


def read(path):
    if not path.is_file() or not path.resolve().is_relative_to(ROOT):
        fail(path, "missing or external file")
        return ""
    return path.read_text(encoding="utf-8")


def check_links(path, text):
    # Inline repo paths start at root. Markdown links resolve from their own file.
    refs = re.findall(r"`((?:[.\w-]+/)+[.\w/-]*|[A-Z_-]+\.md|[\w.-]+\.kts)`", text)
    links = re.findall(r"\]\(([^)# ]+)", text)
    for folder, targets in ((ROOT, refs), (path.parent, links)):
        for target in targets:
            if target in {"origin/main", "supabase/.env", ".claude/settings.local.json"}:
                continue  # Git ref and deliberately untracked examples in the reviewer checklist
            if target.startswith(("https://", "http://")):
                continue
            resolved = (folder / target).resolve()
            if not resolved.is_relative_to(ROOT) or not resolved.exists():
                fail(path, f"broken reference {target}")


def check_policy(path, text):
    # Sentinels for known regressions, supplemented by manual policy review.
    for pattern in (r"no automated tests in this project", r"no user uploads",
                    r"sync to design canvas", r"claude/friendly-brown", r"7 Mar 2027",
                    r"skip (?:the )?security review", r"self[- ]approve (?:the )?PR",
                    r"(?:always|unconditionally) auto-merge", r"create a new generic UX audit"):
        if re.search(pattern, text, re.I):
            fail(path, f"review conflicting instruction matching {pattern!r}")


def skill(name):
    path = SKILLS / name / "SKILL.md"
    text = read(path)
    check_links(path, text)
    check_policy(path, text)
    # Intentionally narrow YAML subset shared by both clients.
    match = re.fullmatch(r'---\nname: ([a-z0-9]+(?:-[a-z0-9]+)*)\ndescription: ("[^\n]*")\n---\n(.+)',
                         text, re.S)
    if not match or match[1] != name or len(name) > 64:
        fail(path, "expected matching kebab-case name and quoted one-line description")
        return ""
    try:
        description = json.loads(match[2])
    except ValueError:
        fail(path, "invalid description")
        return ""
    if not description.strip() or len(description) > 1024 or "\n" in description:
        fail(path, "empty, multiline or oversized description")
    parts = re.split(r"^## (.+)$", match[3], flags=re.M)
    if tuple(parts[1::2]) != SECTIONS or not all(s.strip() for s in parts[2::2]):
        fail(path, "missing, empty or out-of-order workflow sections")
    elif "`AGENTS.md`" not in parts[2] or not re.search(r"^2\. ", parts[4], re.M):
        fail(path, "missing repository context or numbered steps")
    return description


def adapter(name, target, description, *, ensure_ascii=False):
    command = name in ALIASES
    if command:
        description = f"Compatibility command for {name}. Use {target} for new work."
    flags = "disable-model-invocation: true\n" if command else ""
    extra = ""
    if name == "ticket-workflow":
        extra = "Follow `docs/agents/workflow.md` from intake through phase close.\n"
    elif command:
        extra = f"Use `.agents/skills/{target}/references/{name}.md` for this command.\n"
    quoted = json.dumps(description, ensure_ascii=ensure_ascii)
    return (f"---\nname: {name}\ndescription: {quoted}\n{flags}---\n\n"
            f"Read `AGENTS.md` and follow `.agents/skills/{target}/SKILL.md` from the repository root.\n"
            + extra)


def main():
    entry = ROOT / "CLAUDE.md"
    if read(entry).splitlines()[:1] != ["@AGENTS.md"]:
        fail(entry, "missing canonical import")
    for path in [ROOT / "AGENTS.md", entry, ROOT / "docs/agents/workflow.md"]:
        text = read(path)
        check_policy(path, text)
        check_links(path, text)
    if not SKILLS.is_dir():
        sys.exit("Missing .agents/skills")
    for path in SKILLS.glob("*/references/*.md"):
        body = read(path)
        check_policy(path, body)
        for target in re.findall(r"`(\.agents/skills/[^ `]+)`", body):
            read(ROOT / target)
    names = REQUIRED | {p.name for p in SKILLS.iterdir() if p.is_dir()}
    collisions = names & ALIASES.keys()
    if collisions:
        sys.exit("Canonical skills conflict with Claude aliases: " + ", ".join(sorted(collisions)))
    descriptions = {name: skill(name) for name in sorted(names)}
    mapping = {**{name: name for name in names}, **ALIASES}
    for name, target in sorted(mapping.items()):
        path = CLAUDE / "skills" / name / "SKILL.md"
        text = read(path)
        description = descriptions[target]
        # Older mirrors may use JSON escapes. Keep all other content exact.
        if (text != adapter(name, target, description) and
                text != adapter(name, target, description, ensure_ascii=True)):
            fail(path, f"adapter drift, expected {target}")
        check_links(path, text)
    for path in (CLAUDE / "skills").glob("*/SKILL.md"):
        if path.parent.name not in mapping:
            fail(path, "unmapped Claude skill")
    report = read(ROOT / "docs/agents/migration.md")
    check_links(ROOT / "docs/agents/migration.md", report)
    for name in ROUTES.keys() | ALIASES.keys() | REQUIRED:
        if f"`{name}`" not in report:
            fail(ROOT / "docs/agents/migration.md", f"missing {name}")
    for role, routes in ROUTES.items():
        path = CLAUDE / "agents" / f"{role}.md"
        text = read(path)
        check_links(path, text)
        check_policy(path, text)
        header, separator, body = text.partition("\n---\n")
        if not separator or not header.startswith(f"---\nname: {role}\n"):
            fail(path, "missing role identity or frontmatter boundary")
        workflows = re.findall(r"\.agents/skills/([a-z0-9-]+)/SKILL\.md", body)
        if sorted(workflows) != sorted(routes):
            fail(path, f"expected workflows: {', '.join(routes)}")
        # Accept only the single-item block list used by these role files.
        preload = [] if role == "security-reviewer" else [f"skills:\n  - {routes[0]}"]
        if re.findall(r"^skills:[^\n]*(?:\n[ \t]+[^\n]*)*", header, re.M) != preload:
            fail(path, f"unexpected skills preload for {role}")
        if role not in {"backend-engineer", "principal-mobile-engineer"}:
            if f"guard_paths.py\" {role} " not in text:
                fail(path, "missing role guard")
    settings = json.loads(read(CLAUDE / "settings.json"))
    if not any(hook.get("matcher") == "Bash|mcp__.*create_pull_request" and
               any("pr_security_gate.py" in h.get("command", "") for h in hook["hooks"])
               for hook in settings["hooks"]["PreToolUse"]):
        fail(CLAUDE / "settings.json", "missing PR hook")
    for script in ("guard_paths.py", "pr_security_gate.py"):
        read(CLAUDE / "hooks" / script)
    if errors:
        sys.exit("\n".join(errors))
    print(f"Validated {len(names)} workflows, {len(mapping)} Claude commands and {len(ROUTES)} roles.")


if __name__ == "__main__":
    main()
