package app.memix.core.data.sticker

import app.memix.core.data.catalog.CatalogGate
import app.memix.core.data.catalog.CatalogUnreachableException
import app.memix.core.data.supabase.SupabaseClientSource
import app.memix.core.domain.AppConfig
import app.memix.core.domain.Logger
import app.memix.core.domain.Outcome
import app.memix.core.domain.media.mediaUrl
import app.memix.core.domain.sound.ReportedKind
import app.memix.core.domain.sound.SoundReport
import app.memix.core.domain.sound.SoundReportReason
import app.memix.core.domain.sound.SoundReports
import app.memix.core.domain.sticker.ShelfPage
import app.memix.core.domain.sticker.ShelfSticker
import app.memix.core.domain.sticker.StickerShelf
import app.memix.core.domain.sticker.StickerShelfKind
import com.russhwolf.settings.Settings
import io.github.jan.supabase.postgrest.from
import io.github.jan.supabase.postgrest.postgrest
import io.github.jan.supabase.postgrest.query.Columns
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** The stickers users shared (L-33): the function `community_stickers` of the catalog, read with the publishable key. Nothing here writes to the server. */
internal class CommunityStickerShelf(
    private val source: SupabaseClientSource,
    private val appConfig: AppConfig,
    private val settings: Settings,
    private val reports: SoundReports,
    private val logger: Logger,
    private val ioDispatcher: CoroutineDispatcher,
) : StickerShelf {
    private val gate = CatalogGate(source, logger, TAG)

    override val kind = StickerShelfKind.COMMUNITY

    // Remembered, so the tab is there at once and without internet; only the very first time it comes a moment later.
    override fun observeOpen(): Flow<Boolean> = flow {
        emit(settings.getBoolean(OPEN, false))
        val listed = answered("the switch") {
            source.client.from("categories").select(Columns.list("id")) {
                filter {
                    eq("id", CATEGORY)
                    eq("is_active", true)
                }
            }.decodeList<JsonObject>().isNotEmpty()
        }
        if (listed is Answer.Got) {
            settings.putBoolean(OPEN, listed.value)
            emit(listed.value)
        }
    }.distinctUntilChanged().flowOn(ioDispatcher)

    override suspend fun page(query: String, page: Int): ShelfPage {
        val parameters = buildJsonObject {
            put("q", query)
            put("lim", PAGE_SIZE)
            put("off", page * PAGE_SIZE)
        }
        return when (val answer = answered("a page") { source.client.postgrest.rpc("community_stickers", parameters).decodeList<Row>() }) {
            is Answer.Got -> ShelfPage.Loaded(answer.value.mapNotNull(::sticker), hasMore = answer.value.size == PAGE_SIZE)
            Answer.Offline -> ShelfPage.Offline
            Answer.Failed -> ShelfPage.Failed
        }
    }

    override suspend fun report(sticker: ShelfSticker, reason: SoundReportReason): Outcome<Unit> =
        reports.submit(SoundReport(ReportedKind.STICKER, sticker.id, reason, note = ""))

    private fun sticker(row: Row): ShelfSticker? {
        val preview = mediaUrl(appConfig.mediaBaseUrl, row.previewPath) ?: return null
        val file = mediaUrl(appConfig.mediaBaseUrl, row.filePath) ?: return null
        return ShelfSticker(row.id, row.title, row.animated, preview, file)
    }

    private suspend fun <T> answered(what: String, call: suspend () -> T): Answer<T> = try {
        Answer.Got(gate.reachable(call))
    } catch (e: CancellationException) {
        throw e
    } catch (e: CatalogUnreachableException) {
        Answer.Offline
    } catch (e: Exception) {
        logger.error(TAG, "Couldn't read $what", e)
        Answer.Failed
    }

    private sealed interface Answer<out T> {
        class Got<T>(val value: T) : Answer<T>

        data object Offline : Answer<Nothing>

        data object Failed : Answer<Nothing>
    }

    @Serializable
    private class Row(val id: String, val title: String, @SerialName("preview_path") val previewPath: String, @SerialName("file_path") val filePath: String, val animated: Boolean)

    private companion object {
        const val TAG = "CommunityStickers"
        const val CATEGORY = "sticker_community"
        const val PAGE_SIZE = 30

        // Saved on phones: never rename it.
        const val OPEN = "stickers.communityOpen"
    }
}
