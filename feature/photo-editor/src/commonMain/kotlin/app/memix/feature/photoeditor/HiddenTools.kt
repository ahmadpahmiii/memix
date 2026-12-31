package app.memix.feature.photoeditor

import app.memix.core.domain.SwitchableTool

/** The tool this intent opens, when it is one that can be hidden (P6-14). The ViewModel drops the intent while it is, so no way in is left. */
internal val PhotoEditorIntent.switchableTool: SwitchableTool?
    get() = when (this) {
        is PhotoEditorIntent.OpenCutOut -> SwitchableTool.PHOTO_REMOVE_BG
        is PhotoEditorIntent.OpenFaces -> SwitchableTool.FACE
        is PhotoEditorIntent.OpenEffects -> SwitchableTool.PHOTO_EFFECTS
        is PhotoEditorIntent.OpenLight -> SwitchableTool.LIGHT
        is PhotoEditorIntent.OpenPictureTool -> if (tool == PhotoEdit.MAKE_HD) SwitchableTool.MAKE_HD else SwitchableTool.ERASE_OBJECT
        PhotoEditorIntent.OpenDraw -> SwitchableTool.DRAW
        PhotoEditorIntent.AddCensor -> SwitchableTool.PHOTO_CENSOR
        else -> null
    }

/** Whether Improve has anything left in it. */
internal val Set<SwitchableTool>.leaveImprove: Boolean get() = !containsAll(setOf(SwitchableTool.LIGHT, SwitchableTool.ERASE_OBJECT, SwitchableTool.MAKE_HD))
