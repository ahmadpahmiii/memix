package app.memix.debug

import app.memix.core.data.template.TemplateFixtureFiles

/**
 * Where the three fixture templates' poster, preview and overlay files are written on this phone (P4-05b): the files bundled in the debug app
 * under `assets/fixtures/templates/`, copied to `files/debug-media/templates/` on first use and again after the app is updated. A phone
 * without them (iOS until P7) answers [TemplateFixtureFiles.prepare] with false, so the fixtures show as plain rectangles.
 */
internal expect fun templateFixtureFiles(): TemplateFixtureFiles
