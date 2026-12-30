package app.memix.platform.services

import android.content.Context
import androidx.core.content.FileProvider
import app.memix.core.domain.drafts.AppFilePlaces
import java.io.File

/** The files directory; other apps read a file through the app's FileProvider, which gives out the folders in `photo_copy_paths.xml` only. */
internal class AndroidFilePlaces(private val context: Context) : AppFilePlaces {
    override fun absolute(path: String): String = File(context.filesDir, path).path

    override fun forOthers(path: String): String =
        FileProvider.getUriForFile(context, context.packageName + AndroidPictureClipboard.AUTHORITY_SUFFIX, File(context.filesDir, path)).toString()
}
