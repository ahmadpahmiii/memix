# Handoff: P7-07a, background removal on iOS with Apple Vision

Status: **in progress** (updated as the ticket is built). Type-checked on Linux (`:engine:segmentation:compileIosMainKotlinMetadata`, `:engine:video:compileIosMainKotlinMetadata`); nothing has run on a Mac or iPhone. Provisional accept only when CI's iOS framework link is green on this branch.

## Photo (done)

`VisionPhotoSegmenter` (`engine/segmentation/src/iosMain`): ImageIO decodes at 1024 px long side with the EXIF turn (the size Android's mask has), `VNGenerateForegroundInstanceMaskRequest` on a `VNImageRequestHandler`, the mask of **all** instances (`allInstances`; ML Kit's foreground confidence mask also joins every subject) from `generateScaledMaskForImageForInstances` (image size, `CF_RETURNS_RETAINED` per the SDK header, so released with `CVPixelBufferRelease`), written as an 8-bit grayscale PNG through ImageIO. Nothing found below `SegmentationLimits.NOTHING_FOUND_BELOW_COVERAGE`. The model is part of iOS 17, so `modelState` is always `Ready`.

## Video people cut (done)

`IosPersonVideoCutter`, `IosPersonMaskModel` (`VNGeneratePersonSegmentationRequest`, quality Balanced, one `VNSequenceRequestHandler` per clip), `IosVideoFrameReader` (AVAssetReader on a composition with a 1/30 s frame duration, the file's turn and a shrink to 256 px, BGRA), `IosCutOutFiles` (the cache on NSFileManager, atomic writes). `MaskTrackWriter` moved to `commonMain` (with `MaskFrameStore`) so both platforms keep the same cut (gap hold, empty runs). Same events, same cache layout (`CutOutCacheLayout`, `CutOutMaskCodec`), same frame index (`CutOutVideoCatalog.indexAt`, counted from the first slot of the range), same resume.

## Decisions (owner rule: take the recommendation, list it)

1. Mask size for photos: the decode size (1024 long side), as Android, not the original size.
2. Person quality Balanced (512 x 288 masks, averaged down to 256): Fast is blocky at the edge, Accurate is 1920 wide and costs a second per frame on older phones.
3. Heat: iOS `thermalState` Serious pauses (CoolingDown), Critical fails (THERMAL); Android's SEVERE and EMERGENCY.
4. The app in the background pauses the cut (Vision has no GPU there) instead of failing every frame.
5. The cut runs on its own thread (`newSingleThreadContext`), as Android's limited IO thread: Dispatchers.IO is not public in Kotlin/Native.
6. `GC.schedule()` once per second of footage: Kotlin cannot release Vision's Objective-C objects by hand.
