"""Budget rules that the design specs state in prose, not in a table row (P5-06a design review, 16 Dec 2026).

Used by build_review_packages.py. If a spec later changes a budget in its table, delete the matching rule here.
"""
import re

# Hindi headlines are set in Teko (docs/ux/localization/TONE.md): they are counted in code points. Every other Hindi string is
# counted at 0.7 of its code points, because vowel signs, viramas and nuktas add no width.
HINDI_HEADLINE = re.compile(r"^(export_progress_title|export_done_title|export_fail_heading|home_hero|create_title|entry_.*_title|.*_empty_title)$")
HINDI_WIDTH_PER_CODE_POINT = 0.7


def budget_for(key, language, table_budget):
    """The budget of [key] in [language]: the spec table's, or the amendment the designer made in prose."""
    if key.startswith("tr_"):
        # P4-08 amendment: every transition name may be up to 20 characters when no single word is long.
        return max(table_budget or 0, 20)
    if language == "hi" and key in ("transition_dur_value", "fx_seconds"):
        return 12
    return table_budget


def effective_length(key, language, code_points):
    """The length to compare with the budget."""
    if language == "hi" and not HINDI_HEADLINE.match(key):
        return int(code_points * HINDI_WIDTH_PER_CODE_POINT + 0.5)
    return code_points
