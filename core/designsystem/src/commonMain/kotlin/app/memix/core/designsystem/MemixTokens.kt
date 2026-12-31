package app.memix.core.designsystem

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.shadow.Shadow
import androidx.compose.ui.unit.DpOffset
import androidx.compose.ui.unit.dp

// Values mirror design/tokens.json; change them there first (design-tokens skill).

object MemixColors {
    val canvas = Color(0xFF111111)
    val stage = Color(0xFF000000)
    val surface = Color(0xFF1B1B1B)
    val surfaceRaised = Color(0xFF2C2C2C)
    val hairline = Color(0xFF393939)
    val text = Color(0xFFF2F2F2)
    val textSecondary = Color(0xFFA6A6A6)
    val textMuted = Color(0xFF949494)
    val primary = Color(0xFF2BB3F3)
    val primaryPressed = Color(0xFF189BD8)
    val primarySubtle = Color(0x292BB3F3)
    val onPrimary = Color(0xFF111111)
    val selection = Color(0xFFFFFFFF)
    val trackVideo = Color(0xFF3D3D3D)
    val trackText = Color(0xFFE78E40)
    val trackSticker = Color(0xFFD8AE31)
    val trackMemeSound = Color(0xFF2BB3F3)
    val trackAudio = Color(0xFF3DAE79)
    val trackEffect = Color(0xFFAA84EB)
    val onTrack = Color(0xFF111111)
    val danger = Color(0xFFF6574C)
    val dangerPressed = Color(0xFFE04E43)
    val success = Color(0xFF3BCE7B)
    val focusRing = Color(0xFFFFFFFF)
    val scrim = Color(0xB3000000)
    val google = Color(0xFFF2F2F2)
    val googlePressed = Color(0xFFD9D9D9)
    val onGoogle = Color(0xFF1F1F1F)
}

object MemixSpacing {
    val space1 = 4.dp
    val space2 = 8.dp
    val space3 = 12.dp
    val space4 = 16.dp
    val space5 = 20.dp
    val space6 = 24.dp
    val space8 = 32.dp
    val space10 = 40.dp
}

object MemixShapes {
    val radiusSm = RoundedCornerShape(6.dp)
    val radiusMd = RoundedCornerShape(10.dp)
    val radiusLg = RoundedCornerShape(16.dp)
    val radiusLgTop = RoundedCornerShape(topStart = 16.dp, topEnd = 16.dp)
    val radiusFull = RoundedCornerShape(percent = 50)
}

object MemixStroke {
    val strokeHairline = 1.dp
    val strokeSelection = 2.dp
    val strokeFocus = 2.dp
}

object MemixSize {
    val touchTarget = 48.dp
    val navHeight = 64.dp
    val toolbarHeight = 72.dp
    val toolItemWidth = 64.dp
    val trackHeightVideo = 40.dp
    val trackHeight = 28.dp
    val playheadWidth = 2.dp
    val playheadHeadSize = 12.dp
    val trimHandleWidth = 12.dp
    val iconSmall = 16.dp
    val railHeight = 4.dp

    /** A keyframe's diamond on the timeline's marker row and its badge; the selected one is larger (P4-02b). */
    val keyframeMarkerSize = 10.dp
    val keyframeMarkerSizeSelected = 14.dp

    /** A beat marker's downward triangle on the ruler, as its width (its height is three quarters of it); the selected one is larger (P4-14). */
    val beatMarkerSize = 8.dp
    val beatMarkerSizeSelected = 12.dp

    /** The drawn height of a chip and of the "+ Zoom" switch (its target is still [touchTarget]); `chip-height` in design/tokens.json. */
    val chipHeight = 36.dp

    /** The beat bar's Tap beat pad (P4-14): at least this wide and this tall; `beat-pad-width` and `beat-pad-height` in design/tokens.json. */
    val beatPadWidth = 120.dp
    val beatPadHeight = 56.dp

    /** The white scale-and-rotate handle on a selected caption on the preview; its target is still [touchTarget]. */
    val canvasHandleSize = 24.dp
    /** A censor's edge handle: a white bar 20 dp long and 6 dp thick in the middle of each edge (P2-05). */
    val edgeHandleLength = 20.dp
    val edgeHandleThickness = 6.dp
    val filterTileSize = 72.dp

    /** The color wheel of the color panel (L-21). */
    val wheelSize = 128.dp

    /** A color swatch's circle, drawn in a [touchTarget] square. */
    val swatchSize = 32.dp

    /** The play disc over a video that isn't playing (the Exported screen, P1-12); `play-disc-size` in design/tokens.json. */
    val playDiscSize = 56.dp

    /** The camera's record button and the red disc in it (L-64); `record-button-size` and `record-disc-size` in design/tokens.json. */
    val recordButtonSize = 72.dp
    val recordDiscSize = 56.dp

    /** The square thumbnail at the start of a list row (a draft's first frame, P1-14); `list-thumb-size` in design/tokens.json. */
    val listThumbSize = 56.dp

