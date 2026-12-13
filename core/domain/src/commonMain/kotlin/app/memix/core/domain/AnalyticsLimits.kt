package app.memix.core.domain

private const val MAX_NAME_LENGTH = 40
private const val MAX_VALUE_LENGTH = 100
private const val MAX_PARAMS = 25
private val RESERVED_PREFIXES = listOf("firebase_", "google_", "ga_")
private val NAME_SHAPE = Regex("[A-Za-z][A-Za-z0-9_]*")

/**
 * What Firebase would silently cut or drop from this event (P5-04): names over 40 characters, names that are not letters,
 * digits and underscores or use a reserved prefix, values over 100 characters, more than 25 parameters. Empty when the event
 * is fine. The debug logger prints the problems, so a new event that breaks a limit shows up the first time it fires.
 */
fun AnalyticsEvent.limitProblems(): List<String> = buildList {
    if (!isValidName(name)) add("event name '$name'")
    if (params.size > MAX_PARAMS) add("${params.size} parameters (max $MAX_PARAMS)")
    params.forEach { (key, value) ->
        if (!isValidName(key)) add("parameter name '$key'")
        if (value.length > MAX_VALUE_LENGTH) add("value of '$key' is ${value.length} characters (max $MAX_VALUE_LENGTH)")
    }
}

private fun isValidName(name: String): Boolean =
    name.length <= MAX_NAME_LENGTH && NAME_SHAPE.matches(name) && RESERVED_PREFIXES.none(name::startsWith)
