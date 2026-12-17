package app.memix.l10n

import java.io.File

/**
 * The iOS permission texts (`iosApp/**/<language>.lproj/InfoPlist.strings`) for [CheckTranslationsTask] (P7-02a).
 *
 * Apple shows these in the permission dialogs, in the person's language. Rules (spec P7-ios-adaptations §2):
 * 1. The file parses as Apple's `"key" = "value";` format, with no duplicate key.
 * 2. `en`, `id`, `es`, `pt` and `hi` each have a file with exactly the keys in [REQUIRED_KEYS]: a missing key fails, and so does a key
 *    outside the list (an unused purpose string invites an App Review question).
 * 3. No value is empty, none is longer than [MAX_LENGTH] characters, and none left in English (unless [AllowList] says it may stay).
 * 4. A value uses the same format arguments as English (there are none today; the rule keeps a future one honest).
 */
internal object InfoPlistStringsCheck {
    val REQUIRED_KEYS = listOf("NSPhotoLibraryAddUsageDescription", "NSMicrophoneUsageDescription", "NSUserTrackingUsageDescription")
    const val MAX_LENGTH = 120
    private val LANGUAGES = listOf("en", "id", "es", "pt", "hi")
    private val FORMAT_ARGUMENT = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z@]""")

    fun check(files: Collection<File>, root: File, allow: AllowList, problems: MutableList<String>) {
        if (files.isEmpty()) return
        val byLanguage = files.associateBy { it.parentFile.name.removeSuffix(".lproj") }
        val english = byLanguage["en"]?.let { read(it, root, problems) }
        if (english == null) {
            problems += "iOS InfoPlist.strings: no en.lproj/InfoPlist.strings."
            return
        }
        checkKeys(english, "en.lproj/InfoPlist.strings", problems)
        for (language in LANGUAGES.filter { it != "en" }) {
            val file = byLanguage[language]
            if (file == null) {
                problems += "iOS InfoPlist.strings: no $language.lproj (every key is missing)."
                continue
            }
            val translated = read(file, root, problems) ?: continue
            val where = "$language.lproj/InfoPlist.strings"
            checkKeys(translated, where, problems)
            for ((key, text) in translated) compare(key, text, english[key], where, language, allow, problems)
        }
    }

    private fun checkKeys(entries: Map<String, String>, where: String, problems: MutableList<String>) {
        REQUIRED_KEYS.filter { it !in entries }.forEach { problems += "$where: missing key '$it'." }
        entries.keys.filter { it !in REQUIRED_KEYS }.forEach { problems += "$where: key '$it' is not one of the purpose strings Memix uses." }
        for ((key, text) in entries) {
            if (text.isBlank()) problems += "$where: '$key' is empty."
            else if (text.codePointCount(0, text.length) > MAX_LENGTH) problems += "$where: '$key' is longer than $MAX_LENGTH characters."
        }
    }

    private fun compare(key: String, text: String, english: String?, where: String, language: String, allow: AllowList, problems: MutableList<String>) {
        if (english == null || text.isBlank()) return
        if (text == english && !allow.mayStaySame(language, text)) problems += "$where: '$key' is still English: \"${text.take(60)}\"."
        val arguments = FORMAT_ARGUMENT.findAll(text).map { it.value }.sorted().toList()
        val expected = FORMAT_ARGUMENT.findAll(english).map { it.value }.sorted().toList()
        if (arguments != expected) problems += "$where: '$key' has format arguments $arguments, English has $expected."
    }

    private fun read(file: File, root: File, problems: MutableList<String>): Map<String, String>? =
        try {
            parse(file.readText(Charsets.UTF_8))
        } catch (e: IllegalArgumentException) {
            problems += "${file.relativeTo(root)}: ${e.message}"
            null
        }

    /** Reads Apple's `.strings` text: `"key" = "value";` entries, `/* */` and `//` comments, `\"` `\\` `\n` escapes. */
    internal fun parse(text: String): Map<String, String> {
        val entries = linkedMapOf<String, String>()
        val reader = Reader(text)
        while (true) {
            reader.skipBlanks()
            if (reader.atEnd()) return entries
            val key = reader.quoted()
            reader.skipBlanks()
            reader.expect('=')
            reader.skipBlanks()
            val value = reader.quoted()
            reader.skipBlanks()
            reader.expect(';')
            require(entries.put(key, value) == null) { "duplicate key '$key'." }
        }
    }

    private class Reader(private val text: String) {
        private var at = 0

        fun atEnd() = at >= text.length

        fun skipBlanks() {
            while (!atEnd()) {
                when {
                    text[at].isWhitespace() -> at++
                    text.startsWith("/*", at) -> at = text.indexOf("*/", at).also { require(it >= 0) { "unterminated /* comment (${where()})." } } + 2
                    text.startsWith("//", at) -> at = text.indexOf('\n', at).let { if (it < 0) text.length else it }
                    else -> return
                }
            }
        }

        fun expect(char: Char) {
            require(!atEnd() && text[at] == char) { "expected '$char' (${where()})." }
            at++
        }

        fun quoted(): String {
            expect('"')
            val value = StringBuilder()
            while (true) {
                require(!atEnd()) { "unterminated string (${where()})." }
                val char = text[at++]
                when (char) {
                    '"' -> return value.toString()
                    '\\' -> {
                        require(!atEnd()) { "unterminated string (${where()})." }
                        value.append(
                            when (val escaped = text[at++]) {
                                'n' -> '\n'
                                '"', '\\' -> escaped
                                else -> throw IllegalArgumentException("unknown escape \\$escaped (${where()}).")
                            },
                        )
                    }
                    else -> value.append(char)
                }
            }
        }

        private fun where() = "line ${text.take(at).count { it == '\n' } + 1}"
    }
}
