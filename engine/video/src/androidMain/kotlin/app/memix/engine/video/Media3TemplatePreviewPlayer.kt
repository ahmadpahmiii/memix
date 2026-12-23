package app.memix.engine.video

import android.content.Context
import android.net.Uri
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.database.StandaloneDatabaseProvider
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.datasource.cache.CacheDataSource
import androidx.media3.datasource.cache.LeastRecentlyUsedCacheEvictor
import androidx.media3.datasource.cache.SimpleCache
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import app.memix.core.domain.Logger
import app.memix.core.domain.template.TemplatePreviewPlayer
import app.memix.core.domain.template.TemplatePreviewPlayers
import app.memix.core.domain.template.TemplatePreviewState
import java.io.File
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Opens the Template screen's previews (P4-05a). Every file is read through one on-disk cache, so a preview that has played
 * once plays again offline. The cache is opened on the loading thread the first time a file is read, never on the main thread.
 */
@OptIn(UnstableApi::class)
internal class AndroidTemplatePreviewPlayers(private val context: Context, private val logger: Logger) : TemplatePreviewPlayers {
    private val cachedDataSources: CacheDataSource.Factory by lazy {
        val cache = SimpleCache(File(context.cacheDir, CACHE_FOLDER), LeastRecentlyUsedCacheEvictor(CACHE_MAX_BYTES), StandaloneDatabaseProvider(context))
        CacheDataSource.Factory().setCache(cache).setUpstreamDataSourceFactory(DefaultHttpDataSource.Factory())
    }

    override fun open(url: String, startPlaying: Boolean, startPositionMs: Long): TemplatePreviewPlayer =
        Media3TemplatePreviewPlayer(context, url, startPlaying, startPositionMs, DataSource.Factory { cachedDataSources.createDataSource() }, logger)

    private companion object {
        const val CACHE_FOLDER = "template-previews"
        // About fifty previews at their 2 MB limit (spec P4-05 → Posters and the cache).
        const val CACHE_MAX_BYTES = 100L * 1024 * 1024
    }
}

/** One preview: muted, [TemplatePreviewPlayer.LOOP_COUNT] plays, then paused on the first frame. The player is the surface's. */
@OptIn(UnstableApi::class)
internal class Media3TemplatePreviewPlayer(
    context: Context,
    url: String,
    startPlaying: Boolean,
    startPositionMs: Long,
    dataSources: DataSource.Factory,
    private val logger: Logger,
) : TemplatePreviewPlayer {
    private val mutableState = MutableStateFlow(TemplatePreviewState(playing = startPlaying))
    override val state: StateFlow<TemplatePreviewState> = mutableState.asStateFlow()

    val player: ExoPlayer = ExoPlayer.Builder(context, DefaultMediaSourceFactory(dataSources)).build()
    private var playsFinished = 0

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) = mutableState.update { it.copy(playing = isPlaying) }

        override fun onRenderedFirstFrame() = mutableState.update { it.copy(firstFrameShown = true) }

        override fun onPlaybackStateChanged(playbackState: Int) {
            if (playbackState != Player.STATE_ENDED) return
            playsFinished++
            player.seekTo(0)
            if (playsFinished >= TemplatePreviewPlayer.LOOP_COUNT) player.pause()
        }

        override fun onPlayerError(error: PlaybackException) {
            logger.error(TAG, "A template preview couldn't play: ${error.errorCodeName}")
            mutableState.update { it.copy(playing = false, failed = true) }
        }
    }

    init {
        player.volume = 0f
        player.addListener(listener)
        player.setMediaItem(MediaItem.fromUri(Uri.parse(url)), startPositionMs)
        player.playWhenReady = startPlaying
        player.prepare()
    }

    override fun togglePlayback() {
        if (player.isPlaying) return player.pause()
        if (playsFinished >= TemplatePreviewPlayer.LOOP_COUNT) playsFinished = 0
        player.play()
    }

    override fun pause() = player.pause()

    override fun positionMs(): Long = player.currentPosition

    override fun toggleMuted() {
        val muted = !mutableState.value.muted
        // Focus is taken only while there is sound, so a muted preview never interrupts the user's music.
        player.setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MOVIE).build(), !muted)
        player.volume = if (muted) 0f else 1f
        mutableState.update { it.copy(muted = muted) }
    }

    override fun close() {
        player.removeListener(listener)
        player.release()
        mutableState.update { it.copy(playing = false) }
    }

    private companion object {
        const val TAG = "MemixTemplates"
    }
}
