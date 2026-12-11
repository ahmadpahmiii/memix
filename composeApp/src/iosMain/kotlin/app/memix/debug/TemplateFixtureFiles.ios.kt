package app.memix.debug

import app.memix.core.data.template.TemplateFixtureFiles

// TODO(P7-05): bundle the fixture files in the iOS debug app too.
internal actual fun templateFixtureFiles(): TemplateFixtureFiles = object : TemplateFixtureFiles {
    override suspend fun prepare(): Boolean = false
    override val folder: String = ""
    override val urlRoot: String = ""
}
