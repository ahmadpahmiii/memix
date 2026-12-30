package app.memix.core.domain.project

import app.memix.core.domain.image.FaceLines
import app.memix.core.domain.image.Place
import app.memix.core.model.project.ArgbColor
import app.memix.core.model.project.FaceShape
import app.memix.core.model.project.ImageEdit
import app.memix.core.model.project.Lamp
import app.memix.core.model.project.LightLook
import app.memix.core.model.project.PhotoLight
import app.memix.core.model.project.PixelSize
import app.memix.core.model.project.shownSize
import app.memix.core.model.project.toFile
import app.memix.core.model.project.toShown

/*
 * The Light tool's edits (L-66, spec docs/ux/specs/L-66-light.md). Pure functions like every edit.
 */

/** The ready-made [look] on a [picture] with [faces] in it: its lamps stand around the biggest face this edit shows, or around the middle when there is none. */
fun ImageEdit.lightOf(look: LightLook, faces: List<FaceShape>, picture: PixelSize): PhotoLight {
    val shown = shownSize(picture)
    val face = faces.filter { showsFace(it, picture) }.map { FaceLines(it, this, shown.widthPx, shown.heightPx) }.filter { it.isUsable }.maxByOrNull { it.halfHeight }
    val middle = face?.at(0f, 0f) ?: Place(shown.widthPx / 2f, shown.heightPx / 2f)
    val step = face?.halfHeight ?: (shown.shortSidePx * STEP_WITHOUT_FACE)
    val lamps = look.lamps.map { lampAt((middle.x + it.right * step) / shown.widthPx, (middle.y + it.down * step) / shown.heightPx, ArgbColor(it.color), picture) }
    return PhotoLight(look.id, lamps, look.strength, look.reach, look.dark, faces)
}

/** Where [lamp] is on the [picture] this edit shows, from 0 to 1 across and down; a little less or more when it stands beside it. */
fun ImageEdit.shownPlaceOf(lamp: Lamp, picture: PixelSize): PicturePoint {
    val shown = shownSize(picture)
    return toShown(listOf(lamp.x, lamp.y), shown.widthPx, shown.heightPx).let { PicturePoint(it[0] / shown.widthPx, it[1] / shown.heightPx) }
}

/** This light with lamp number [number] at ([u], [v]) of the [picture] that [edit] shows. */
fun PhotoLight.withLampAt(number: Int, u: Float, v: Float, edit: ImageEdit, picture: PixelSize): PhotoLight =
    copy(lamps = lamps.mapIndexed { at, lamp -> if (at == number) edit.lampAt(u, v, lamp.color, picture) else lamp })

fun PhotoLight.withLampColor(number: Int, color: ArgbColor): PhotoLight = copy(lamps = lamps.mapIndexed { at, lamp -> if (at == number) lamp.copy(color = color) else lamp })

private fun ImageEdit.lampAt(u: Float, v: Float, color: ArgbColor, picture: PixelSize): Lamp {
    val shown = shownSize(picture)
    val (x, y) = toFile(u.coerceIn(LAMP_ROOM) * shown.widthPx, v.coerceIn(LAMP_ROOM) * shown.heightPx, shown.widthPx, shown.heightPx)
    return Lamp(x, y, color)
}

/** How far beside the photo a lamp may stand: far enough to light one side of a face that fills it. */
val LAMP_ROOM = -0.25f..1.25f
private const val STEP_WITHOUT_FACE = 0.3f
