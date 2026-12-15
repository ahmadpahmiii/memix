# Localization files

`GLOSSARY.md` (terms), `TONE.md` (voice and budgets), `known-fixes.md` (every string change, with reasons), `store-listing-*.md` (Play listing text), `REVIEW-P5-06a.md` (design review), and `review/` (one CSV and one cover note per language for the native reviewers).

**`review/` is generated.** Rebuild it with `python3 -I scripts/l10n/build_review_packages.py` (`--check` to test without writing); see TECHNICAL_DESIGN -> Translation check. Missing or untranslated strings are caught by `./gradlew checkTranslations`.
