package app.memix.core.designsystem

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import memix.core.designsystem.generated.resources.Res
import memix.core.designsystem.generated.resources.anton_regular
import memix.core.designsystem.generated.resources.baloo2_extrabold
import memix.core.designsystem.generated.resources.bangers_regular
import memix.core.designsystem.generated.resources.caveat_brush_regular
import memix.core.designsystem.generated.resources.comic_neue_bold
import memix.core.designsystem.generated.resources.courier_prime_bold
import memix.core.designsystem.generated.resources.creepster_regular
import memix.core.designsystem.generated.resources.kalam_bold
import memix.core.designsystem.generated.resources.pacifico_regular
import memix.core.designsystem.generated.resources.pirata_one_regular
import memix.core.designsystem.generated.resources.poppins_bold
import memix.core.designsystem.generated.resources.press_start_2p_regular
import memix.core.designsystem.generated.resources.rozha_one_regular
import memix.core.designsystem.generated.resources.teko_bold
import memix.core.designsystem.generated.resources.titan_one_regular
import org.jetbrains.compose.resources.Font

/*
 * The caption fonts (spec P1-10 → Fonts) live with the interface fonts, so the video engine's caption renderer and the
 * Style panel's tiles load the same files. Which font is which (ids, files, fallback) is CaptionCatalog in :core:model.
 */

/**
 * The family a FontTile writes caption font [fontId]'s name in. A font without Devanagari shows its Hindi name in the face that
 * draws its Devanagari (CaptionCatalog's fallback; Classic's is Teko Bold, and "teko" asks for it in any language); an unknown id gets Classic.
 */
@Composable
fun captionFontFamily(fontId: String): FontFamily = when (if (usesHindiDisplayFace()) HINDI_FACES[fontId] ?: fontId else fontId) {
    "poppins" -> FontFamily(Font(Res.font.poppins_bold, FontWeight.Bold))
    "baloo2" -> FontFamily(Font(Res.font.baloo2_extrabold, FontWeight.ExtraBold))
    "kalam" -> FontFamily(Font(Res.font.kalam_bold, FontWeight.Bold))
    "rozha" -> FontFamily(Font(Res.font.rozha_one_regular, FontWeight.Normal))
    "teko" -> FontFamily(Font(Res.font.teko_bold, FontWeight.Bold))
    "comic" -> FontFamily(Font(Res.font.comic_neue_bold, FontWeight.Bold))
    "bangers" -> FontFamily(Font(Res.font.bangers_regular, FontWeight.Normal))
    "titan" -> FontFamily(Font(Res.font.titan_one_regular, FontWeight.Normal))
    "brush" -> FontFamily(Font(Res.font.caveat_brush_regular, FontWeight.Normal))
    "pacifico" -> FontFamily(Font(Res.font.pacifico_regular, FontWeight.Normal))
    "courier" -> FontFamily(Font(Res.font.courier_prime_bold, FontWeight.Bold))
    "pixel" -> FontFamily(Font(Res.font.press_start_2p_regular, FontWeight.Normal))
    "creepster" -> FontFamily(Font(Res.font.creepster_regular, FontWeight.Normal))
    "pirata" -> FontFamily(Font(Res.font.pirata_one_regular, FontWeight.Normal))
    else -> if (usesHindiDisplayFace()) FontFamily(Font(Res.font.teko_bold, FontWeight.Bold)) else FontFamily(Font(Res.font.anton_regular, FontWeight.Normal))
}

private val HINDI_FACES = mapOf(
    "comic" to "kalam",
    "bangers" to "teko",
    "titan" to "baloo2",
    "brush" to "kalam",
    "pacifico" to "kalam",
    "courier" to "poppins",
    "pixel" to "teko",
    "creepster" to "rozha",
    "pirata" to "rozha",
)

/** The bytes of caption font file [fileName] (a CaptionCatalog file name), for the engine's renderer. Reads a file. */
suspend fun readCaptionFontFile(fileName: String): ByteArray = Res.readBytes("font/$fileName")
