package app.memix.feature.videoeditor

import androidx.compose.runtime.Immutable
import app.memix.core.domain.project.LookPart

/** The Copy look sheet (L-50): [parts] are the switches that start on; [othersMove]: another clip has keyframes that move it, and keeps its own place. */
@Immutable
data class CopyLookSheetUi(val parts: Set<LookPart>, val othersMove: Boolean)
