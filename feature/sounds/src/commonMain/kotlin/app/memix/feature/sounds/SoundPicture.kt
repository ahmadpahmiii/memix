package app.memix.feature.sounds

import androidx.compose.foundation.Image
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.ContentScale
import app.memix.core.designsystem.MemixMotion
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import coil3.request.crossfade
import memix.feature.sounds.generated.resources.Res
import memix.feature.sounds.generated.resources.sound_awkward_crickets
import memix.feature.sounds.generated.resources.sound_boing
import memix.feature.sounds.generated.resources.sound_cartoon_fall
import memix.feature.sounds.generated.resources.sound_deep_boom
import memix.feature.sounds.generated.resources.sound_drum_roll
import memix.feature.sounds.generated.resources.sound_pop
import memix.feature.sounds.generated.resources.sound_record_scratch
import memix.feature.sounds.generated.resources.sound_sad_trombone
import memix.feature.sounds.generated.resources.sound_sitcom_laugh
import memix.feature.sounds.generated.resources.sound_whoosh
import memix.feature.sounds.generated.resources.sound_wrong_buzzer
import org.jetbrains.compose.resources.painterResource

/** The starter sounds' own pictures (L-12), by catalog id: drawn for Memix and bundled, so they show with no network. */
private val starterPictures = mapOf(
    "f23a5025-7b39-5b34-9a0c-40eac1a1a9e8" to Res.drawable.sound_sad_trombone,
    "c639dab2-ac87-5e0d-8dc7-29ffe2ab038d" to Res.drawable.sound_record_scratch,
    "f152c936-e835-5dc6-845e-072223b720b0" to Res.drawable.sound_boing,
    "0f8b7c33-2030-5d1a-b120-5c0ca722a720" to Res.drawable.sound_sitcom_laugh,
    "0fa01b92-fb35-5afa-b1fd-c7c35f8e10cc" to Res.drawable.sound_whoosh,
    "5f573504-7617-55fd-ae51-e878602ff727" to Res.drawable.sound_deep_boom,
    "7afc46a0-5fd7-5eea-8360-4ee9f2be629d" to Res.drawable.sound_awkward_crickets,
    "b03bbcfb-075a-56aa-b83b-4075feefd73e" to Res.drawable.sound_wrong_buzzer,
    "af141ed9-45db-5cd9-ac73-b0fbe738917d" to Res.drawable.sound_cartoon_fall,
    "220984ab-11b6-59d9-b6f6-b08e81161df1" to Res.drawable.sound_drum_roll,
    "09f6fe7a-c6cb-5f1f-8104-c4f2f2804329" to Res.drawable.sound_pop,
)

/** The same drawings as choices for a sound the user shares (L-22). */
internal val starterDrawings = starterPictures.values.toList()

/**
 * What shows a sound's picture in its play button (L-12), or null for the plain play disc: a starter's bundled drawing, else the
 * catalog's picture at [url]. A picture that can't be loaded (offline and never seen) falls back to the disc.
 */
@Composable
internal fun rememberSoundPicture(soundId: String, url: String?): (@Composable (Modifier) -> Unit)? {
    var failed by remember(url) { mutableStateOf(false) }
    val drawing = starterPictures[soundId]
    return remember(drawing, url, failed) {
        when {
            drawing != null -> { modifier -> Image(painterResource(drawing), contentDescription = null, modifier = modifier) }
            url == null || failed -> null
            else -> { modifier -> CatalogPicture(url, onError = { failed = true }, modifier) }
        }
    }
}

@Composable
private fun CatalogPicture(url: String, onError: () -> Unit, modifier: Modifier) {
    val context = LocalPlatformContext.current
    val request = remember(url, context) { ImageRequest.Builder(context).data(url).crossfade(MemixMotion.durationPress).build() }
    AsyncImage(request, contentDescription = null, modifier = modifier, onError = { onError() }, contentScale = ContentScale.Crop)
}
