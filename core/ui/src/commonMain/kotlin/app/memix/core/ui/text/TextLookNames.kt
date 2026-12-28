package app.memix.core.ui.text

import memix.core.ui.generated.resources.Res
import memix.core.ui.generated.resources.look_name_alert
import memix.core.ui.generated.resources.look_name_caption_bar
import memix.core.ui.generated.resources.look_name_cartoon
import memix.core.ui.generated.resources.look_name_classic
import memix.core.ui.generated.resources.look_name_drama
import memix.core.ui.generated.resources.look_name_highlight
import memix.core.ui.generated.resources.look_name_movie_title
import memix.core.ui.generated.resources.look_name_neon
import memix.core.ui.generated.resources.look_name_shout
import memix.core.ui.generated.resources.look_name_typed_note
import org.jetbrains.compose.resources.StringResource

/** The name of text look [id] ([app.memix.core.model.project.TextLookCatalog]). */
fun textLookNameOf(id: String): StringResource? = when (id) {
    "classic" -> Res.string.look_name_classic
    "shout" -> Res.string.look_name_shout
    "caption_bar" -> Res.string.look_name_caption_bar
    "highlight" -> Res.string.look_name_highlight
    "neon" -> Res.string.look_name_neon
    "typed_note" -> Res.string.look_name_typed_note
    "drama" -> Res.string.look_name_drama
    "cartoon" -> Res.string.look_name_cartoon
    "movie_title" -> Res.string.look_name_movie_title
    "alert" -> Res.string.look_name_alert
    else -> null
}
