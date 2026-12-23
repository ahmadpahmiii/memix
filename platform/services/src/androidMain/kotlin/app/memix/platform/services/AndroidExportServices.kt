package app.memix.platform.services

import android.app.ActivityManager
import android.app.ApplicationExitInfo
import android.content.Context
import android.os.Build
import app.memix.core.domain.video.AppExitReasons
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.withContext

/**
 * Why Memix's last process ended, from Android's exit records (API 30+; Android 10 has none, so null there). A stop in
 * the Task Manager is `REASON_USER_REQUESTED` (developer.android.com → FGS → handle user stopping).
 */
internal class AndroidAppExitReasons(private val context: Context, private val ioDispatcher: CoroutineDispatcher) : AppExitReasons {
    override suspend fun lastRunStoppedByUser(): Boolean? {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.R) return null
        return withContext(ioDispatcher) {
            val activityManager = context.getSystemService(ActivityManager::class.java)
            val last = activityManager.getHistoricalProcessExitReasons(context.packageName, 0, 1).firstOrNull() ?: return@withContext null
            last.reason == ApplicationExitInfo.REASON_USER_REQUESTED
        }
    }
}
