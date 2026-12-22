package app.memix.platform.services

import kotlin.time.Duration.Companion.minutes

/** How a full-screen ad's time on screen ended (P5-02, P5-03). */
internal enum class AdShowEnd {
    /** The SDK said it could not show the ad. */
    FailedToShow,

    /** It came up and the person closed it. */
    Closed,

    /** It did not come up within the start timeout. The SDK cannot cancel a show, so it may still appear late. */
    NeverCameUp,

    /** It came up and no close arrived within [MAX_AD_WAIT]. */
    NeverClosed,
}

internal val MAX_AD_WAIT = 10.minutes

