package com.example.audio

import android.media.AudioAttributes
import android.media.MediaPlayer
import com.example.data.RadioStation
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

enum class PlaybackStatus {
    IDLE,
    BUFFERING,
    PLAYING,
    SIGNAL_LOST,
}

data class RadioPlayerState(
    val station: RadioStation? = null,
    val status: PlaybackStatus = PlaybackStatus.IDLE,
    val isMuted: Boolean = false,
    val volume: Float = 0.85f,
    val errorMessage: String? = null,
)

class RadioAudioPlayer {
    private var mediaPlayer: MediaPlayer? = null

    private val _state = MutableStateFlow(RadioPlayerState())
    val state: StateFlow<RadioPlayerState> = _state.asStateFlow()

    fun play(station: RadioStation) {
        releaseInternal()
        _state.update {
            it.copy(
                station = station,
                status = PlaybackStatus.BUFFERING,
                errorMessage = null,
            )
        }
        try {
            val mp = MediaPlayer().apply {
                setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                setDataSource(station.streamUrl)
                setOnPreparedListener { prepared ->
                    if (mediaPlayer === prepared) {
                        val current = _state.value
                        val v = if (current.isMuted) 0f else current.volume
                        prepared.setVolume(v, v)
                        prepared.start()
                        _state.update { it.copy(status = PlaybackStatus.PLAYING, errorMessage = null) }
                    }
                }
                setOnErrorListener { failed, what, extra ->
                    if (mediaPlayer === failed) {
                        _state.update {
                            it.copy(
                                status = PlaybackStatus.SIGNAL_LOST,
                                errorMessage = "Signal Lost ($what/$extra) — stream may be unavailable on this network.",
                            )
                        }
                        releaseInternal()
                    }
                    true
                }
                setOnCompletionListener { completed ->
                    if (mediaPlayer === completed) {
                        _state.update {
                            it.copy(
                                status = PlaybackStatus.SIGNAL_LOST,
                                errorMessage = "Stream ended — tap Retry to reconnect.",
                            )
                        }
                    }
                }
            }
            mediaPlayer = mp
            mp.prepareAsync()
        } catch (e: Exception) {
            releaseInternal()
            _state.update {
                it.copy(
                    status = PlaybackStatus.SIGNAL_LOST,
                    errorMessage = "Signal Lost — ${e.localizedMessage ?: "unable to connect"}",
                )
            }
        }
    }

    fun togglePlayPause() {
        val current = _state.value
        val mp = mediaPlayer
        when {
            (current.status == PlaybackStatus.PLAYING || current.status == PlaybackStatus.BUFFERING) && mp != null -> {
                releaseInternal()
                _state.update { it.copy(status = PlaybackStatus.IDLE, errorMessage = null) }
            }
            current.station != null -> play(current.station)
        }
    }

    fun stop() {
        releaseInternal()
        _state.update { it.copy(status = PlaybackStatus.IDLE, errorMessage = null) }
    }

    fun toggleMute() {
        val nextMuted = !_state.value.isMuted
        _state.update { it.copy(isMuted = nextMuted) }
        val vol = if (nextMuted) 0f else _state.value.volume
        try {
            mediaPlayer?.setVolume(vol, vol)
        } catch (_: IllegalStateException) {
        }
    }

    fun setVolume(volume: Float) {
        val clamped = volume.coerceIn(0f, 1f)
        _state.update { it.copy(volume = clamped, isMuted = clamped == 0f) }
        try {
            mediaPlayer?.setVolume(clamped, clamped)
        } catch (_: IllegalStateException) {
        }
    }

    fun release() {
        releaseInternal()
        _state.value = RadioPlayerState()
    }

    private fun releaseInternal() {
        val mp = mediaPlayer
        mediaPlayer = null
        if (mp != null) {
            try {
                mp.setOnPreparedListener(null)
                mp.setOnErrorListener(null)
                mp.setOnCompletionListener(null)
                mp.reset()
                mp.release()
            } catch (_: Exception) {
            }
        }
    }
}
