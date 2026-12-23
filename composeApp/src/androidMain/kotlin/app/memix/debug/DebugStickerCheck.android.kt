package app.memix.debug

import android.content.Context
import android.graphics.Bitmap
import android.os.Build
import java.io.ByteArrayOutputStream
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform

@Suppress("DEPRECATION")
internal actual suspend fun encodeFixtureFrame(pixels: IntArray, format: FixtureFormat): ByteArray? = withContext(Dispatchers.Default) {
    val bitmap = Bitmap.createBitmap(pixels, StickerCheckFixture.SIZE, StickerCheckFixture.SIZE, Bitmap.Config.ARGB_8888)
    try {
        val out = ByteArrayOutputStream()
        val compressed = when (format) {
            FixtureFormat.PNG -> Bitmap.CompressFormat.PNG
            // From API 30 a lossless WebP; before it the lossy format at full quality, which keeps the alpha too (the muxer takes either).
            FixtureFormat.WEBP_LOSSLESS -> if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Bitmap.CompressFormat.WEBP_LOSSLESS else Bitmap.CompressFormat.WEBP
        }
        bitmap.compress(compressed, QUALITY, out)
        out.toByteArray()
    } finally {
        bitmap.recycle()
    }
}

internal actual suspend fun writeFixtureFile(relativePath: String, bytes: ByteArray): Boolean = withContext(Dispatchers.IO) {
    val file = File(KoinPlatform.getKoin().get<Context>().filesDir, relativePath)
    if (file.isFile) return@withContext true
    file.parentFile?.mkdirs()
    // Under a temporary name first, so a stopped write never leaves half a file under the real one.
    val part = File(file.path + ".part")
    part.writeBytes(bytes)
    part.renameTo(file)
}

internal actual suspend fun fixtureFileExists(relativePath: String): Boolean = withContext(Dispatchers.IO) {
    File(KoinPlatform.getKoin().get<Context>().filesDir, relativePath).isFile
}

private const val QUALITY = 100
