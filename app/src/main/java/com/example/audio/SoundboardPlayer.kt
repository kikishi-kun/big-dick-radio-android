package com.example.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.MediaPlayer
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

data class SoundboardPlaybackState(
    val kind: SoundboardKind? = null,
    val clipId: String? = null,
) {
    val isPlayingBigDick: Boolean get() = kind == SoundboardKind.BIG_DICK && clipId != null
    val isPlayingImPissed: Boolean get() = kind == SoundboardKind.IM_PISSED && clipId != null
    val isPlayingGoodMorning: Boolean get() = kind == SoundboardKind.GOOD_MORNING && clipId != null
}

/**
 * Plays bundled soundboard MP3s from `assets/sounds/` using MediaPlayer.
 * Only one soundboard clip plays at a time; triggering a new one stops the previous clip.
 */
class SoundboardPlayer(private val appContext: Context) {
    private var mediaPlayer: MediaPlayer? = null

    private val _state = MutableStateFlow(SoundboardPlaybackState())
    val state: StateFlow<SoundboardPlaybackState> = _state.asStateFlow()

    fun play(clip: SoundboardClip) {
        stopInternal()
        val volume = when (clip.kind) {
            SoundboardKind.BIG_DICK -> SoundboardCatalog.BIG_DICK_VOLUME
            SoundboardKind.IM_PISSED -> SoundboardCatalog.IM_PISSED_VOLUME
            SoundboardKind.GOOD_MORNING -> SoundboardCatalog.GOOD_MORNING_VOLUME
        }
        try {
            val afd = appContext.assets.openFd(clip.assetPath)
            val mp = MediaPlayer()
            mp.setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_MEDIA)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            afd.use {
                mp.setDataSource(it.fileDescriptor, it.startOffset, it.length)
            }
            mp.setVolume(volume, volume)
            mp.setOnCompletionListener { completed ->
                if (mediaPlayer === completed) {
                    stopInternal()
                }
            }
            mp.setOnErrorListener { failed, _, _ ->
                if (mediaPlayer === failed) {
                    stopInternal()
                }
                true
            }
            mp.prepare()
            mediaPlayer = mp
            _state.value = SoundboardPlaybackState(kind = clip.kind, clipId = clip.id)
            mp.start()
        } catch (_: Exception) {
            stopInternal()
        }
    }

    fun stop() {
        stopInternal()
    }

    fun release() {
        stopInternal()
    }

    private fun stopInternal() {
        val mp = mediaPlayer
        mediaPlayer = null
        _state.value = SoundboardPlaybackState()
        if (mp != null) {
            runCatching { mp.stop() }
            runCatching { mp.reset() }
            runCatching { mp.release() }
        }
    }
}
