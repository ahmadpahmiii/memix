# Handoff: P7-09a, the iOS photo engine and the WhatsApp hand-off

Status (updated after the review pass): **written; type-checked on Linux** (`:engine:photo`, `:engine:video`, `:platform:services` and `:composeApp` `compileIosMainKotlinMetadata`); **nothing has run on a Mac or iPhone.** Android: `:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `checkTranslations` and the R8 `bundleRelease` (see "Checks run" for the result). Provisional accept only when CI's iOS framework link is green on this branch. Hand checks: `docs/qa/phase-7/engineer-hand-checks.md` -> P7-09b. Design: `docs/TECHNICAL_DESIGN.md` -> iOS photo engine (P7-09a). No spec (the UI is shared Compose), no tokens; nothing for the designer except the open question under "Gaps".

## What is built

| Piece | Where | Android twin |
| --- | --- | --- |
| Decoder (EXIF turn, never upscaled, HEIC, first frame of GIF/WebP) | `IosSceneImageSource`, `ImageIoSource`, `CgPixels` | `AndroidSceneImageSource` |
| File existence | `ImageFiles` (`NSFileManager`), bound as `isFilePresent` of the shared `PhotoSceneRenderer` | `File.exists` |
| Export: JPG, PNG (ImageIO), GIF (shared `GifSceneEncoder`), Photos save | `IosPhotoRenderer`, `ImageIoEncoder` | `AndroidPhotoRenderer`, `PictureTarget` |
| Make it a video meme | `IosScenePictureBaker` (JPEG 95) | `AndroidScenePictureBaker` |
| Exported screen picture and GIF loop | `IosSavedPictureSource` | `AndroidSavedPictureSource` |
| Animated stickers (GIF, animated WebP) | `IosAnimatedPicture` | `AndroidAnimatedPicture` |
| Color tools | `IosImageToolRenderer.process` runs the shared pure-Kotlin `ImagePipeline` (`isSupported` true) | `AndroidImageToolRenderer` |
| Photo text and the free export's mark | `IosSceneCaptions`, `SceneWatermark` (`:engine:video`) on `CoreTextCaptionLayout` and `CaptionPainter` | `AndroidSceneCaptions` |
| WebP with alpha, tray PNG | `IosStickerPackEncoder`, `SkiaWebp`; the quality bisection is now shared: `StickerQualitySearch` (commonMain), which `AndroidStickerPackEncoder` calls too | `AndroidStickerPackEncoder` |
| WhatsApp hand-off | `WhatsAppStickerPayload`, `WhatsAppPackLauncher.ios.kt` (`IosWhatsAppPackLauncher`, `IosWhatsAppStickers`) in `:platform:services` | `StickerPackProvider`, `WhatsAppPackLauncher.android` |
| Strings | none to add: the five carried-over ones (`share_photos`, `share_photos_a11y`, `share_photos_failed`, `export_saved_ios`, `export_photos_denied`) landed earlier in all five languages (`checkTranslations` passes) | |

Every `TODO(P7-09)` and "until P7-09" in code and docs is replaced.

## How the verification of APIs went

- **ImageIO decode:** `CGImageSourceCreateThumbnailAtIndex` with `kCGImageSourceCreateThumbnailWithTransform` and `kCGImageSourceThumbnailMaxPixelSize`, the same calls P7-03c and P7-07a already use. The limit is capped by the file's own size because ImageIO stretches a small file to the limit (found by P7-07a).
- **WebP encode in ImageIO:** I found no Apple page that documents a WebP encoder (Apple documents WebP decode and the WebP property dictionary since iOS 14); a developer-forum thread reports `CGImageDestination` failing with "unsupported file format org.webmproject.webp". **Not proven either way on a device**, so the decision below does not rely on it.
- **WhatsApp iOS format:** read from WhatsApp's official repository `github.com/WhatsApp/stickers` (`iOS/README.md` and `iOS/WAStickersThirdParty/Interoperability.swift`, 21 Dec 2026): pasteboard type `net.whatsapp.third-party.sticker-pack`, JSON with `identifier`, `name`, `publisher`, `tray_image` (Base64 PNG), `stickers[]` (`image_data` Base64 WebP, `emojis`, `accessibility_text`), pasteboard options `localOnly` and a 60 s expiry, then `whatsapp://stickerPack`; limits 96 x 96 tray at 50 KB, 512 x 512 stickers at 100 KB, 3 to 30 stickers. All of it matches what `StickerPackLimits` and the Android encoder already produce. Verified from the official repo, not from a phone.
- UIPasteboard, Photos: the existing `IosPasteboard.putData` (options `UIPasteboardOptionLocalOnly`, `UIPasteboardOptionExpirationDate`) and `PhotosSaver` (add-only) are reused unchanged.

## Decisions (owner rule: take the recommendation, list it; the PM logs from here)

