package app.memix.debug

import app.memix.core.domain.sticker.CatalogSticker
import app.memix.core.domain.sticker.CatalogStickerFile
import app.memix.core.domain.sticker.CatalogStickerPack
import app.memix.core.domain.sticker.CatalogStickerSource
import app.memix.core.domain.sticker.StickerFormat
import app.memix.core.model.project.AnimationInfo
import app.memix.core.model.project.FrameTimeline
import app.memix.core.model.project.MediaKind
import app.memix.core.model.project.MediaOrigin
import app.memix.core.model.project.MediaRef
import app.memix.core.model.project.PixelSize
import app.memix.debug.StickerCheckFixture.Motion
import app.memix.debug.StickerCheckFixture.Shape

/**
 * The files of the P4-12a sticker checks and the two fixture packs the Stickers sheet shows in debug builds until P4-15 brings the catalog (spec docs/ux/specs/P4-12-stickers-in-video.md
 * → Fixtures for packs). Drawn in code on first use into `files/debug-media/stickers/`; every file is the app's own work, so there is no license to record.
 */
internal object StickerFixtureFiles {
    private const val FOLDER = "${ExportCheckProject.MEDIA_DIR}/stickers"

    /** The numbered sync reference: 12 frames of 100 ms, the frame number burned in (spec → Measured). */
    const val LOOP_CHECK = "$FOLDER/sticker-loop-check.gif"

    private class Moving(val file: String, val shape: Shape, val rgb: Int, val motion: Motion, val format: StickerFormat, val delaysMs: List<Int>, val loopCount: Int?)

    private val MOVING = listOf(
        // A GIF whose frames ask for 0 ms: the 100 ms rule (spec → Loop).
        Moving("$FOLDER/spinning-star.gif", Shape.STAR, 0xFFD23C, Motion.SPIN, StickerFormat.GIF, List(12) { 0 }, loopCount = 0),
        Moving("$FOLDER/bouncing-ball.gif", Shape.CIRCLE, 0xE55353, Motion.BOUNCE, StickerFormat.GIF, List(10) { 80 }, loopCount = 1),
        Moving("$FOLDER/pulsing-heart.gif", Shape.HEART, 0xFF5A8A, Motion.PULSE, StickerFormat.GIF, List(10) { 100 }, loopCount = 0),
        Moving("$FOLDER/spinning-star.webp", Shape.STAR, 0x3DAE79, Motion.SPIN, StickerFormat.WEBP, List(12) { 100 }, loopCount = 0),
        Moving("$FOLDER/bouncing-ball.webp", Shape.CIRCLE, 0x2BB3F3, Motion.BOUNCE, StickerFormat.WEBP, List(10) { 80 }, loopCount = 0),
        // Variable frame delays: 60, 120, 60, 120 ... ms.
        Moving("$FOLDER/pulsing-heart.webp", Shape.HEART, 0xAA84EB, Motion.PULSE, StickerFormat.WEBP, List(10) { if (it % 2 == 0) 60 else 120 }, loopCount = 0),
    )

    private val STILLS = listOf(
        "thumbs" to (Shape.TRIANGLE to 0xE78E40), "skull" to (Shape.DIAMOND to 0xD8D8D8), "heart" to (Shape.HEART to 0xE5385B), "star" to (Shape.STAR to 0xFFD23C),
        "question" to (Shape.CROSS to 0x2BB3F3), "crown" to (Shape.CROWN to 0xD8AE31), "tear" to (Shape.DROP to 0x5AB0F0), "flame" to (Shape.CIRCLE to 0xE87E2A),
    ).map { (name, look) -> "$FOLDER/$name.png" to look }

    /** The fixture packs, with every file written; null where the platform can't write them (iOS). */
    suspend fun packs(): CatalogStickerSource? {
        val reactions = STILLS.map { (file, look) ->
            if (!writeStill(file, look.first, look.second)) return null
            CatalogSticker(file.substringAfterLast('/').substringBefore('.'), StickerFormat.PNG, animated = false, cachedPath = file)
        }
        val motion = MOVING.map { moving ->
            if (!writeMoving(moving)) return null
            CatalogSticker(moving.file.substringAfterLast('/').substringBefore('.') + "-" + moving.format.code, moving.format, animated = true, cachedPath = moving.file)
        }
        val packs = listOf(
            CatalogStickerPack("fixture-reactions", "Fixture reactions", credit = null, reactions),
            CatalogStickerPack("fixture-motion", "Fixture motion", credit = "Memix fixtures", motion),
        )
        return FixturePacks(packs)
    }

