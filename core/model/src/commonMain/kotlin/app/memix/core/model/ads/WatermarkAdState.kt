package app.memix.core.model.ads

/** What the Export sheet's watermark row shows (spec P5-02 → States). The consent-limited look is [Available]: nothing differs. */
enum class WatermarkAdState {
    /** An ad can be asked for: Remove. Also while it loads silently, and in a consent region with no answer yet. */
    Available,

    /** After a tap, the ad is not ready yet: "Loading ad…", taps ignored. */
    Loading,

    /** The reward is held: the next export has no mark. No button. */
    Done,

    /** The ad closed before the reward point: Remove again. */
    ClosedEarly,

    /** No ad was available, or it failed to show: Try again. */
    NoFill,

    /** The phone has no connection: Try again. */
    Offline,
}
