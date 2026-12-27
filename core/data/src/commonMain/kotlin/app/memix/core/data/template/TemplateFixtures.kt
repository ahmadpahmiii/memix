package app.memix.core.data.template

import app.memix.core.data.catalog.CatalogUnreachableException
import app.memix.core.model.catalog.LocalizedText
import app.memix.core.model.template.CaptionSlotSpec
import app.memix.core.model.template.EffectCueSpec
import app.memix.core.model.template.KeyingSpec
import app.memix.core.model.template.MediaSlotSpec
import app.memix.core.model.template.SlotMedia
import app.memix.core.model.template.SoundCueSpec
import app.memix.core.model.template.Template
import app.memix.core.model.template.TemplateCatalog
import app.memix.core.model.template.TemplateCategory
import app.memix.core.model.template.TemplateKind
import app.memix.core.model.template.TemplateSpec

/**
 * Templates that exist only in builds with the hand-check hooks (`initKoin(handChecks = true)`: debug and benchmark; the
 * binding is in `handCheckModule`), so the Templates screen and the slot fill can be run with no live catalog rows
 * (spec P4-05 → Scope; P4-15a's loader names the same mechanism). Release builds bind nothing and never see them.
 *
 * A fixture shows only when the catalog has nothing to say: the live answer is empty, or this build has no Supabase
 * settings. A network failure is not covered up, so the offline states stay testable in a build that has the settings.
 */
interface TemplateFixtures {
    val categories: List<TemplateCategory>
    val templates: List<Template>

    /**
     * The phone's file for a fixture [path] (`fixtures/templates/...`), relative to the app's files directory, once the files are in place
     * (the first call puts them there); null for a path that is not a fixture file or on a platform that has none.
     */
    suspend fun localFile(path: String): String?

    /** The address of fixture [path] for the poster and preview players, or null; the live rows' addresses are built from `media_base_url` instead. */
    fun addressOf(path: String): String?
}

/** The phone's side of the fixtures: where their files are written and how a player reaches them. Implemented in the composition root. */
interface TemplateFixtureFiles {
    /** Writes every fixture file that is missing; false where the platform has none. */
    suspend fun prepare(): Boolean

    /** The folder of the files, relative to the app's files directory. */
    val folder: String

    /** The `file:` address of [folder], without a trailing slash. */
    val urlRoot: String
}

private val FIXTURE_NAME_ROOT = "fixtures/templates/"

/**
 * The three original fixture templates of P4-05b, every word and file the team's own work (license `own`, `own:fixture`):
 * a 2-slot preset (two clips, a caption, a sound cue at 1.2 s and a zoom punch at the cut, 6 s), a green screen overlay (the template's
 * video has a flat green area) and a photo format with one photo slot and two captions. Their poster, preview and overlay files are
 * bundled in the debug app and written to `files/debug-media/templates/` on first use ([TemplateFixtureFiles]).
 */
class DebugTemplateFixtures(private val files: TemplateFixtureFiles) : TemplateFixtures {
    override val categories: List<TemplateCategory> = listOf(
        TemplateCategory("template_video_fixture", text("Fixtures", "Fixture", "Fixtures", "Fixtures", "फ़िक्स्चर"), sort = 10),
        TemplateCategory("template_photo_fixture", text("Fixtures", "Fixture", "Fixtures", "Fixtures", "फ़िक्स्चर"), sort = 10),
    )

