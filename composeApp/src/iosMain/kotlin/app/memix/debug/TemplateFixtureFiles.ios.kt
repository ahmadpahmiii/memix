package app.memix.debug

import app.memix.core.data.template.TemplateFixtureFiles

// TODO(P7-05b): bundle the fixture files in the iOS debug app too, so the template preview player can be checked on a phone without the network.
internal actual fun templateFixtureFiles(): TemplateFixtureFiles = object : TemplateFixtureFiles {
    override suspend fun prepare(): Boolean = false
    override val folder: String = ""
    override val urlRoot: String = ""
}
