package app.memix.core.data

import app.cash.sqldelight.driver.jdbc.sqlite.JdbcSqliteDriver
import app.memix.core.data.db.MemixDatabase
import app.memix.core.domain.Outcome
import app.memix.core.model.project.Project
import java.io.File
import kotlin.io.path.createTempFile
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.test.fail
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.runTest
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray

/**
 * Old drafts still open (P6-15). `resources/drafts/v01.json` to today's version: the drafts of each saved format, written by the app's own code of that
 * version ([everyShape]) and together using all of that format. Never edit one: a phone has drafts like them.
 * Only 1 to 18 have something taken out: effects, whose shape changed in 19. No version before that could add one (ProjectMigrations.kt, 18 to 19).
 */
class OldDraftsTest {
    private val folder = File("src/androidHostTest/resources/drafts")

    private fun file(version: Int) = File(folder, "v%02d.json".format(version))

    private fun drafts(version: Int): List<JsonElement> = Json.parseToJsonElement(file(version).readText()).jsonArray

    @Test
    fun aDraftOfEveryVersionOpensWithNothingLost() {
        (1..Project.CURRENT_SCHEMA_VERSION).forEach { version ->
            drafts(version).forEach { saved ->
                val opened = try {
                    codec().decode(saved.toString())
                } catch (e: Exception) {
                    throw AssertionError("A draft of version $version doesn't open any more. Add what is missing to ProjectMigrations.kt.", e)
                }
                assertEquals(Project.CURRENT_SCHEMA_VERSION, opened.schemaVersion)
                assertNull(lostFrom(saved, Json.parseToJsonElement(codec().encode(opened))), "Opening a draft of version $version loses something")
            }
        }
    }

    @Test
    fun aNewFormatHasANewVersion() {
        val version = Project.CURRENT_SCHEMA_VERSION
        if (!file(version).exists()) {
            file(version).writeText(JsonArray(everyShape()).toString())
            fail("There were no drafts of version $version yet. They are written now to ${file(version)}: commit that file.")
        }
        assertEquals(
            drafts(version), everyShape(),
            "What a draft looks like has changed. Raise Project.CURRENT_SCHEMA_VERSION, add a step to ProjectMigrations.kt and run this check again.",
        )
    }

    /** The first database this app had, with a draft in it, taken through every database migration and opened as the app does. */
    @Test
    fun aDraftInTheFirstDatabaseOpensInTodays() = runTest {
        val database = createTempFile(suffix = ".db").toFile()
        File("src/commonMain/sqldelight/databases/1.db").copyTo(database, overwrite = true)
        val saved = drafts(1).first().toString()
        JdbcSqliteDriver("jdbc:sqlite:$database").use { driver ->
            driver.execute(null, INSERT, 1) { bindString(0, saved) }
            MemixDatabase.Schema.migrate(driver, oldVersion = 1, newVersion = MemixDatabase.Schema.version)
            val opened = repository(driver, StandardTestDispatcher(testScheduler)).get("old")
            assertTrue(opened is Outcome.Success, "$opened")
            assertEquals(codec().decode(saved), opened.value)
        }
        database.delete()
    }

    /** Where [now] has another value than [before], or none; null when all of [before] is still there. New fields are fine; the version is the one that may differ. */
    private fun lostFrom(before: JsonElement, now: JsonElement?, path: String = "draft"): String? = when (before) {
        is JsonObject -> before.entries.firstNotNullOfOrNull { (key, value) ->
            if (path == "draft" && key == "schemaVersion") null else lostFrom(value, (now as? JsonObject)?.get(key), "$path.$key")
        }
        is JsonArray -> before.withIndex().firstNotNullOfOrNull { (index, value) -> lostFrom(value, (now as? JsonArray)?.getOrNull(index), "$path[$index]") }
            ?: if ((now as? JsonArray)?.size == before.size) null else "$path has another length"
        is JsonPrimitive -> if (before == now) null else "$path was $before and is $now"
    }

    private companion object {
        const val INSERT = "INSERT INTO project (id, name, type, schema_version, created_at_epoch_us, updated_at_epoch_us, project_json) VALUES ('old', 'Old', 'video', 1, 1, 1, ?)"
    }
}
