package app.memix.core.model.project

/**
 * [coerceIn] for limits that were computed. Rounding can leave [lowest] a hair above [highest] when both mean the same place (a photo that
 * just covers its cell, a divider held on both sides), and `coerceIn` throws on that; here the answer is the middle of the two.
 */
fun Float.coerceInRounded(lowest: Float, highest: Float): Float =
    if (lowest > highest) (lowest + highest) / 2f else coerceIn(lowest, highest)