    override val templates: List<Template> = listOf(
        Template(
            id = TWO_CLIPS_ID,
            kind = TemplateKind.VIDEO_PRESET,
            title = text("Fixture: two clips and a caption", "Fixture: dua klip dan teks", "Fixture: dos clips y un texto", "Fixture: dois clipes e uma legenda", "फ़िक्स्चर: दो क्लिप और एक कैप्शन"),
            categoryId = "template_video_fixture",
            posterPath = "${FIXTURE_NAME_ROOT}two-clips-poster.webp",
            previewPath = "${FIXTURE_NAME_ROOT}two-clips-preview.mp4",
            assetPaths = emptyList(),
            spec = TemplateSpec(
                version = 1,
                durationMs = 6_000,
                mediaSlots = listOf(
                    MediaSlotSpec("clip1", words("Your reaction", "Reaksimu", "Tu reacción", "Sua reação", "आपका रिएक्शन"), SlotMedia.ANY, lengthMs = 3_000),
                    MediaSlotSpec("clip2", words("The moment", "Momennya", "El momento", "O momento", "वह पल"), SlotMedia.VIDEO, lengthMs = 3_000),
                ),
                captionSlots = listOf(
                    CaptionSlotSpec(
                        "top",
                        label = words("Top text", "Teks atas", "Texto de arriba", "Texto de cima", "ऊपर का टेक्स्ट"),
                        sample = words("When you hear the plan", "Saat dengar rencananya", "Cuando oyes el plan", "Quando você ouve o plano", "जब आप प्लान सुनते हैं"),
                        centerY = 0.15f,
                        styleId = "classic",
                    ),
                ),
                soundCues = listOf(SoundCueSpec(soundId = RECORD_SCRATCH_ID, atMs = 1_200)),
                effects = listOf(EffectCueSpec("zoom_punch", atMs = 3_000)),
            ),
            licenseType = "own",
            sourceUrl = "own:fixture",
            credit = null,
        ),
        Template(
            id = GREEN_SCREEN_ID,
            kind = TemplateKind.VIDEO_OVERLAY,
            title = text("Fixture: green screen frame", "Fixture: bingkai layar hijau", "Fixture: marco de pantalla verde", "Fixture: moldura de tela verde", "फ़िक्स्चर: ग्रीन स्क्रीन फ़्रेम"),
            categoryId = "template_video_fixture",
            posterPath = "${FIXTURE_NAME_ROOT}green-screen-poster.webp",
            previewPath = "${FIXTURE_NAME_ROOT}green-screen-preview.mp4",
            assetPaths = listOf("${FIXTURE_NAME_ROOT}green-screen-overlay.mp4"),
            spec = TemplateSpec(
                version = 1,
                durationMs = 4_000,
                mediaSlots = listOf(
                    MediaSlotSpec("clip", words("Your clip", "Klipmu", "Tu clip", "Seu clipe", "आपकी क्लिप"), SlotMedia.ANY, lengthMs = null),
                ),
                keying = KeyingSpec(color = "#00B140", strength = 0.5f, softness = 0.1f),
            ),
            licenseType = "own",
            sourceUrl = "own:fixture",
            credit = null,
        ),
        Template(
            id = PHOTO_FORMAT_ID,
            kind = TemplateKind.PHOTO_FORMAT,
            title = text("Fixture: a poster with two captions", "Fixture: poster dengan dua teks", "Fixture: un póster con dos textos", "Fixture: um pôster com duas legendas", "फ़िक्स्चर: दो कैप्शन वाला पोस्टर"),
            categoryId = "template_photo_fixture",
            posterPath = "${FIXTURE_NAME_ROOT}photo-format-poster.webp",
            previewPath = "${FIXTURE_NAME_ROOT}photo-format-preview.mp4",
            assetPaths = emptyList(),
            spec = TemplateSpec(
                version = 1,
                mediaSlots = listOf(
                    MediaSlotSpec("photo", words("Your photo", "Fotomu", "Tu foto", "Sua foto", "आपकी फ़ोटो"), SlotMedia.PHOTO),
                ),
                captionSlots = listOf(
                    CaptionSlotSpec(
                        "title",
                        label = words("Title", "Judul", "Título", "Título", "शीर्षक"),
                        sample = words("DISAPPOINTMENT", "KEKECEWAAN", "DECEPCIÓN", "DECEPÇÃO", "निराशा"),
                    ),
                    CaptionSlotSpec(
                        "subtitle",
                        label = words("Subtitle", "Subjudul", "Subtítulo", "Subtítulo", "उपशीर्षक"),
                        sample = words("It looked better in the ad", "Di iklan terlihat lebih bagus", "Se veía mejor en el anuncio", "Parecia melhor no anúncio", "विज्ञापन में बेहतर दिखता था"),
                    ),
                ),
                photoFormat = TemplateCatalog.PHOTO_FORMAT_DEMOTIVATIONAL,
            ),
            licenseType = "own",
            sourceUrl = "own:fixture",
            credit = null,
        ),
    )