    /** The sync reference as a project's picture: written if missing, measured like an import would. Null where it can't be written. */
    suspend fun loopCheck(): MediaRef? {
        if (!fixtureFileExists(LOOP_CHECK)) {
            val frames = List(12) { StickerCheckFixture.loopFrame(it) }
            if (!writeFixtureFile(LOOP_CHECK, StickerCheckFixture.gif(frames, List(12) { 10 }, loopCount = 0))) return null
        }
        return reference("sticker-loop-check", LOOP_CHECK, List(12) { 100_000L })
    }

    /** The picture of fixture [file] (one of [MOVING] or [STILLS]) as a project's picture, or null where it can't be written. */
    suspend fun reference(file: String): MediaRef? {
        packs() ?: return null
        val moving = MOVING.firstOrNull { it.file == file }
        return reference(file.substringAfterLast('/'), file, moving?.delaysMs?.map { it * 1_000L })
    }

    private fun reference(name: String, path: String, delaysUs: List<Long>?): MediaRef =
        MediaRef(MediaOrigin.CatalogItem("debug-sticker/$name"), MediaKind.IMAGE, cachedCopyPath = path, pixelSize = PixelSize(StickerCheckFixture.SIZE, StickerCheckFixture.SIZE), animation = delaysUs?.let { FrameTimeline(it).info() })

    /** The pictures the two scenes use (spec → QA compares): the sync reference, four moving ones and two stills; null where the files can't be written (iOS). */
    suspend fun sceneMedia(): StickerSceneMedia? {
        val loop = loopCheck() ?: return null
        val star = reference("$FOLDER/spinning-star.gif") ?: return null
        return StickerSceneMedia(
            loop = loop,
            starGif = star,
            ballGif = reference("$FOLDER/bouncing-ball.gif") ?: return null,
            heartGif = reference("$FOLDER/pulsing-heart.gif") ?: return null,
            starWebp = reference("$FOLDER/spinning-star.webp") ?: return null,
            skull = reference("$FOLDER/skull.png") ?: return null,
            crown = reference("$FOLDER/crown.png") ?: return null,
        )
    }

    private suspend fun writeStill(file: String, shape: Shape, rgb: Int): Boolean {
        if (fixtureFileExists(file)) return true
        val png = encodeFixtureFrame(StickerCheckFixture.shape(shape, rgb), FixtureFormat.PNG) ?: return false
        return writeFixtureFile(file, png)
    }

    private suspend fun writeMoving(moving: Moving): Boolean {
        if (fixtureFileExists(moving.file)) return true
        val frames = List(moving.delaysMs.size) { StickerCheckFixture.motionFrame(moving.shape, moving.rgb, moving.motion, it, moving.delaysMs.size) }
        val bytes = when (moving.format) {
            StickerFormat.GIF -> StickerCheckFixture.gif(frames, moving.delaysMs.map { it / 10 }, moving.loopCount)
            StickerFormat.WEBP -> StickerCheckFixture.animatedWebp(frames.map { encodeFixtureFrame(it, FixtureFormat.WEBP_LOSSLESS) ?: return false }, moving.delaysMs, moving.loopCount ?: 0)
            StickerFormat.PNG -> return false
        }
        return writeFixtureFile(moving.file, bytes)
    }

    // The fixture source: every file is on the phone, so a tap lands at once.
    private class FixturePacks(private val packs: List<CatalogStickerPack>) : CatalogStickerSource {
        override suspend fun packs(): List<CatalogStickerPack> = packs

        override suspend fun fileOf(pack: CatalogStickerPack, sticker: CatalogSticker): CatalogStickerFile =
            sticker.cachedPath?.let { CatalogStickerFile.Ready(it) } ?: CatalogStickerFile.Failed

        override fun originOf(pack: CatalogStickerPack, sticker: CatalogSticker): MediaOrigin = MediaOrigin.CatalogItem("debug-sticker/${pack.id}/${sticker.id}")
    }
}

/** The pictures of the `sticker-check` and `sticker-loop-check` scenes. */
internal class StickerSceneMedia(
    val loop: MediaRef,
    val starGif: MediaRef,
    val ballGif: MediaRef,
    val heartGif: MediaRef,
    val starWebp: MediaRef,
    val skull: MediaRef,
    val crown: MediaRef,
)
