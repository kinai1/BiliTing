package com.tingbili.app.player

import android.content.Context
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackException
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.datasource.DefaultHttpDataSource
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.trackselection.DefaultTrackSelector
import com.tingbili.app.data.local.BookRecord
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch

data class SubtitleTrack(
    val id: String,
    val lan: String,
    val label: String,
    val url: String,
    val isAi: Boolean
)

data class SubtitleCue(
    val fromMs: Long,
    val toMs: Long,
    val content: String
)

data class SubtitleState(
    val enabled: Boolean = true,
    val loading: Boolean = false,
    val tracks: List<SubtitleTrack> = emptyList(),
    val selectedIndex: Int = 0,
    val cues: List<SubtitleCue> = emptyList()
)

class PlayerHolder(context: Context) {
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    private val dataSourceFactory = DefaultHttpDataSource.Factory()
        .setAllowCrossProtocolRedirects(true)
        .setConnectTimeoutMs(12_000)
        .setReadTimeoutMs(15_000)
        .setDefaultRequestProperties(
            mapOf(
                "Referer" to "https://www.bilibili.com/",
                "User-Agent" to "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
            )
        )

    private val trackSelector = DefaultTrackSelector(appContext).apply {
        parameters = buildUponParameters()
            .setRendererDisabled(C.TRACK_TYPE_VIDEO, true)
            .build()
    }

    private val _playerError = MutableStateFlow<String?>(null)
    val playerError: StateFlow<String?> = _playerError

