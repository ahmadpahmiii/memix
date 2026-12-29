package app.memix.core.model.project

/** The fixed numbers of Replay (L-37, spec docs/ux/specs/L-37-replay.md). It is saved as an ordinary clip and an ordinary effect, so a change here never changes an old draft. */
object ReplayCatalog {
    /** Its tile's id in the Meme moments sheet. */
    const val ID = "replay"

    /** How much of the clip before the playhead plays again; less when the clip has only just started, but not under [SHORTEST_US]. */
    const val LENGTH_US = 2_000_000L
    const val SHORTEST_US = 300_000L

    /** Half as fast as the first time. */
    const val SPEED_SHARE = 0.5f

    /** Slow push, at full strength: the picture ends a third bigger, and Pick a spot aims it at a face. */
    const val ZOOM_EFFECT_ID = "slow_push"
}