1. **WebP by Skia, not ImageIO** (recommended in the brief). One encoder family on both platforms, no new native dependency, and Skia is already linked for PNG. Logged in TECHNICAL_DESIGN -> Decisions.
2. **JPEG and PNG by ImageIO**, as the ticket says, not Skia. Cost: JPEG sizes at the same quality number are similar, not identical, to Android's libjpeg-turbo (check 4 measures it).
3. **The quality search moved to `commonMain`** (`StickerQualitySearch`) rather than copying the bisection; Android's encoder now calls it and behaves as before (same 95 and 40 bounds, same 100,000 byte limit).
4. **An export is a file in `Caches/photo-exports`, and its absolute path is the result's `location`.** Save then adds it to Photos through `Sharer` (add-only), never reading the library, and never fails the export when Photos refuses. This is the same contract `IosSharer` already documents for a `file://` or `/` location, and it makes the Exported screen's decode, Copy and share row work without a read permission. `deleteOldCopies` clears the caches folders at start (a refused-Photos file is therefore gone after a restart, as the video exporter's `discardAll` also does).
5. **Colors by the shared `ImagePipeline` on Skia pixels**, not Core Image: the pipeline is pure Kotlin, so no approximation.
6. **Photo text uses the compositor's layout and painter** and paints a caption once per size into a cached picture (half-pixel steps, a quarter of headroom). Pinching a caption repaints only when it outgrows the picture.
7. **The mark on photos is drawn by `SceneWatermark`**, not `IosWatermark`: the photo path must be synchronous and `IosWatermark.prepare()` is suspending, while the caption fonts (Anton included) are already loaded by `PrepareCaptionsUseCase` before the scene draws.
8. **WhatsApp packs have their own gate**, `WHATSAPP_PACKS_PASSED_TEST = false` (it is what `IosWhatsAppStickers.isSupported` returns). The share row's `WHATSAPP_ROUTE_PASSED_TEST` in `IosSharer` is untouched, as the brief says: the video hand-off and the sticker hand-off are different routes with different evidence (the sticker one is officially documented, the video one is not), so one test shouldn't switch both. Merging them is one line.
9. **iOS gives no "was it added" answer**, so `IosWhatsAppStickers.check` says `ADDED` for a pack handed over in this run once the user is back in Memix (and `NOT_ADDED` before, so the launch proceeds; `NOT_INSTALLED` when `whatsapp://` can't be opened). Optimistic: a Cancel in WhatsApp is invisible, and Memix would then record "added" (`markAdded`) and say "Update in WhatsApp" next time. Cheap to correct later; the P7-09b test (check 13) reports what WhatsApp does.
10. **`launch` returns at once** (WhatsApp can be opened) and reads and encodes the pack (a few MB of Base64) off the main thread, then writes the pasteboard and opens the URL on the main thread. A pack that can't be read ends like a return (`onReturned`), so the screen says it wasn't added.
11. **Work runs on `Dispatchers.Default`** everywhere (`Dispatchers.IO` is not public on Native), each decode, encode and caption paint inside an `autoreleasepool`.
12. **Disk full** is `storage_full` when a failed write leaves under 20 MB free (ImageIO and stdio report only "failed").
13. **No new strings, tokens, events or schema change.**

## Approximate or different from Android

- **JPEG size and look** at a given quality differ a little (ImageIO against libjpeg-turbo).
- **The mark's left edge** is the text origin, not the ink (Android trims the font's left bearing): about one pixel at 1080 px. The shadow blur is Skia's sigma rule converted to Core Graphics' blur (twice a sigma), not a pixel match.
- **Captions** are a cached bitmap drawn with `FilterQuality.Medium`, Android draws the text as vectors every frame: edges can differ by a fraction of a pixel when the picture is scaled; the layout, fonts, outline, shadow and box are the same code as the iOS video.
- **Animated sticker frames** come from ImageIO's composited frames; delays come from the file (GIF unclamped delay, WebP delay), the default 0.1 s when missing.
- **Skia WebP at quality 95** is the same library as Android's `WEBP_LOSSY`; sizes should match closely but are unmeasured.
- **Debug photo scenes** (`writeDebugPhotos`, `writeDebugPng`) stay Android-only; iOS is checked through the real editor.

## Review pass (code review passed with no must-fix; should-fixes and the new spec applied)

**Photo Exported screen on iOS** (spec `docs/ux/specs/P7-09-photo-exported-ios.md`, replaces the gap that was listed here):
- `RenderedPhoto.savedTo: SavedTo` (the video's enum, default `GALLERY`: Android unchanged). `IosPhotoRenderer.saveToPhotos` reports the real result: `requestGalleryAccess()` false is `NOT_SAVED`, `saveToGallery` false or an exception is `SAVE_FAILED`, success is `PHOTOS`.
- `PhotoExportedViewModel` keeps `savedTo` and `saving`; `PhotoExportedScreen` shows the `export_saved_ios` pill (format and pixel size), or `export_photos_denied_photo` with Secondary Open settings, or `export_photos_failed_photo` with Secondary Try again (busy while it saves). `ON_RESUME` saves again only for the refused state and swaps the message for the pill in place (a polite live region on each, no motion, the success haptic when the pill first shows); Try again re-saves the same file with no render. The share row is More only in both unsaved states (`ShareRowController.moreOnly`, which also hides WhatsApp). Open settings reuses `rememberOpenAppSettings` through a new `onOpenSettings` parameter. Only existing components (`StatusPill`, `Button`, `ShareRow`), tokens only.
- The sheet's Save button is `photo_export_save_ios` when `PhotoRenderer.savesToPhotos` (true only on iOS; `ExportPhotoUseCase.savesToPhotos`, `PhotoExportSheetUi.savesToPhotos`).
- **Strings** `export_photos_denied_photo`, `export_photos_failed_photo` (`:feature:export`) and `photo_export_save_ios` (`:feature:photo-editor`) in en, id, es, pt, hi exactly as the spec gives them; `checkTranslations` passes; review packages regenerated (`python3 -I scripts/l10n/build_review_packages.py`; its one "over budget" string per language was there before).
- **Analytics (final pass, the coordinator's decision under the owner's standing rule; the PM logs it):** no new event. A Photos save that fails after a good render (access on) logs `export_fail` with `error_code` **`save_failed`** (`ExportPhotoUseCase`, once, at the render's end; a failed retry logs nothing more). A refusal (access off) is not logged. It is a string constant in the use case, not an `ExportError` value (every screen maps those to copy); `docs/qa/phase-5/analytics-audit.md` lists it.
- **Final polish:** returning from Settings with access on but a failing re-save now shows the save-failed state (`SaveToGalleryUseCase.isAccessRefused`, a non-prompting read of `Sharer.galleryTile`; Android false); `refreshAfterResume` has a `Job` guard and both re-saves catch exceptions; `Pixmap`s from `peekPixels()` are closed; a mark that failed for a size is remembered so a GIF logs once.

**Should-fixes and nits:**
- S1 decode memory: `CGImageRef.toImageBitmap` draws into a Skia `Bitmap`'s memory (`allocPixels`, `peekPixels().addr`, `setImmutable`, `asComposeImageBitmap`), one `CGImage` plus one bitmap; `bitmapOf` writes the ints straight into an UNPREMUL bitmap; `process` reads straight alpha with `Image.readPixels(Pixmap)` into an UNPREMUL bitmap and then the ints the pipeline needs. The skiko API names (`Bitmap.allocPixels`, `peekPixels`, `Pixmap.addr` as a `NativePointer`, `Image.readPixels(Pixmap, x, y, cache)`) were found by compiling against skiko 0.150.1; the `ByteArray` copies are gone from the decode path. `fitInSquare` keeps its byte array (it feeds Skia's WebP encoder, which wants bytes).
- S3 the mark is cached per `(width, height)` in `IosSceneCaptions`. S4 a failed mark is logged as an error, after a fallback to the system bold font when Anton can't be made. S5 the pack id is added before the URL opens and taken back when it fails. S6 a failed open clears the pasteboard (`IosPasteboard.clear`).
- Nits: export file names carry the millisecond and a counter; `IosSceneImageSource` falls back to the decoded `CGImage`'s size when ImageIO gives none; `ImageFiles.exists` and `existingUrl` reject folders; the `typeRef` leak in `writeTo` (when the URL can't be bridged) is fixed. **Not applied:** `ImageBitmap.readPixels(IntArray)` instead of the per-pixel loop: its alpha rule (straight or premultiplied) is not confirmed in skiko, and the loop is over memory Skia already converted to straight alpha.
- Hand checks: check 1 is now "Skia WebP encode returns bytes on the device", the 12 MP peak is in check 4, WhatsApp's acceptance of an empty `accessibility_text` is in check 14, and the spec's QA states (with screenshots for `docs/ux/reviews/P7-09a/`, which I could not take: no Mac or iPhone here) are check 15.

## Not verified (needs the Mac and iPhone: P7-09b)

Everything runtime: ImageIO's orientation and size on real files (the HEIC pick, a 48 MP photo's peak memory), sRGB conversion of Display P3, the `CGBitmapContext` over pinned arrays (the image is released inside the pin), JPEG sizes against Android, Skia's WebP encoder on iOS (`EncodedImageFormat.WEBP` is assumed to be built into skiko's iOS binaries), the straight-alpha `readPixels` in the color tools, the caption cache under a pinch, the mark's position and shadow, Photos save (dialog, denied, re-save), the pasteboard and `whatsapp://stickerPack` (the whole route is gated off), the GIF write through stdio, every number.

## Checks run

See the commit message and `docs/pm/STATUS.md` (written by the PM from this file). Local on Linux: the four iOS `compileIosMainKotlinMetadata` tasks, `:androidApp:assembleDebug`, `lint`, `compileCommonMainKotlinMetadata`, `checkTranslations`, `bundleRelease` (R8). CI's iOS framework link is the acceptance.
