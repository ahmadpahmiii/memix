// In Media3's own package on purpose: the switch below is package-private. Delete this file once Media3 either fixes the
// fault or makes the switch public.
package androidx.media3.transformer

import android.annotation.SuppressLint
import androidx.annotation.OptIn
import androidx.media3.common.util.ExperimentalApi
import androidx.media3.common.util.UnstableApi

/**
 * For a player that composites several video sequences: with pre-warming on, Media3 1.11.1 never starts the video of a
 * sequence's next clip, so the picture stays frozen at the first cut (BUG-004).
 */
@OptIn(UnstableApi::class, ExperimentalApi::class)
@SuppressLint("VisibleForTests")
internal fun CompositionPlayer.Builder.disableVideoPrewarming(): CompositionPlayer.Builder = setVideoPrewarmingEnabled(false)
