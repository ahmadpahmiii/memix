package app.memix.engine.video.compositor

/**
 * How many videos the iOS preview and export decode at the same time, for `OverlayAdmission`: the main clip and every overlay video showing at once each hold a
 * hardware decoder. AVFoundation decodes only the tracks the current instruction needs (each instruction lists them), so the count is the main clip plus the
 * overlays showing at that moment. Apple publishes no number; hardware H.264 and HEVC decoding of several 1080p streams at once is reported to hold on current
 * iPhones up to about 4 to 8. Starts at 4 until measured on a phone (hand check P7-04b 5), then raised or lowered here. Overlays over the budget are left out whole,
 * the top layer kept first, exactly as on Android (`skippedOverlayIds`).
 */
internal const val IOS_VIDEO_DECODER_BUDGET = 4
