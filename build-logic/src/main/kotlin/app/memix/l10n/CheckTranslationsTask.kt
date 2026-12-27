package app.memix.l10n

import org.gradle.api.DefaultTask
import org.gradle.api.GradleException
import org.gradle.api.file.ConfigurableFileCollection
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.file.RegularFileProperty
import org.gradle.api.tasks.CacheableTask
import org.gradle.api.tasks.InputFile
import org.gradle.api.tasks.InputFiles
import org.gradle.api.tasks.PathSensitive
import org.gradle.api.tasks.PathSensitivity
import org.gradle.api.tasks.Internal
import org.gradle.api.tasks.OutputFile
import org.gradle.api.tasks.TaskAction
import org.w3c.dom.Element
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Fails the build when a translation is missing, left in English, or breaks a format argument (P5-06a).
 *
 * A "resource set" is one module's `values/` folder (English, the default) with its `values-id` (Android calls Indonesian `values-in`),
 * `values-es`, `values-pt` and `values-hi` siblings. For every set, every string, plural item and string-array item in English must
 * exist in each of the four languages, and:
 *
 * 1. A key missing from a language fails. A key a language has and English does not fails too (a leftover after a rename).
 *    `translatable="false"` keys are skipped everywhere.
 * 2. A translated value equal to the English one fails, unless it needs no translating: only placeholders, symbols, units and the brand and
 *    format names under `token` in [allowList], or it is a cognate listed for that language in [allowList].
 * 3. The format arguments of a translation must match English (number, position and type of `%1$s`, `%2$d`). A plural item may leave
 *    an argument out ("One sticker") but may not add one; its `other` item must match exactly.
 * 4. In Compose resources (`composeResources/`) a `%%` fails, because Compose prints both characters; write one `%`.
 *    In Android resources (`res/`) a lone `%` fails, because the formatter wants `%%`.
 * 5. In Compose resources a backslash before a quote (`\'`) fails: Android needs it, Compose prints it.
 *
 * The iOS permission texts (`InfoPlist.strings`, five languages) follow the rules in [InfoPlistStringsCheck].
 *
 * Every problem is listed before the build stops, so one run shows all of them.
 */
