package app.memix.licenses

import groovy.json.JsonOutput
import groovy.json.JsonSlurper
import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputDirectory
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.TaskAction
import java.io.File

private const val OFL_NAME = "SIL Open Font License 1.1"

/**
 * Writes `credits/bundled_notices.json` (the Fonts list and the bundled files that are not Maven libraries) for the Credits screen
 * (P5-07). The hand-kept [manifest] says which license goes with which file; this task reads the license texts themselves and fails
 * the build when a font or model file in the app has no entry, so a new one can't ship without a credit.
 *
 * The "file" of an asset in [manifest] is a file name found in [modelFiles]; an asset that isn't a model (the emoji stickers) has none.
 */
@CacheableTask
abstract class GenerateBundledNoticesTask : DefaultTask() {
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val manifest: RegularFileProperty

    /** `core/designsystem/licenses`: one OFL text per font family. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val licenseTexts: DirectoryProperty

    /** The Compose resources `font/` directory: every file in it must be listed in the manifest. */
    @get:InputDirectory
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val fontFiles: DirectoryProperty

    /** Every model file (`.tflite`, `.task`, `.bin`) under any module's `src/<source set>/assets`, `resources` or `composeResources`: each must be listed as an asset by name. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.NAME_ONLY)
    abstract val modelFiles: ConfigurableFileCollection

    @get:OutputDirectory
    abstract val outputDir: DirectoryProperty

    @TaskAction
    fun generate() {
        val root = JsonSlurper().parse(manifest.get().asFile) as Map<*, *>
        val fonts = (root["fonts"] as List<*>).map { fontNotice(it as Map<*, *>) }
        checkEveryFontIsListed(root)
        checkEveryModelIsListed(root)
        val assets = (root["assets"] as List<*>).map { assetNotice(it as Map<*, *>) }
        val out = File(outputDir.get().asFile, "credits").apply { mkdirs() }
        val overrides = (root["copyrightOverrides"] as Map<*, *>?).orEmpty().entries.associate { (id, line) -> id as String to line as String }
        File(out, "bundled_notices.json").writeText(JsonOutput.toJson(mapOf("fonts" to fonts, "assets" to assets, "copyrightOverrides" to overrides)))
    }

    private fun fontNotice(entry: Map<*, *>): Map<String, String> {
        val text = requireFile(licenseTexts.get().asFile, entry["licenseFile"] as String).readText().replace("\r\n", "\n").trim()
        val copyright = text.lineSequence().firstOrNull { it.startsWith("Copyright") }
            ?: throw GradleException("${entry["licenseFile"]} has no copyright line.")
        // The screen prints the copyright line itself, so the text that follows it must not repeat it.
        val licenseText = text.lineSequence().dropWhile { it != copyright }.drop(1).joinToString("\n").trim()
        (entry["files"] as List<*>).forEach { requireFile(fontFiles.get().asFile, it as String) }
        return mapOf(
            "id" to entry["id"] as String,
            "name" to entry["name"] as String,
            "licenseName" to OFL_NAME,
            "copyright" to copyright,
            "licenseText" to licenseText,
        )
    }

    private fun assetNotice(entry: Map<*, *>): Map<String, String> {
        return entry.filterKeys { it != "file" }.entries.associate { (key, value) -> key as String to value as String }
    }

    private fun checkEveryFontIsListed(root: Map<*, *>) {
        val listed = (root["fonts"] as List<*>).flatMap { (it as Map<*, *>)["files"] as List<*> }.toSet()
        val missing = fontFiles.get().asFile.listFiles().orEmpty().map { it.name }.filter { it !in listed }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Font files with no license entry in ${manifest.get().asFile.name}: ${missing.sorted()}. " +
                    "Add the font's OFL.txt to core/designsystem/licenses and an entry to the manifest.",
            )
        }
    }

    private fun checkEveryModelIsListed(root: Map<*, *>) {
        val listed = (root["assets"] as List<*>).mapNotNull { (it as Map<*, *>)["file"] }.toSet()
        val found = modelFiles.files.map { it.name }.toSet()
        val missing = found.filter { it !in listed }
        if (missing.isNotEmpty()) {
            throw GradleException("Model files with no license entry in ${manifest.get().asFile.name}: ${missing.sorted()}. Add an asset entry with its license.")
        }
        val absent = listed.filter { it !in found }
        if (absent.isNotEmpty()) throw GradleException("Assets listed in ${manifest.get().asFile.name} but not found in any module: $absent")
    }

    private fun requireFile(directory: File, name: String): File =
        File(directory, name).also { if (!it.isFile) throw GradleException("$name listed in ${manifest.get().asFile.name} was not found in $directory") }
}