    /** The square thumbnail at the start of a LayerRow in the photo editor's Layers panel (P2-01); `layer-thumb-size` in design/tokens.json. */
    val layerThumbSize = 40.dp

    /** The least height of a share tile on the Exported screens (P5-05); `share-tile-height` in design/tokens.json. */
    val shareTileHeight = 72.dp

    /** The side of another app's own launcher icon on a share tile (P5-05); `app-icon-size` in design/tokens.json. */
    val appIconSize = 32.dp

    /** The poster height of the cards in Home's Trending templates row (L-03); `home-poster-height` in design/tokens.json. */
    val homePosterHeight = 192.dp
    val quickWordsMaxWidth = 176.dp

    /** The square icon chip over a picture (the type badge on a draft's thumbnail, P1-14); `badge-size` in design/tokens.json. */
    val badge = 20.dp

    /** A medium glyph: the search field's magnifier, the glyphs in SoundRow's play disc and Use block (P3-02); `icon-medium` in design/tokens.json. */
    val iconMedium = 20.dp

    /** A decorative icon that leads a block: an empty state's and the Create sheet's editor rows'; `icon-large` in design/tokens.json. */
    val iconLarge = 32.dp

    /** The least height of the Create sheet's Video meme and Photo meme rows; `entry-row-height` in design/tokens.json. */
    val entryRowHeight = 88.dp

    /** The speed curve graph and its points (P4-09b); `curve-graph-height`, `curve-point-size` and `curve-point-size-selected` in design/tokens.json. */
    val curveGraphHeight = 96.dp
    val curvePointSize = 12.dp
    val curvePointSizeSelected = 16.dp

    /** SoundRow's play disc and its loading placeholder (P3-02); `sound-disc-size` in design/tokens.json. */
    val soundDiscSize = 40.dp

    /** The visible side of SoundRow's blue Add block, inside a `touch-target` square (P3-05); `sound-add-size` in design/tokens.json. */
    val soundAddSize = 36.dp

    /** The dot inside a selected radio mark (40% of the 20 dp disc; the Report pane, P3-10); `radio-dot-size` in design/tokens.json. */
    val radioDotSize = 8.dp

    /** One waveform bar's width, and the gap between bars (P3-03); `waveform-bar-width` and `waveform-bar-gap` in design/tokens.json. */
    val waveformBarWidth = 2.dp
    val waveformBarGap = 2.dp

    /** A waveform's height in a SoundRow and in the details sheet (P3-03); `waveform-height` and `waveform-height-large`. */
    val waveformHeight = 24.dp
    val waveformHeightLarge = 56.dp

    /** Opacity of the on-track waveform inside a meme sound or audio clip (P3-09); `waveform-clip-opacity`. */
    const val waveformClipOpacity = 0.6f

    /** A row on the WhatsApp Packs screen (P2-09), its minimum height; `pack-row-height` in design/tokens.json. */
    val packRowHeight = 72.dp
    /** A row in the Emojis sheet of the pack builder (P2-09); `emoji-row-height` in design/tokens.json. */
    val emojiRowHeight = 64.dp
    /** The tray icon on the Added page (P2-09); `pack-tray-size` in design/tokens.json. */
    val packTraySize = 96.dp
    /** The minimum width of a sticker grid tile (P2-14, P2-09); `grid-tile-min` in design/tokens.json. */
    val gridTileMin = 96.dp
    /** A full-width row that opens another screen, such as "WhatsApp packs" in the Stickers sheet (P2-09); `nav-row-height` in design/tokens.json. */
    val navRowHeight = 56.dp
    /** The widest a single column of memes gets (L-73); `content-max-width` in design/tokens.json. */
    val contentMaxWidth = 480.dp
    /** The picture of a meme in My memes (L-73); `post-thumb-size` in design/tokens.json. */
    val postThumbSize = 96.dp
    /** Somebody's photo next to their name in the hub (L-77); `avatar-size` in design/tokens.json. */
    val avatarSize = 40.dp
    /** The user's own photo where they change it (L-77); `avatar-large-size` in design/tokens.json. */
    val avatarLargeSize = 96.dp
    /** Share of the window height a content sheet may use before its content scrolls; `sheet-max-height-fraction` in design/tokens.json. */
    const val sheetMaxHeightFraction = 0.7f
    /** Share of the window height the pack builder's pinned bottom area may take at large font; `pinned-bar-max-fraction` in design/tokens.json. */
    const val pinnedBarMaxFraction = 0.4f
}

object MemixElevation {
    val shadowSheet = Shadow(radius = 24.dp, color = Color(0x80000000), offset = DpOffset(0.dp, (-8).dp))
    val shadowFloat = Shadow(radius = 24.dp, color = Color(0x66000000), offset = DpOffset(0.dp, 8.dp))
}

object MemixMotion {
    const val durationPress = 120
    const val durationSheet = 200
    const val durationScreen = 320
    const val durationBonk = 240

    /** One sweep of the indeterminate progress bar (3 x [durationScreen]); linear, repeating. See `duration-indeterminate` in the design system. */
    const val durationIndeterminate = 960
}
