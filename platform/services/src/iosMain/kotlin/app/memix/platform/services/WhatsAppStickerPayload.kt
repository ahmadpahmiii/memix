@file:OptIn(ExperimentalForeignApi::class, ExperimentalEncodingApi::class)

package app.memix.platform.services

import app.memix.core.domain.stickerpack.StickerPackStore
import app.memix.core.model.stickerpack.StickerPack
import kotlin.io.encoding.Base64
import kotlin.io.encoding.ExperimentalEncodingApi
import kotlinx.cinterop.ExperimentalForeignApi
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import platform.Foundation.NSData
import platform.Foundation.NSFileManager
import platform.Foundation.dataWithContentsOfFile

/**
 * The sticker pack as WhatsApp's iOS hand-off wants it. Source: WhatsApp's official sticker repository, `github.com/WhatsApp/stickers` (`iOS/README.md` and
 * `iOS/WAStickersThirdParty/Interoperability.swift`, read on 21 Dec 2026): one JSON object is put on the pasteboard under the type [PASTEBOARD_TYPE] (local only, expiring after
 * [EXPIRES_IN_SECONDS] s) and `whatsapp://stickerPack` is opened, which makes WhatsApp read it and show its own add screen. The object holds `identifier`, `name`,
 * `publisher`, `tray_image` (Base64 of a PNG) and `stickers`, each `image_data` (Base64 of a WebP), `emojis` (up to 3) and `accessibility_text`. The limits are the same
 * as Android's, which `StickerPackEncoder` already meets: a 96 x 96 tray PNG of 50 KB or less, 3 to 30 stickers of 512 x 512 and 100 KB or less. Only one pack goes at a time.
 *
 * Built from the pack's own folder in the app's files (`StickerPackStore`), the files the provider serves on Android. Reads files and encodes about 4 MB of JSON for a full
 * pack: call it off the main thread.
 */
internal object WhatsAppStickerPayload {
    const val PASTEBOARD_TYPE = "net.whatsapp.third-party.sticker-pack"
    const val EXPIRES_IN_SECONDS = 60.0
    private val json = Json { ignoreUnknownKeys = true }

    /** The JSON for pack [packId], or null when the pack or one of its files is missing or can't be read (a pack waiting out its delete included). */
    fun of(packId: String): NSData? {
        val pack = readPack(packId) ?: return null
        val tray = readFile(packId, pack.trayFile) ?: return null
        val stickers = pack.stickers.map { sticker ->
            val image = readFile(packId, sticker.file) ?: return null
            buildJsonObject {
                put("image_data", Base64.encode(image))
                put("emojis", JsonArray(sticker.emojis.map { JsonPrimitive(it) }))
                // Android's provider sends none either: the stickers have no description to read out.
                put("accessibility_text", "")
            }
        }
        val payload = buildJsonObject {
            put("identifier", pack.id)
            put("name", pack.name)
            put("publisher", pack.publisher)
            put("tray_image", Base64.encode(tray))
            put("stickers", JsonArray(stickers))
        }
        return json.encodeToString(JsonObject.serializer(), payload).encodeToByteArray().toNSData()
    }

    private fun readPack(packId: String): StickerPack? {
        if (!PACK_ID.matches(packId)) return null
        val bytes = readBytes(AppFileSystem.absolutePath(StickerPackStore.pathOf(packId, StickerPackStore.PACK_FILE))) ?: return null
        return try {
            json.decodeFromString(StickerPack.serializer(), bytes.decodeToString()).takeIf { it.id == packId && !it.removed }
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    // Only files the pack lists are read, by the name in its own pack.json, as the Android provider does.
    private fun readFile(packId: String, name: String): ByteArray? = readBytes(AppFileSystem.absolutePath(StickerPackStore.pathOf(packId, name)))

    private fun readBytes(path: String): ByteArray? {
        if (!NSFileManager.defaultManager.fileExistsAtPath(path)) return null
        return NSData.dataWithContentsOfFile(path)?.toByteArray()
    }

    // Pack ids are UUIDs: anything else (a dot, a slash) is refused before a path is built.
    private val PACK_ID = Regex("[A-Za-z0-9_-]+")
}
