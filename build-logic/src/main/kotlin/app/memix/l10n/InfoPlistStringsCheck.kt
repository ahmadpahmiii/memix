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
    val REQUIRED_KEYS = listOf("NSPhotoLibraryAddUsageDescription", "NSMicrophoneUsageDescription", "NSCameraUsageDescription", "NSSpeechRecognitionUsageDescription", "NSUserTrackingUsageDescription")
    const val MAX_LENGTH = 120
    private val LANGUAGES = listOf("en", "id", "es", "pt", "hi")
    private val FORMAT_ARGUMENT = Regex("""%(\d+\$)?[-#+ 0,(]*\d*(?:\.\d+)?[a-zA-Z@]""")

    fun check(files: Collection<File>, infoPlist: File, root: File, allow: AllowList, problems: MutableList<String>) {
        if (files.isEmpty()) {
            if (infoPlist.exists()) problems += "iOS: ${infoPlist.relativeTo(root)} exists but no <language>.lproj/InfoPlist.strings was found."
            return
        }
        val byLanguage = files.associateBy { it.parentFile.name.removeSuffix(".lproj") }
        if (byLanguage.keys != LANGUAGES.toSet()) problems += "iOS InfoPlist.strings folders are ${byLanguage.keys.sorted()}, expected ${LANGUAGES.sorted()}."
        checkPlistKeys(infoPlist, root, problems)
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

    // Info.plist holds the English purpose texts; a key removed there (or added) without the .strings files would be a silent gap.
    private fun checkPlistKeys(infoPlist: File, root: File, problems: MutableList<String>) {
        if (!infoPlist.exists()) return
        val keys = Regex("<key>(NS[A-Za-z]+UsageDescription)</key>").findAll(infoPlist.readText()).map { it.groupValues[1] }.toSet()
        if (keys != REQUIRED_KEYS.toSet()) problems += "${infoPlist.relativeTo(root)}: purpose keys are ${keys.sorted()}, the .strings files use ${REQUIRED_KEYS.sorted()}."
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
            parse(decode(file))
        } catch (e: IllegalArgumentException) {
            problems += "${file.relativeTo(root)}: ${e.message}"
            null
        }

    /** UTF-16 files (Xcode's default for `.strings`, BOM FE FF or FF FE) and UTF-8 with or without a BOM; anything else is not text Apple can read as UTF-8. */
    private fun decode(file: File): String {
        val bytes = file.readBytes()
        fun starts(vararg head: Int) = bytes.size >= head.size && head.indices.all { bytes[it] == head[it].toByte() }
        return when {
            starts(0xFE, 0xFF) || starts(0xFF, 0xFE) -> String(bytes, Charsets.UTF_16)
            starts(0xEF, 0xBB, 0xBF) -> String(bytes, 3, bytes.size - 3, Charsets.UTF_8)
            else -> {
                val decoder = Charsets.UTF_8.newDecoder().onMalformedInput(java.nio.charset.CodingErrorAction.REPORT)
                try {
                    decoder.decode(java.nio.ByteBuffer.wrap(bytes)).toString()
                } catch (e: java.nio.charset.CharacterCodingException) {
                    throw IllegalArgumentException("save ${file.name} as UTF-8.")
                }
            }
        }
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
                                't' -> '\t'
                                'r' -> '\r'
                                '"', '\'', '\\' -> escaped
                                'U', 'u' -> unicode()
                                else -> throw IllegalArgumentException("unknown escape \\$escaped (${where()}).")
                            },
                        )
                    }
                    else -> value.append(char)
                }
            }
        }

        private fun unicode(): Char {
            val hex = text.substring(at, minOf(at + 4, text.length))
            require(hex.length == 4 && hex.all { it.isDigit() || it.lowercaseChar() in 'a'..'f' }) { "bad \\U escape (${where()})." }
            at += 4
            return hex.toInt(16).toChar()
        }

        private fun where() = "line ${text.take(at).count { it == '\n' } + 1}"
    }
}
