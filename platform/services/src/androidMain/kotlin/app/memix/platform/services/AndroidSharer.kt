package app.memix.platform.services

import android.content.ActivityNotFoundException
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ResolveInfo
import android.graphics.Bitmap
import android.graphics.Canvas
import android.net.Uri
import android.os.Build
import app.memix.core.domain.share.ShareOption
import app.memix.core.domain.share.ShareTarget
import app.memix.core.domain.share.SharedFile
import app.memix.core.domain.share.Sharer
import java.io.ByteArrayOutputStream
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Shares the saved file with plain Android intents, no SDKs and no keys (owner decision 1A, spec P5-05). An app tile is
 * `ACTION_SEND` aimed at that app's package with the gallery item's content URI as `EXTRA_STREAM` and in `ClipData`, plus a read
 * grant that goes to that package only; Gallery is `ACTION_VIEW` on the same URI; More is the system chooser. A target counts as
 * installed when `queryIntentActivities` for that exact intent answers, which on Android 11+ needs the `<queries>` block of this
 * module's manifest (one `<package>` per name below, plus the SEND and VIEW signatures).
 */
internal class AndroidSharer(
    private val context: Context,
    private val currentActivity: CurrentActivity,
    private val ioDispatcher: CoroutineDispatcher,
) : Sharer {
    // Launcher icons by package and size (never expire: a changed icon shows after the process restarts, at most a few KB each): the Exported screen asks again on every resume, and an icon never changes meanwhile.
    private val icons = ConcurrentHashMap<String, ByteArray>()

    override suspend fun installedTargets(mimeType: String, iconSizePx: Int): List<ShareOption> = withContext(ioDispatcher) {
        ShareTarget.entries.filter { it.isApp }.mapNotNull { target ->
            val packageName = installedPackageOf(target, mimeType) ?: return@mapNotNull null
            ShareOption(target, iconOf(packageName, iconSizePx))
        }
    }

    override suspend fun open(target: ShareTarget, file: SharedFile, chooserTitle: String): Boolean {
        val uri = Uri.parse(file.location)
        val intent = when (target) {
            ShareTarget.GALLERY, ShareTarget.PHOTOS -> viewIntent(uri, file.mimeType)
            ShareTarget.MORE -> Intent.createChooser(sendIntent(uri, file.mimeType), chooserTitle)
            // The app may have been removed since the screen last checked.
            else -> sendIntent(uri, file.mimeType).setPackage(withContext(ioDispatcher) { installedPackageOf(target, file.mimeType) } ?: return false)
        }
        // From the activity in front, so the target opens in Memix's task like a normal share; NEW_TASK only when none is on screen.
        val activity = currentActivity.resumedActivity ?: currentActivity.activity
        return try {
            if (activity != null) activity.startActivity(intent) else context.startActivity(intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            true
        } catch (e: ActivityNotFoundException) {
            false
        } catch (e: SecurityException) {
            false
        }
    }

    // The first package of the target that answers the exact intent, so WhatsApp Business only counts when WhatsApp is missing.
    private fun installedPackageOf(target: ShareTarget, mimeType: String): String? =
        packagesOf(target).firstOrNull { packageName ->
            val probe = Intent(Intent.ACTION_SEND).setType(mimeType).setPackage(packageName)
            queryActivities(probe).isNotEmpty()
        }

    // A dead package manager (DeadObjectException is a RuntimeException) must not crash the screen's scope: it counts as "not installed".
    private fun queryActivities(intent: Intent): List<ResolveInfo> = try {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            context.packageManager.queryIntentActivities(intent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            context.packageManager.queryIntentActivities(intent, 0)
        }
    } catch (e: RuntimeException) {
        emptyList()
    }

    private fun iconOf(packageName: String, sizePx: Int): ByteArray? {
        val key = "$packageName@$sizePx"
        icons[key]?.let { return it }
        val png = try {
            drawIcon(packageName, sizePx)
        } catch (e: PackageManager.NameNotFoundException) {
            null
        } catch (e: RuntimeException) {
            null
        }
        if (png != null) icons[key] = png
        return png
    }

    private fun drawIcon(packageName: String, sizePx: Int): ByteArray {
        val drawable = context.packageManager.getApplicationIcon(packageName)
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        drawable.setBounds(0, 0, sizePx, sizePx)
        drawable.draw(Canvas(bitmap))
        val png = ByteArrayOutputStream()
        bitmap.compress(Bitmap.CompressFormat.PNG, PNG_QUALITY, png)
        bitmap.recycle()
        return png.toByteArray()
    }

    private fun sendIntent(uri: Uri, mimeType: String): Intent {
        val send = Intent(Intent.ACTION_SEND)
            .setType(mimeType)
            .putExtra(Intent.EXTRA_STREAM, uri)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        // ClipData carries the grant to the app that receives the intent, also through the chooser.
        send.clipData = ClipData.newRawUri(null, uri)
        return send
    }

    private fun viewIntent(uri: Uri, mimeType: String): Intent =
        Intent(Intent.ACTION_VIEW).setDataAndType(uri, mimeType).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)

    private fun packagesOf(target: ShareTarget): List<String> = when (target) {
        // Indonesia and some other markets ship TikTok as `trill`.
        ShareTarget.TIKTOK -> listOf("com.zhiliaoapp.musically", "com.ss.android.ugc.trill")
        ShareTarget.INSTAGRAM -> listOf("com.instagram.android")
        ShareTarget.WHATSAPP -> listOf("com.whatsapp", "com.whatsapp.w4b")
        ShareTarget.YOUTUBE_SHORTS -> listOf("com.google.android.youtube")
        ShareTarget.GALLERY, ShareTarget.PHOTOS, ShareTarget.MORE -> emptyList()
    }

    private companion object {
        // PNG ignores the quality argument.
        const val PNG_QUALITY = 100
    }
}
