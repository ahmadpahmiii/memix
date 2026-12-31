---
name: design-quality-review
description: "Use for independent review of a proposed or built UI change against user tasks, evidence and Memix tokens."
---

# Design quality review

## Context

Read `AGENTS.md`, `docs/DESIGN_SYSTEM.md`, `design/tokens.json`, `docs/ux/specs/`, `docs/ux/reviews/`, `docs/ux/UX_AUDIT.md`, `docs/ux/UX_BACKLOG.md`. Resolve paths from the repository root.

## Workflow

1. Start with the specific job and evidence. Trace entry, hierarchy, information architecture, discoverability, one-handed interaction, undo and actual saved output. Ask what task becomes harder if each component disappears.
2. Compare adjacent screens, spacing, type, alignment, icon family, component behavior, touch targets and platform conventions. Check tokens and primary versus selected states.
3. Inspect default, empty, loading, error, disabled, success, long text and denied access on relevant widths. Pair with accessibility-review. Separate what screenshots show from gestures or assistive behavior that need a running build.
4. Reject gratuitous gradients, shadows, borders, glass effects, random icons, nested cards, decorative clutter and generic layouts that ignore the system. Require evidence of a measurable task benefit for added complexity.

## Constraints

Review independently of implementation. No restyling to taste, invented problems or generic audit. Label preferences separately from usability evidence.

## Deliverables and evidence

Give Approved, Approved with polish or Changes requested in the ticket review. For each finding attach state, screenshot or file, token/spec reference, user impact, severity, smallest fix and recheck.

## Completion

Every affected state is accounted for. Leave approval pending when evidence is insufficient. Recheck fixes against the same job.

## Escalation

Block broken tasks or accessibility failures. Route spec conflicts to design and unsupported assumptions to UX-06 where relevant.
