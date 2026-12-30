package app.memix.engine.video.voice

import app.memix.core.model.project.KeptSound
import app.memix.core.model.project.MediaRef
import app.memix.engine.video.PlayedSpan
import app.memix.engine.video.copies.PreparedPiece

/**
 * The part of a clip's sound that plays (L-61): [kept] of what [span] plays of the original file [source], apart from the clip's own file and trim because a clip may play a prepared copy
 * of its picture. Until [prepared] is there the whole sound plays.
 */
internal data class VoiceChoice(val kept: KeptSound, val source: MediaRef, val span: PlayedSpan, val prepared: PreparedPiece.Sound? = null)
