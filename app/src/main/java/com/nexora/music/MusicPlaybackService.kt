package com.nexora.music

import android.media.audiofx.Equalizer
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

object AudioEqualizer {
    private var equalizer: Equalizer? = null
    private var selectedPreset: String = "Ровный"

    @Synchronized
    fun attach(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        runCatching {
            equalizer?.release()
            equalizer = Equalizer(0, audioSessionId).apply { enabled = true }
            applyPreset(selectedPreset)
        }
    }

    @Synchronized
    fun applyPreset(preset: String): Boolean {
        selectedPreset = preset
        val effect = equalizer ?: return false
        return runCatching {
            val patterns = when (preset) {
                "Бас" -> listOf(700, 500, 250, 0, -100)
                "Поп" -> listOf(-100, 250, 450, 200, -100)
                "Рок" -> listOf(450, 200, -150, 300, 550)
                "Классика" -> listOf(250, 100, -100, 150, 300)
                else -> listOf(0, 0, 0, 0, 0)
            }
            val range = effect.bandLevelRange
            val bandCount = effect.numberOfBands.toInt()
            for (index in 0 until bandCount) {
                val patternIndex = if (bandCount <= 1) 0 else
                    (index.toFloat() / (bandCount - 1) * (patterns.size - 1)).toInt()
                val level = patterns[patternIndex].coerceIn(range[0].toInt(), range[1].toInt())
                effect.setBandLevel(index.toShort(), level.toShort())
            }
            effect.enabled = true
        }.isSuccess
    }

    @Synchronized
    fun release() {
        runCatching { equalizer?.release() }
        equalizer = null
    }
}

class MusicPlaybackService : MediaSessionService() {
    private var mediaSession: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val player = ExoPlayer.Builder(this)
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(C.USAGE_MEDIA)
                    .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
                    .build(),
                true
            )
            .setHandleAudioBecomingNoisy(true)
            .build()
        player.addListener(object : Player.Listener {
            override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
                AudioEqualizer.attach(player.audioSessionId)
            }

            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                AudioEqualizer.attach(audioSessionId)
            }
        })
        mediaSession = MediaSession.Builder(this, player).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onDestroy() {
        AudioEqualizer.release()
        mediaSession?.run {
            player.release()
            release()
        }
        mediaSession = null
        super.onDestroy()
    }
}
