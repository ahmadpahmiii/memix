package app.memix.platform.services

import androidx.compose.runtime.Composable
import app.memix.core.model.project.MediaOrigin

/** What the system document picker offers. */
enum class DocumentKind {
    /** My sounds' "Import audio" (P3-07). */
    AUDIO,

    /** A GIF, WebP or PNG: "Add from your files" in the stickers (P4-12a). */
    STICKER,

    /** A `.cube` look (L-21): it has no type of its own on either platform, so every file is offered and the import checks it. */
    LOOK,

    /** A draft file (L-70): Memix's own kind, which neither platform knows, so every file is offered here too. */
    DRAFT,
}

/** Opens the system document picker for one file. */
interface DocumentPickerLauncher {
    /**
     * Opens the picker; its result arrives in the `onPicked` given to [rememberDocumentPickerLauncher]. A second call while
     * the picker is still opening does nothing, so a double tap can't open two. Returns false when the phone has no app that
     * can pick files.
     */
    fun launch(): Boolean
}

/**
 * Registers the system document picker: files of [kind] only, one file, no permission (Android's `ACTION_OPEN_DOCUMENT`).
 * [onPicked] gets the file, or null when nothing was picked. Call it once, unconditionally, at the same place in the UI every
 * time: if Android stops the app while the picker is open, the result arrives after the restart only there.
 */
@Composable
expect fun rememberDocumentPickerLauncher(kind: DocumentKind, onPicked: (MediaOrigin?) -> Unit): DocumentPickerLauncher
