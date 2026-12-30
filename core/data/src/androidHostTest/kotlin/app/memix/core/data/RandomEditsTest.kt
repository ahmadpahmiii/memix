package app.memix.core.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.memix.core.data.db.MemixDatabase
import app.memix.core.domain.Analytics
import app.memix.core.domain.AnalyticsEvent
import app.memix.core.domain.AppError
import app.memix.core.domain.EditorTool
import app.memix.core.domain.Outcome
import app.memix.core.domain.media.MediaFiles
import app.memix.core.domain.project.*
import app.memix.core.domain.text.CaptionBlockSize
import app.memix.core.model.project.*
import java.lang.reflect.Proxy
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest

/**
 * Random edits leave a draft that is valid, saves and opens as it is, and can be undone and redone (P6-15). It goes through the app's own edits, edit
 * session, autosave and database. The seeds are fixed: a failure names its seed and step, and comes back every time.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class RandomEditsTest {
    @Test
    fun videoDraftsStayValid() = (1..RUNS).forEach { seed -> check(seed, emptyVideo, ::videoEdit, ::videoProblem) }

    @Test
    fun photoDraftsStayValid() = (1..RUNS).forEach { seed -> check(seed, emptyPhoto, ::photoEdit, ::photoProblem) }

    private fun check(seed: Int, start: Project, edit: (Project, Random, () -> String) -> Project, problem: (Project) -> String?) = runTest {
        val random = Random(seed)
        var lastId = 0
        val newId = { "id-${lastId++}" }
        val driver = JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY).also { MemixDatabase.Schema.create(it) }
        val drafts = repository(driver, StandardTestDispatcher(testScheduler))
        val session = StartEditSessionUseCase(SaveProjectUseCase(drafts, StoppedClock), DeleteProjectUseCase(drafts, noFiles), NoAnalytics, MemeStarts(NoAnalytics), this)(start)
        val states = mutableListOf(start)

        repeat(STEPS) { step ->
            val recorded = session.commit(EditorTool.TRIM) { edit(it, random, newId) }
            val now = session.state.value.project
            if (recorded) states += now else assertEquals(states.last(), now)
            assertEquals(null, problem(now), "seed $seed, step $step")
            assertEquals(now, codec().decode(codec().encode(now)), "seed $seed, step $step: opens as something else")
        }
        states.dropLast(1).asReversed().forEach { session.undo(); assertEquals(it, session.state.value.project, "seed $seed: undo") }
        states.drop(1).forEach { session.redo(); assertEquals(it, session.state.value.project, "seed $seed: redo") }

        session.close()
        advanceUntilIdle()
        val opened = drafts.get(start.id)
        // A draft with nothing left in it is deleted.
        val expected = if (states.last().isEmptyDraft()) Outcome.Failure(AppError.NotFound) else Outcome.Success(states.last())
        assertEquals(expected, if (opened is Outcome.Success) Outcome.Success(opened.value.copy(updatedAtEpochUs = start.updatedAtEpochUs)) else opened, "seed $seed: the saved draft")
        driver.close()
    }

    // The edits of a meme: clips, words, sounds and what the core tools do to them.
    private fun videoEdit(project: Project, random: Random, newId: () -> String): Project {
        val tracks = project.video!!.tracks
        val item = tracks.flatMap { it.items }.randomOrNull(random)?.id.orEmpty()
        val mainClip = project.mainClipIds().randomOrNull(random).orEmpty()
        val atUs = random.nextLong(0, project.videoLengthUs() + SECOND)
        return when (random.nextInt(24)) {
            0, 1, 2 -> project.insertMedia(listOf(media(random)), listOf(newId()), if (random.nextBoolean()) MediaPlace.AfterClipAt(atUs) else MediaPlace.End)
            3, 4 -> project.splitItem(item, atUs, newId())
            5, 6 -> project.trimItem(item, if (random.nextBoolean()) TrimEdge.START else TrimEdge.END, atUs)
            7 -> project.deleteItem(item)
            8 -> project.duplicateItem(item, newId(), newId())
            9 -> project.moveMainClip(mainClip, random.nextInt(-2, 3))
            10 -> project.moveItem(item, atUs, if (random.nextBoolean()) LaneTarget.NewLane else LaneTarget.Lane(tracks.random(random).id), newId())
            11, 12 -> project.addText("POV: Senin 🙃", style, atUs, newId(), newId())
            13 -> project.setTextTransform(item, transform(random))
            14, 15 -> project.addSound(sound, newId(), atUs, newId(), hitUs = random.nextLong(0, SECOND))
            16 -> project.setVolume(item, random.nextFloat() * 2)
            17 -> project.detachAudio(mainClip, newId(), newId())
            18 -> project.addOverlay(media(random), atUs, newId(), newId())
            19 -> project.setClipSpeed(item, listOf(0.25f, 0.5f, 1f, 2f, 4f).random(random), newId())
            20 -> project.setTransition(mainClip, TransitionCatalog.all.random(random).id)
            21 -> project.addEffect(EffectCatalog.all.filter { it.isBuilt }.random(random).id, atUs, newId(), newId())
            22 -> project.setCanvasRatio(ratios.random(random), measure = measure).project
            else -> project.freezePlan(mainClip, atUs)?.let { project.freezeFrame(it, photo, newId(), newId()) } ?: project.setOriginalMuted(random.nextBoolean())
        }
    }

    private fun photoEdit(project: Project, random: Random, newId: () -> String): Project {
        val layer = project.layers().randomOrNull(random)?.id.orEmpty()
        return when (random.nextInt(18)) {
            0, 1 -> project.addImageLayer(photo, newId())
            2, 3 -> project.addTextLayer("Pas gajian vs akhir bulan", style, newId())
            4 -> project.addStickerLayer(photo, newId())
            5 -> project.addBubbleLayer("apa sih", BubbleLook.Default, newId())
            6 -> project.addCensorLayer(newId())
            7 -> project.setLayerTransform(layer, transform(random)).orSame(project)
            8 -> project.setLayerOpacity(layer, random.nextFloat()).orSame(project)
            9 -> project.setLayerLocked(layer, random.nextBoolean())
            10 -> project.setLayerHidden(layer, random.nextBoolean())
            11 -> project.deleteLayer(layer).orSame(project)
            12 -> project.duplicateLayer(layer, newId())
            13 -> (if (random.nextBoolean()) project.moveLayerUp(layer) else project.moveLayerDown(layer)).orSame(project)
            14 -> project.setPhotoFormat(formats.random(random), newId()).project
            15 -> project.setPanelsLayout(random.nextInt(2, 7), PanelFamily.entries.random(random)).project
            16 -> project.setCellPhoto(random.nextInt(0, 6), photo)
            else -> project.setPhotoCanvasRatio(ratios.random(random), measure = measure).project
        }
    }

    /** What is wrong with a video draft by the rules in VideoTimeline.kt and TimelineItem.kt; null is nothing. */
    private fun videoProblem(project: Project): String? {
        val tracks = project.video!!.tracks
        val items = tracks.flatMap { it.items }
        val main = tracks.filter { it.kind == TrackKind.MAIN_VIDEO }
        if (main.size != 1) return "${main.size} main tracks"
        if (tracks.distinctBy { it.id }.size != tracks.size || items.distinctBy { it.id }.size != items.size) return "an id is used twice"
        var endUs = 0L
        main.single().items.sortedBy { it.startUs }.forEach { clip ->
            if (clip.startUs != endUs) return "main clip ${clip.id} starts at ${clip.startUs}, the one before ends at $endUs"
            endUs = clip.startUs + clip.durationUs
        }
        tracks.forEach { track ->
            track.items.sortedBy { it.startUs }.zipWithNext().firstOrNull { (a, b) -> a.startUs + a.durationUs > b.startUs }?.let { return "${it.first.id} and ${it.second.id} overlap on a ${track.kind} track" }
            track.items.firstOrNull { !track.kind.holds(it) }?.let { return "${it.id} is on a ${track.kind} track" }
        }
        return items.firstNotNullOfOrNull { item ->
            when {
                item.startUs < 0 || item.durationUs <= 0 -> "${item.id} plays from ${item.startUs} for ${item.durationUs}"
                item is MediaClip && !item.source.has(item.trimInUs, item.trimOutUs) -> "${item.id} is trimmed to ${item.trimInUs}..${item.trimOutUs}"
                item is AudioClip && !item.source.has(item.trimInUs, item.trimOutUs) -> "${item.id} is trimmed to ${item.trimInUs}..${item.trimOutUs}"
                else -> null
            }
        }
    }

    private fun photoProblem(project: Project): String? {
        val layers = project.layers()
        return when {
            layers.distinctBy { it.id }.size != layers.size -> "an id is used twice"
            layers.any { it.opacity !in 0f..1f } -> "a layer has opacity ${layers.first { it.opacity !in 0f..1f }.opacity}"
            project.canvas.widthPx <= 0 || project.canvas.heightPx <= 0 -> "the canvas is ${project.canvas.widthPx} x ${project.canvas.heightPx}"
            else -> (project.photo?.format as? PanelsFormat)?.let { panels ->
                val cells = PanelLayouts.all.first { it.id == panels.layout }.cellCount
                if (panels.cells.size == cells) null else "${panels.cells.size} cells in ${panels.layout}"
            }
        }
    }

    private fun TrackKind.holds(item: TimelineItem) = when (this) {
        TrackKind.MAIN_VIDEO, TrackKind.OVERLAY -> item is MediaClip
        TrackKind.TEXT -> item is TextItem
        TrackKind.STICKER -> item is StickerItem
        TrackKind.MEME_SOUND, TrackKind.AUDIO -> item is AudioClip
        TrackKind.EFFECT -> item is EffectItem
    }

    private fun MediaRef.has(inUs: Long, outUs: Long) = inUs in 0..<outUs && (kind == MediaKind.IMAGE || outUs <= durationUs!!)

    private fun LayerEdit.orSame(project: Project) = (this as? LayerEdit.Edited)?.project ?: project

    private fun transform(random: Random) = Transform(random.nextFloat() * 2 - 0.5f, random.nextFloat() * 2 - 0.5f, 0.25f + random.nextFloat() * 4, random.nextFloat() * 360 - 180)

    private fun media(random: Random) = if (random.nextInt(3) == 0) photo else video

    private companion object {
        const val RUNS = 100
        const val STEPS = 60
        const val SECOND = 1_000_000L
        val photo = MediaRef(MediaOrigin.GalleryUri("content://photo"), MediaKind.IMAGE, "media/photo.jpg", pixelSize = PixelSize(1200, 900), hasAudio = false)
        val video = MediaRef(MediaOrigin.GalleryUri("content://video"), MediaKind.VIDEO, "media/video.mp4", 12_400_000, PixelSize(1080, 1920), hasAudio = true)
        val sound = MediaRef(MediaOrigin.CatalogItem("sound"), MediaKind.AUDIO, "sounds/sound.m4a", 2_300_000)
        val style = CaptionCatalog.defaultStyle
        val ratios = CanvasRatio.entries - CanvasRatio.CUSTOM
        val formats = listOf(null, ClassicFormat, CaptionBarFormat, DemotivationalFormat, BubblesFormat, PanelsFormat("cols-2", listOf(0.5f), List(2) { PanelCell() }))
        // The phone measures words with its own fonts; the rules don't depend on the exact size.
        val measure = CaptionBlockMeasure { text, _, widthPx, _, _ -> CaptionBlockSize(widthPx * 0.8f, 40f + text.length) }
        val emptyVideo = Project(
            "video", ProjectType.VIDEO, "Video", Canvas(CanvasRatio.RATIO_9_16, 1080, 1920, CanvasBackground.Blur),
            video = VideoTimeline(listOf(Track("main", TrackKind.MAIN_VIDEO, emptyList()))), createdAtEpochUs = 1, updatedAtEpochUs = 1,
        )
        val emptyPhoto = Project(
            "photo", ProjectType.PHOTO, "Photo", Canvas(CanvasRatio.RATIO_1_1, 1080, 1080, CanvasBackground.Solid(ArgbColor(0xFFFFFFFF))),
            photo = PhotoScene(emptyList()), createdAtEpochUs = 1, updatedAtEpochUs = 1,
        )
    }

    // Only asked to delete the folder of an emptied draft; there are no files here.
    private val noFiles = Proxy.newProxyInstance(javaClass.classLoader, arrayOf(MediaFiles::class.java)) { _, _, _ -> } as MediaFiles

    private object StoppedClock : Clock {
        override fun now() = Instant.fromEpochSeconds(1)
    }

    private object NoAnalytics : Analytics {
        override fun log(event: AnalyticsEvent) = Unit
        override fun setCollectionEnabled(enabled: Boolean) = Unit
    }
}