    override suspend fun localFile(path: String): String? {
        if (!path.startsWith(FIXTURE_NAME_ROOT) || !files.prepare()) return null
        return "${files.folder}/${path.removePrefix(FIXTURE_NAME_ROOT)}"
    }

    override fun addressOf(path: String): String? =
        if (path.startsWith(FIXTURE_NAME_ROOT)) "${files.urlRoot}/${path.removePrefix(FIXTURE_NAME_ROOT)}" else null

    private companion object {
        const val TWO_CLIPS_ID = "00000000-0000-4000-8000-0000000f0001"
        const val GREEN_SCREEN_ID = "00000000-0000-4000-8000-0000000f0002"
        const val PHOTO_FORMAT_ID = "00000000-0000-4000-8000-0000000f0003"

        // The bundled starter pack's "Record scratch" (platform:services manifest).
        const val RECORD_SCRATCH_ID = "c639dab2-ac87-5e0d-8dc7-29ffe2ab038d"

        fun words(en: String, id: String, es: String, pt: String, hi: String) = mapOf("en" to en, "id" to id, "es" to es, "pt" to pt, "hi" to hi)
        fun text(en: String, id: String, es: String, pt: String, hi: String) = LocalizedText(words(en, id, es, pt, hi))
    }
}

private const val FIXTURE_TRENDING_COUNT = 3

/** [live] with [fixtures] standing in when the catalog is empty or this build has no catalog settings. */
internal class FixtureTemplateCatalogRemote(
    private val live: TemplateCatalogRemote,
    private val fixtures: TemplateFixtures,
) : TemplateCatalogRemote {
    override val isConfigured: Boolean get() = live.isConfigured

    override suspend fun categories(): List<TemplateCategory> =
        liveOrFixture(live = { live.categories() }, fixture = { fixtures.categories })

    override suspend fun templates(
        kinds: List<TemplateKind>,
        regionTags: List<String>,
        categoryId: String?,
        offset: Int,
        limit: Int,
    ): RemotePage {
        val fixturePage = {
            val matching = fixtures.templates.filter { it.kind in kinds && (categoryId == null || it.categoryId == categoryId) }
            val page = matching.drop(offset).take(limit)
            RemotePage(page, rawCount = page.size)
        }
        return try {
            val answer = live.templates(kinds, regionTags, categoryId, offset, limit)
            if (answer.rawCount == 0 && offset == 0) fixturePage() else answer
        } catch (e: CatalogUnreachableException) {
            if (live.isConfigured) throw e else fixturePage()
        }
    }

    override suspend fun search(query: String, regionTag: String, limit: Int): List<Template> = live.search(query, regionTag, limit)

    override suspend fun trendingRanks(month: String, regionTags: List<String>): List<TemplateRank> =
        liveOrFixture(
            live = { live.trendingRanks(month, regionTags) },
            fixture = {
                fixtures.templates.take(FIXTURE_TRENDING_COUNT)
                    .mapIndexed { index, template -> TemplateRank("global", index + 1, template.id) }
            },
        )

    override suspend fun templatesByIds(ids: List<String>, kinds: List<TemplateKind>?): List<Template> {
        val fromFixtures = { fixtures.templates.filter { it.id in ids && (kinds == null || it.kind in kinds) } }
        val answer = try {
            live.templatesByIds(ids, kinds)
        } catch (e: CatalogUnreachableException) {
            if (live.isConfigured) throw e else return fromFixtures()
        }
        // Fixture ids never exist in the catalog, so a fixture is added when its id was asked for and the catalog lacks it.
        return answer + fromFixtures().filter { fixture -> answer.none { it.id == fixture.id } }
    }

    private suspend fun <T> liveOrFixture(live: suspend () -> List<T>, fixture: () -> List<T>): List<T> = try {
        live().ifEmpty(fixture)
    } catch (e: CatalogUnreachableException) {
        if (this.live.isConfigured) throw e else fixture()
    }
}