@CacheableTask
abstract class CheckTranslationsTask : DefaultTask() {
    /** Every `strings.xml` (or other `values*` XML file) of every module, found by the build script. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val resourceFiles: ConfigurableFileCollection

    /** Every iOS `InfoPlist.strings` (`iosApp/**/<language>.lproj`): the permission texts, checked by [InfoPlistStringsCheck]. */
    @get:InputFiles
    @get:PathSensitive(PathSensitivity.RELATIVE)
    abstract val infoPlistFiles: ConfigurableFileCollection

    /** Repository root, to print short paths and to tell a resource set's module apart. */
    @get:Internal
    abstract val rootDirectory: DirectoryProperty

    /** `l10n/allow-same-as-english.txt`: the documented list of words that may stay as they are. */
    @get:InputFile
    @get:PathSensitive(PathSensitivity.NONE)
    abstract val allowList: RegularFileProperty

    /** An empty marker file, so Gradle can skip the task while no resource file changed. */
    @get:OutputFile
    abstract val stamp: RegularFileProperty

    @TaskAction
    fun check() {
        val allow = AllowList.read(allowList.get().asFile)
        val root = rootDirectory.get().asFile
        val problems = mutableListOf<String>()
        val sets = resourceFiles.files.groupBy { it.parentFile.parentFile }
        sets.forEach { (setDir, files) -> checkSet(root, setDir, files, allow, problems) }
        InfoPlistStringsCheck.check(infoPlistFiles.files, File(root, "iosApp/Info.plist"), root, allow, problems)
        if (problems.isNotEmpty()) {
            val shown = problems.take(MAX_LISTED)
            val more = if (problems.size > shown.size) "\n... and ${problems.size - shown.size} more." else ""
            throw GradleException(
                "Translation check failed (${problems.size} problems). Rules: ${allowList.get().asFile.name}, docs/TECHNICAL_DESIGN.md -> Translation check.\n" +
                    shown.joinToString("\n") + more,
            )
        }
        stamp.get().asFile.apply { parentFile.mkdirs() }.writeText("ok\n")
        logger.lifecycle("Translation check: ${sets.size} resource sets and ${infoPlistFiles.files.size} iOS InfoPlist.strings files, ${LANGUAGES.size} languages, no problems.")
    }

    private fun checkSet(root: File, setDir: File, files: List<File>, allow: AllowList, problems: MutableList<String>) {
        val setName = setDir.relativeTo(root).path
        val isCompose = "composeResources" in setName
        val byFolder = files.groupBy { it.parentFile.name }
        val english = byFolder["values"].orEmpty().flatMap { readEntries(it, problems, root) }.associateBy { it.name }
        if (english.isEmpty()) return
        english.values.forEach { checkCharacters(it, "values", setName, isCompose, problems) }
        for (language in LANGUAGES) {
            val folders = FOLDERS.getValue(language).filter { it in byFolder }
            if (folders.isEmpty()) {
                problems += "$setName: no values-$language folder (every key is missing)."
                continue
            }
            val translated = folders.flatMap { byFolder.getValue(it) }.flatMap { readEntries(it, problems, root) }.associateBy { it.name }
            val where = "$setName/values-$language/strings.xml"
            for (entry in english.values.filter { it.translatable }) {
                val other = translated[entry.name]
                if (other == null) problems += "$where: missing key '${entry.name}'."
                else compare(entry, other, where, language, isCompose, allow, problems)
            }
            translated.keys.filter { it !in english }.forEach { problems += "$where: key '$it' is not in English (renamed or removed?)." }
        }
    }

    private fun compare(english: Entry, translation: Entry, where: String, language: String, isCompose: Boolean, allow: AllowList, problems: MutableList<String>) {
        val name = english.name
        if (english.kind != translation.kind) {
            problems += "$where: '$name' is a ${translation.kind} here and a ${english.kind} in English."
            return
        }
        checkCharacters(translation, "values-$language", where.substringBefore("/values-"), isCompose, problems)
        for ((slot, englishText) in english.items) {
            val text = translation.items[slot]
            if (text == null) {
                // A language may have fewer plural forms than English (Indonesian has only `other`), never fewer than `other`.
                if (english.kind != "plurals" || slot == "other") problems += "$where: '$name' has no${slot.asItem()}."
                continue
            }
            if (text.isBlank()) problems += "$where: '$name'${slot.asItem()} is empty."
            else if (text == englishText && !allow.mayStaySame(language, text)) problems += "$where: '$name'${slot.asItem()} is still English: \"${text.oneLine()}\"."
            val englishArgs = if (english.kind == "plurals") arguments(english.items["other"] ?: englishText, isCompose) else arguments(englishText, isCompose)
            val args = arguments(text, isCompose)
            val matches = if (english.kind == "plurals" && slot != "other") englishArgs.containsAll(args) else args == englishArgs
            if (!matches) problems += "$where: '$name'${slot.asItem()} has format arguments $args, English has $englishArgs."
        }
        if (english.kind == "plurals") checkExtraPluralSlots(english, translation, where, language, isCompose, allow, problems)
    }

    // A language may have plural forms English lacks (es and pt `many`): each must be filled, use no argument English's `other`
    // lacks, and not be left in English.
    private fun checkExtraPluralSlots(english: Entry, translation: Entry, where: String, language: String, isCompose: Boolean, allow: AllowList, problems: MutableList<String>) {
        val englishOther = english.items["other"] ?: return
        val englishArgs = arguments(englishOther, isCompose)
        for ((slot, text) in translation.items.filterKeys { it !in english.items }) {
            val label = "'${english.name}'${slot.asItem()}"
            if (text.isBlank()) problems += "$where: $label is empty."
            else if (text == englishOther && !allow.mayStaySame(language, text)) problems += "$where: $label is still English: \"${text.oneLine()}\"."
            val args = arguments(text, isCompose)
            if (!englishArgs.containsAll(args)) problems += "$where: $label has format arguments $args, English has $englishArgs."
        }
    }

    private fun checkCharacters(entry: Entry, folder: String, setName: String, isCompose: Boolean, problems: MutableList<String>) {
        for ((slot, text) in entry.items) {
            if (isCompose && COMPOSE_UNPOSITIONED.containsMatchIn(text)) {
                problems += "$setName/$folder/strings.xml: '${entry.name}'${slot.asItem()} has an unpositioned %s or %d. Compose resources fill only %1\$s style arguments."
            }
            if (isCompose && ESCAPED_QUOTE.containsMatchIn(text)) {
                problems += "$setName/$folder/strings.xml: '${entry.name}'${slot.asItem()} has a backslash before a quote. Compose prints it: write the quote alone."
            }
            val bad = if (isCompose) "%%" in text else ANDROID_LONE_PERCENT.containsMatchIn(text.replace("%%", ""))
            if (bad) {
                val advice = if (isCompose) "Compose prints '%%' as it is: write one '%'." else "Android needs '%%' for a literal percent sign."
                problems += "$setName/$folder/strings.xml: '${entry.name}'${slot.asItem()} has a bad percent sign. $advice"
            }
        }
    }

    /** The arguments of one text, sorted: `1:d`, `2:s`. Compose fills only `%N$s` and `%N$d`; Android takes any Java format. */
    private fun arguments(text: String, isCompose: Boolean): List<String> {
        if (isCompose) return COMPOSE_ARGUMENT.findAll(text).map { "${it.groupValues[1]}:${it.groupValues[2]}" }.sorted().toList()
        var next = 1
        return ANDROID_ARGUMENT.findAll(text.replace("%%", "")).map { match ->
            val index = match.groupValues[1].removeSuffix("$").ifEmpty { (next++).toString() }
            "$index:${match.groupValues[2]}"
        }.sorted().toList()
    }

    private fun readEntries(file: File, problems: MutableList<String>, root: File): List<Entry> {
        val document = DocumentBuilderFactory.newInstance().newDocumentBuilder().parse(file)
        val entries = mutableListOf<Entry>()
        val children = document.documentElement.childNodes
        for (index in 0 until children.length) {
            val element = children.item(index) as? Element ?: continue
            val name = element.getAttribute("name")
            val translatable = element.getAttribute("translatable") != "false"
            if (entries.any { it.name == name }) problems += "${file.relativeTo(root)}: duplicate key '$name'."
            when (element.tagName) {
                "string" -> entries += Entry(name, "string", mapOf("" to element.textContent), translatable)
                "plurals" -> entries += Entry(name, "plurals", itemsOf(element) { it.getAttribute("quantity") }, translatable)
                "string-array" -> entries += Entry(name, "string-array", itemsOf(element, indexed = true) { "" }, translatable)
                else -> problems += "${file.relativeTo(root)}: unexpected <${element.tagName}> element."
            }
        }
        return entries
    }

    private fun itemsOf(parent: Element, indexed: Boolean = false, slot: (Element) -> String): Map<String, String> {
        val items = linkedMapOf<String, String>()
        val children = parent.getElementsByTagName("item")
        for (index in 0 until children.length) {
            val item = children.item(index) as Element
            items[if (indexed) index.toString() else slot(item)] = item.textContent
        }
        return items
    }

    private fun String.asItem() = if (isEmpty()) "" else " item '$this'"

    private fun String.oneLine() = replace("\n", " ").take(MAX_SHOWN_VALUE)

    private class Entry(val name: String, val kind: String, val items: Map<String, String>, val translatable: Boolean)

    private companion object {
        const val MAX_LISTED = 200
        const val MAX_SHOWN_VALUE = 60
        val LANGUAGES = listOf("id", "es", "pt", "hi")
        // Android names Indonesian `values-in`, Compose resources `values-id`.
        val FOLDERS = mapOf("id" to listOf("values-id", "values-in"), "es" to listOf("values-es"), "pt" to listOf("values-pt"), "hi" to listOf("values-hi"))
        val COMPOSE_ARGUMENT = Regex("""%(\d+)\$([sd])""")
        val COMPOSE_UNPOSITIONED = Regex("""%(?!\d+\$)[sd]""")
        val ESCAPED_QUOTE = Regex("""\\['"]""")
        val ANDROID_ARGUMENT = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?([a-zA-Z])""")
        val ANDROID_LONE_PERCENT = Regex("""%(?!(\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z])""")
    }
}

/** The parsed `l10n/allow-same-as-english.txt`: `token <word>` lines and `<lang> <exact value>` lines; `#` starts a comment. */
internal class AllowList(private val tokens: Set<String>, private val cognates: Map<String, Set<String>>) {
    fun mayStaySame(language: String, value: String): Boolean {
        if (value in cognates[language].orEmpty()) return true
        val words = value.replace(ESCAPES, " ").split(WORD_BREAK).filter { it.isNotEmpty() }
        return words.all { word -> word.lowercase() in tokens || word.none { it.isLetter() } }
    }

    companion object {
        private val ESCAPES = Regex("""%\d+\$[sd]|\\u[0-9A-Fa-f]{4}|\\n|\\'""")
        private val WORD_BREAK = Regex("""[\s\p{Punct} ·×°…]+""")

        fun read(file: File): AllowList {
            val tokens = mutableSetOf<String>()
            val cognates = mutableMapOf<String, MutableSet<String>>()
            file.readLines().map { it.substringBefore(" #").trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }.forEach { line ->
                val kind = line.substringBefore(' ')
                val rest = line.substringAfter(' ').trim()
                if (kind == "token") tokens += rest.lowercase() else cognates.getOrPut(kind) { mutableSetOf() } += rest
            }
            return AllowList(tokens, cognates)
        }
    }
}
