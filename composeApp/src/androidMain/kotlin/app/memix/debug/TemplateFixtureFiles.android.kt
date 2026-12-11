package app.memix.debug

import android.content.Context
import app.memix.core.data.template.TemplateFixtureFiles
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.koin.mp.KoinPlatform

private const val ASSET_FOLDER = "fixtures/templates"

internal actual fun templateFixtureFiles(): TemplateFixtureFiles = AndroidTemplateFixtureFiles(KoinPlatform.getKoin().get())

private class AndroidTemplateFixtureFiles(private val context: Context) : TemplateFixtureFiles {
    private val mutex = Mutex()
    private val directory = File(context.filesDir, FOLDER)

    override val folder: String = FOLDER
    override val urlRoot: String = "file://${directory.absolutePath}"

    override suspend fun prepare(): Boolean = withContext(Dispatchers.IO) {
        mutex.withLock {
            val names = context.assets.list(ASSET_FOLDER).orEmpty()
            if (names.isEmpty()) return@withLock false
            directory.mkdirs()
            // A file written before the app was last updated may be an older version of the same fixture.
            val installedAt = context.packageManager.getPackageInfo(context.packageName, 0).lastUpdateTime
            names.forEach { name ->
                val target = File(directory, name)
                if (target.isFile && target.lastModified() >= installedAt) return@forEach
                val part = File(directory, "$name.part")
                context.assets.open("$ASSET_FOLDER/$name").use { input -> part.outputStream().use { input.copyTo(it) } }
                part.renameTo(target)
            }
            true
        }
    }

    private companion object {
        const val FOLDER = "debug-media/templates"
    }
}
