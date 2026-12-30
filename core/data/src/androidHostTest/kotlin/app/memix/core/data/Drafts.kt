package app.memix.core.data

import app.cash.sqldelight.db.SqlDriver
import app.memix.core.data.db.MemixDatabase
import app.memix.core.data.project.ProjectJsonCodec
import app.memix.core.data.project.ProjectJsonMigrator
import app.memix.core.data.project.SqlDelightProjectRepository
import app.memix.core.data.project.projectMigrations
import app.memix.core.domain.Logger
import app.memix.core.domain.project.ProjectRepository
import app.memix.core.model.project.Project
import kotlinx.coroutines.CoroutineDispatcher

/** The drafts as the app saves and opens them (DataModule.kt), on a database the check holds. */
internal fun codec() = ProjectJsonCodec(ProjectJsonMigrator(projectMigrations, Project.CURRENT_SCHEMA_VERSION))

internal fun repository(driver: SqlDriver, dispatcher: CoroutineDispatcher): ProjectRepository =
    SqlDelightProjectRepository(lazy { MemixDatabase(driver) }, codec(), dispatcher, PrintedLog)

private object PrintedLog : Logger {
    override fun debug(tag: String, message: String) = Unit
    override fun error(tag: String, message: String, throwable: Throwable?) = println("$tag: $message $throwable")
}
