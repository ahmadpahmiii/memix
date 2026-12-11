package app.memix.feature.templates

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import app.memix.core.designsystem.MemixMotion
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade

/**
 * A catalog poster, decoded at the size it is drawn and kept on the phone by the app's image loader (built in the composition
 * root), so it shows again offline. Fitted inside, never cropped: a caption at the top or bottom of a poster is the point of a
 * meme template. While it loads, or when [url] is null, the surface behind it shows.
 */
@Composable
internal fun PosterImage(url: String?, modifier: Modifier = Modifier) {
    if (url == null) return
    val context = LocalPlatformContext.current
    val request = remember(url, context) { ImageRequest.Builder(context).data(url).crossfade(MemixMotion.durationPress).build() }
    AsyncImage(request, contentDescription = null, modifier = modifier, contentScale = ContentScale.Fit)
}