    val player: ExoPlayer = ExoPlayer.Builder(appContext)
        .setMediaSourceFactory(DefaultMediaSourceFactory(dataSourceFactory))
        .setTrackSelector(trackSelector)
        .setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(C.USAGE_MEDIA)
                .setContentType(C.AUDIO_CONTENT_TYPE_SPEECH)
                .build(),
            /* handleAudioFocus = */ true
        )
        .setHandleAudioBecomingNoisy(true)
        .build()
        .apply {
            addListener(object : Player.Listener {
                override fun onPlayerError(error: PlaybackException) {
                    _playerError.value = error.errorCodeName
                }

                override fun onPlaybackStateChanged(playbackState: Int) {
                    if (playbackState == Player.STATE_READY) {
                        _playerError.value = null
                    }
                }
            })
        }

    private val _record = MutableStateFlow<BookRecord?>(null)
    val record: StateFlow<BookRecord?> = _record

    private val _subtitles = MutableStateFlow(SubtitleState())
    val subtitles: StateFlow<SubtitleState> = _subtitles

    private var subtitleJob: Job? = null
    private var loadedVideoKey: String = ""
    private var cueLoader: (suspend (String) -> List<SubtitleCue>)? = null
    private val cueCache = mutableMapOf<String, List<SubtitleCue>>()

    private var queue: List<PartItem> = emptyList()
    private var queueIndex = 0

    fun setAudioOnly(audioOnly: Boolean) {
        trackSelector.parameters = trackSelector.buildUponParameters()
            .setRendererDisabled(C.TRACK_TYPE_VIDEO, audioOnly)
            .build()
    }

    fun play(
        record: BookRecord,
        audioUrl: String,
        queue: List<PartItem>,
        positionMs: Long,
        speed: Float
    ) {
        _playerError.value = null
        _record.value = record
        this.queue = queue
        this.queueIndex = 0
        player.setMediaItem(
            MediaItem.Builder()
                .setUri(audioUrl)
                .setMediaMetadata(
                    MediaMetadata.Builder()
                        .setTitle(record.title)
                        .setArtist(record.owner)
                        .build()
                )
                .build()
        )
        player.playbackParameters = PlaybackParameters(speed)
        if (positionMs > 0L) {
            player.seekTo(positionMs)
        }
        player.playWhenReady = true
        player.prepare()
        player.play()
    }

    fun setError(message: String?) {
        _playerError.value = message
    }

    fun clearSubtitles() {
        subtitleJob?.cancel()
        loadedVideoKey = ""
        cueLoader = null
        cueCache.clear()
        _subtitles.value = SubtitleState(enabled = _subtitles.value.enabled)
    }

    fun loadSubtitles(
        bvid: String,
        cid: Long,
        tracksLoader: suspend (String, Long) -> List<SubtitleTrack>,
        cuesLoader: suspend (String) -> List<SubtitleCue>
    ) {
        val key = "$bvid:$cid"
        this.cueLoader = cuesLoader
        if (loadedVideoKey == key && _subtitles.value.tracks.isNotEmpty()) {
            return
        }
        subtitleJob?.cancel()
        loadedVideoKey = key
        cueCache.clear()
        val keepEnabled = _subtitles.value.enabled
        _subtitles.value = SubtitleState(enabled = keepEnabled, loading = true)

        subtitleJob = scope.launch {
            val tracks = runCatching { tracksLoader(bvid, cid) }.getOrDefault(emptyList())
            if (tracks.isEmpty()) {
                _subtitles.value = SubtitleState(enabled = _subtitles.value.enabled, loading = false)
                return@launch
            }
            val firstCues = runCatching { cuesLoader(tracks[0].url) }.getOrDefault(emptyList())
            cueCache[tracks[0].url] = firstCues
            _subtitles.value = SubtitleState(
                enabled = _subtitles.value.enabled,
                loading = false,
                tracks = tracks,
                selectedIndex = 0,
                cues = firstCues
            )
        }
    }

    fun setSubtitleEnabled(enabled: Boolean) {
        _subtitles.value = _subtitles.value.copy(enabled = enabled)
    }

    fun selectSubtitleTrack(index: Int) {
        val cur = _subtitles.value
        if (index !in cur.tracks.indices) return
        val track = cur.tracks[index]
        val cached = cueCache[track.url]
        if (cached != null) {
            _subtitles.value = cur.copy(
                enabled = true,
                loading = false,
                selectedIndex = index,
                cues = cached
            )
            return
        }
        val loader = cueLoader ?: return
        subtitleJob?.cancel()
        _subtitles.value = cur.copy(enabled = true, loading = true, selectedIndex = index, cues = emptyList())
        subtitleJob = scope.launch {
            val cues = runCatching { loader(track.url) }.getOrDefault(emptyList())
            cueCache[track.url] = cues
            _subtitles.value = _subtitles.value.copy(
                enabled = true,
                loading = false,
                selectedIndex = index,
                cues = cues
            )
        }
    }

    fun findCueAt(positionMs: Long): Pair<Int, SubtitleCue?> {
        val cues = _subtitles.value.cues
        if (cues.isEmpty()) return -1 to null
        var low = 0
        var high = cues.size - 1
        var candidate = -1
        while (low <= high) {
            val mid = (low + high) ushr 1
            val cue = cues[mid]
            if (cue.fromMs <= positionMs) {
                candidate = mid
                low = mid + 1
            } else {
                high = mid - 1
            }
        }
        if (candidate >= 0) {
            val cue = cues[candidate]
            if (positionMs <= cue.toMs + 150L) {
                return candidate to cue
            }
        }
        return -1 to null
    }

    fun currentQueue(): List<PartItem> = queue
    fun currentQueueIndex(): Int = queueIndex

    fun moveQueueTo(index: Int) {
        queueIndex = index.coerceIn(0, (queue.size - 1).coerceAtLeast(0))
    }

    fun updateRecord(record: BookRecord) { _record.value = record }

    fun togglePlay() {
        if (player.isPlaying) {
            player.pause()
            return
        }
        _playerError.value = null
        when (player.playbackState) {
            Player.STATE_ENDED -> {
                player.seekTo(0L)
                player.playWhenReady = true
                player.prepare()
                player.play()
            }
            Player.STATE_IDLE -> {
                player.playWhenReady = true
                player.prepare()
                player.play()
            }
            else -> {
                player.playWhenReady = true
                player.play()
            }
        }
    }

    fun setSpeed(speed: Float) { player.playbackParameters = PlaybackParameters(speed) }
    fun seekTo(ms: Long) = player.seekTo(ms)
    fun pause() = player.pause()
}
