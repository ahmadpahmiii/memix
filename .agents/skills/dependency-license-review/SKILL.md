---
name: dependency-license-review
description: "Use before adding or upgrading a package, SDK, model, font, media asset, CI action or plugin."
---

# Dependency license review

## Context

Read `AGENTS.md`, `LICENSE`, `GPL-EXCEPTION.md`, `gradle/libs.versions.toml`, `docs/content/publishing.md`, `docs/pm/data-inventory.md`. Resolve paths from the repository root.

## Workflow

1. Identify the current requirement and simpler existing alternative. Locate the direct source, version or digest, transitive changes, affected platforms and distribution boundary.
2. Verify provenance, license text, notices, redistribution terms, advisories, permissions, data flows and age restrictions from official sources. Separate build tools from shipped app code.
3. Check source_url, license_type, license_proof, credit and recorded approval for catalog items. Check bundled fonts, models and credits. Require review of pin changes before use.

## Constraints

No third-party GPL/LGPL or FFmpeg inside the app, unapproved closed SDK, ML Kit GenAI, unlicensed assets or inferred rights from a public URL.

## Deliverables and evidence

Return an inventory with versions, sources, terms, proof locations, advisory status, size/privacy effects, alternatives and allow, hold or reject per item.

## Completion

Only allow evidenced rights, compatible distribution, fulfilled notices and resolved material risks. Record unknowns explicitly.

## Escalation

Hold unclear licenses for owner or legal review. Refer security or data collection changes to independent security review.
