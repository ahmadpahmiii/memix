package app.memix.core.ui.person

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import app.memix.core.designsystem.MemixColors
import app.memix.core.designsystem.MemixMotion
import app.memix.core.designsystem.MemixShapes
import app.memix.core.designsystem.MemixSize
import app.memix.core.designsystem.MemixTheme
import app.memix.core.designsystem.Text
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade

private const val LETTER_SHARE = 0.45f

/**
 * Somebody's photo in the hub (L-77) in a circle, or the first letter of their [name] while they have none or it can't be loaded. [picked]: a photo that is only on this phone yet.
 * Always next to the name, which screen readers get.
 */
@Composable
fun Avatar(name: String, photoUrl: String?, modifier: Modifier = Modifier, size: Dp = MemixSize.avatarSize, picked: ImageBitmap? = null) {
    Box(modifier.size(size).clip(MemixShapes.radiusFull).background(MemixColors.surfaceRaised).clearAndSetSemantics {}, contentAlignment = Alignment.Center) {
        // A drawing more than a text: it fills its circle the same at any font size.
        val letterSize = with(LocalDensity.current) { (size * LETTER_SHARE).toSp() }
        if (picked == null) Text(name.firstOrNull { it.isLetterOrDigit() }?.uppercase().orEmpty(), MemixTheme.type.bodyStrong.copy(fontSize = letterSize, lineHeight = letterSize), color = MemixColors.textSecondary, maxLines = 1)
        when {
            picked != null -> Image(picked, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            photoUrl != null -> {
                val context = LocalPlatformContext.current
                val request = remember(photoUrl, context) { ImageRequest.Builder(context).data(photoUrl).memoryCacheKey(photoUrl).crossfade(MemixMotion.durationPress).build() }
                AsyncImage(request, contentDescription = null, Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
            }
        }
    }
}
