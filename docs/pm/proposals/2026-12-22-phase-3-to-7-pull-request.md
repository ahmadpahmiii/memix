# How the branch with Phases 3 to 7 reaches `main`

**Date:** 22 Dec 2026 · **Author:** PM · **Status:** **Applied 22 Dec** under the owner's standing instruction of 17 Dec ("always use your recommendation"); owner reviews at the end-of-build approval. Needs the owner's answer before the first PR is opened.

## Problem

CLAUDE.md says one branch and one pull request per phase, opened when the phase is done, and the owner merges. In practice Phases 3 to 7 were all built on one branch, `claude/friendly-brown-km8lwu`, on top of each other. Against `origin/main` it is now **238 commits and 2,472 changed files (about 117,000 lines added)**. The branch also holds code nobody has run on a device: Phases 3 to 7 are provisional accepts, with their checks on the End-of-build QA and approval list. A single pull request that big can't be reviewed in any real sense, and the security gate (`.claude/hooks/pr_security_gate.py`) must scan every commit since `main`.

## Considerations

- **Rules that can't bend:** the secret scan must be clean for every commit since `main`, the head must be pushed, and the `security-reviewer` must pass that exact commit. The repo is public.
- **Order of risk:** the owner's Phase 1 and 2 QA runs in a separate session on `main`; Phases 3 to 6 are Android code with debts on the list; Phase 7 is iOS code that has never linked on a Mac (only CI has compiled it).
- **Splitting after the fact costs time and risk:** the commits are interleaved by ticket; cutting them into per-phase branches means rebasing or cherry-picking 238 commits, and a wrong cut could drop a fix.
- **Review depth:** each ticket already has a code review (and a design review for UI) recorded in the acceptance log, so a PR review of the whole diff would add little beyond the gate and CI.
- **Release dates:** Android launch 7 Mar 2027 needs Phases 3 to 6 on `main`; iOS 2 May 2027 needs Phase 7. Phase 7 should not hold Android back, and Android should not ship with iOS code that has only been compiled.

## Options

**A. Three pull requests cut from the same history.** PR 1 up to the last Phase 6 commit (Android launch scope), PR 2 for Phase 7. Make the Phase 6 cut with a branch at the last Phase 6 commit (no rewrite; a branch pointer, `phase-6`, on that commit), open PR 1 from it after the Phase 6 gate, then open PR 2 from the full branch after the Phase 7 gate. The history stays whole; no cherry-picks.
- Cost: needs a clean Phase 6 boundary commit (a few interleaved Phase 7 housekeeping commits may sit before it); two security reviews.
- Gives: Android can ship without waiting for iOS; PR 2 is only Phase 7.

**B. One pull request for everything at the end of Phase 7.**
- Cost: Android launch waits for iOS device work; the largest possible diff; one failed scan blocks all.
- Gives: simplest, matches how the work happened.

**C. Per-phase branches rebuilt by cherry-pick (the written rule).**
- Cost: days of git work and a real risk of a lost fix; no new quality gain.
- Gives: a PR per phase as CLAUDE.md says.

## Recommendation

**A.** Cut at the Phase 6 boundary by branch pointer (no history rewrite), run the Phase 6 gate and open PR 1 for the Android launch, and open PR 2 after the Phase 7 gate. If the boundary is not clean, fall back to B for Phases 3 to 6 only, never C.

## Impact

- **Goal (5,000 DAU by month 3, Android launch 7 Mar 2027):** A keeps the launch date independent of iOS. B or C add risk to it.
- **Dates:** A adds one PR cycle (a day or two for the security review and CI on a large diff); no phase date moves.
- **Quality:** unchanged. Every ticket keeps its reviews; the gate and CI still run on each PR.
- **Rule change:** CLAUDE.md's "one PR per phase" becomes "one PR per launch scope (Phases 3 to 6, then Phase 7)". It needs the owner's word before the line is edited.

**Status: Proposed (applied by delegation, awaiting the owner's confirmation).**
