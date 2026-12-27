package app.memix.android

import android.app.Activity
import android.content.ClipData
import android.content.ContentResolver
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Bundle
import android.os.Process
import androidx.core.content.IntentCompat
import app.memix.SharedMedia

/**
 * Where the phone's share sheet sends photos and videos (L-13). It has no screen: it hands them to [MainActivity] in Memix's own task and
 * goes, so a share never opens a second copy of the editor inside the app it came from.
 */
class ShareActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val uris = sharedUris(intent)
        if (uris.isNotEmpty()) openMemix(uris, isOnePhoto = uris.size == 1 && isPhoto(uris.first()))
        finish()
    }

    // Some file managers send no exact type ("*/*"); the file's own app knows it then.
    private fun isPhoto(uri: Uri): Boolean = (intent.type?.takeUnless { it == ANY_TYPE } ?: contentResolver.getType(uri))?.startsWith("image/") == true

    private fun openMemix(uris: List<Uri>, isOnePhoto: Boolean) {
        // The same intent as a tap on the app icon plus extras: another action would make the next icon tap start a second MainActivity.
        val open = Intent(Intent.ACTION_MAIN)
            .addCategory(Intent.CATEGORY_LAUNCHER)
            .setClass(this, MainActivity::class.java)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            .putParcelableArrayListExtra(EXTRA_SHARED_URIS, ArrayList(uris))
            .putExtra(EXTRA_IS_ONE_PHOTO, isOnePhoto)
        // Only what the other app let Memix read goes in the clip, because one item without permission would refuse the whole clip.
        val readable = uris.filter { checkUriPermission(it, Process.myPid(), Process.myUid(), Intent.FLAG_GRANT_READ_URI_PERMISSION) == PackageManager.PERMISSION_GRANTED }
        if (readable.isEmpty()) return startActivity(open)
        val clip = ClipData.newRawUri(null, readable.first()).apply { readable.drop(1).forEach { addItem(ClipData.Item(it)) } }
        try {
            // The clip carries the read permission on to MainActivity.
            startActivity(Intent(open).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).apply { clipData = clip })
        } catch (e: SecurityException) {
            // The permission ended meanwhile: the import then says the items can't be read.
            startActivity(open)
        }
    }
}

private const val ANY_TYPE = "*/*"

// An import takes 35 items and says so when there were more. The limits keep a huge share from being too large to hand on.
private const val MAX_SHARED_ITEMS = 100
private const val MAX_ADDRESS_LENGTH = 2_000

private const val EXTRA_SHARED_URIS = "memix.sharedUris"
private const val EXTRA_IS_ONE_PHOTO = "memix.sharedIsOnePhoto"

/** Keeps a share the app hasn't taken yet when Android recreates [MainActivity]. */
internal fun Bundle.putSharedMedia(shared: SharedMedia) {
    putStringArrayList(EXTRA_SHARED_URIS, ArrayList(shared.uris))
    putBoolean(EXTRA_IS_ONE_PHOTO, shared.isOnePhoto)
}

internal fun Bundle.sharedMedia(): SharedMedia? = getStringArrayList(EXTRA_SHARED_URIS)?.let { SharedMedia(it, getBoolean(EXTRA_IS_ONE_PHOTO)) }

/** What [ShareActivity] handed over, or null. An intent that Recents replays is an old share whose permission has ended. */
internal fun Intent.sharedMedia(): SharedMedia? {
    if (flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0) return null
    val uris = readUris { IntentCompat.getParcelableArrayListExtra(this, EXTRA_SHARED_URIS, Uri::class.java) }
    if (uris.isEmpty()) return null
    return SharedMedia(uris.map(Uri::toString), isOnePhoto = getBooleanExtra(EXTRA_IS_ONE_PHOTO, false))
}

private fun sharedUris(intent: Intent): List<Uri> = readUris {
    when (intent.action) {
        Intent.ACTION_SEND -> listOf(IntentCompat.getParcelableExtra(intent, Intent.EXTRA_STREAM, Uri::class.java))
        Intent.ACTION_SEND_MULTIPLE -> IntentCompat.getParcelableArrayListExtra(intent, Intent.EXTRA_STREAM, Uri::class.java)
        else -> null
    }
}

/**
 * Any app can send these intents, so only `content:` addresses of a sane length count (a `file:` one could point into Memix's own storage),
 * and extras that can't be read are the same as none.
 */
private fun readUris(read: () -> List<Uri?>?): List<Uri> = try {
    read().orEmpty().filterNotNull().filter { it.scheme == ContentResolver.SCHEME_CONTENT && it.toString().length <= MAX_ADDRESS_LENGTH }.take(MAX_SHARED_ITEMS)
} catch (e: RuntimeException) {
    emptyList()
}
