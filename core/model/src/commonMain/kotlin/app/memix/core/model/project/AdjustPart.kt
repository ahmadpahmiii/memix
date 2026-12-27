package app.memix.core.model.project

/** The one-slider color tools of both editors, in the order they are shown; sharpen, vignette and fade run from 0 to 1, the rest from -1 to 1. */
enum class AdjustPart(
    val range: ClosedFloatingPointRange<Float>,
    internal val get: (ImageAdjust) -> Float,
    internal val set: (ImageAdjust, Float) -> ImageAdjust,
) {
    BRIGHTNESS(-1f..1f, { it.brightness }, { adjust, v -> adjust.copy(brightness = v) }),
    CONTRAST(-1f..1f, { it.contrast }, { adjust, v -> adjust.copy(contrast = v) }),
    HIGHLIGHTS(-1f..1f, { it.grade.highlights }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(highlights = v)) }),
    SHADOWS(-1f..1f, { it.grade.shadows }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(shadows = v)) }),
    WHITES(-1f..1f, { it.grade.whites }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(whites = v)) }),
    BLACKS(-1f..1f, { it.grade.blacks }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(blacks = v)) }),
    SATURATION(-1f..1f, { it.saturation }, { adjust, v -> adjust.copy(saturation = v) }),
    VIBRANCE(-1f..1f, { it.grade.vibrance }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(vibrance = v)) }),
    WARMTH(-1f..1f, { it.warmth }, { adjust, v -> adjust.copy(warmth = v) }),
    TINT(-1f..1f, { it.grade.tint }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(tint = v)) }),
    FADE(0f..1f, { it.grade.fade }, { adjust, v -> adjust.copy(grade = adjust.grade.copy(fade = v)) }),
    SHARPEN(0f..1f, { it.sharpen }, { adjust, v -> adjust.copy(sharpen = v) }),
    VIGNETTE(0f..1f, { it.vignette }, { adjust, v -> adjust.copy(vignette = v) }),
}

fun ImageAdjust.valueOf(part: AdjustPart): Float = part.get(this)

fun ImageAdjust.with(part: AdjustPart, value: Float): ImageAdjust = part.set(this, value.coerceIn(part.range))

/** [this] with only what differs between [from] and [to] taken from [to]: one tool's change on clips whose other colors differ. */
fun ImageAdjust.withChanges(from: ImageAdjust, to: ImageAdjust): ImageAdjust {
    var changed = AdjustPart.entries.fold(this) { adjust, part -> if (from.valueOf(part) == to.valueOf(part)) adjust else adjust.with(part, to.valueOf(part)) }
    fun grade(change: (ColorGrade) -> ColorGrade) {
        changed = changed.copy(grade = change(changed.grade))
    }
    for (band in ColorBand.entries) if (from.grade.shiftOf(band) != to.grade.shiftOf(band)) grade { it.withShift(band, to.grade.shiftOf(band)) }
    for (channel in CurveChannel.entries) {
        if (from.grade.curves.of(channel) != to.grade.curves.of(channel)) grade { it.copy(curves = it.curves.with(channel, to.grade.curves.of(channel))) }
    }
    for (zone in ToneZone.entries) if (from.grade.wheels.of(zone) != to.grade.wheels.of(zone)) grade { it.copy(wheels = it.wheels.with(zone, to.grade.wheels.of(zone))) }
    return changed
}
