package com.readen.reader.ui

import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

class AudioPlayerController {
    private var player: MediaPlayer? = null
    var playingSrc by mutableStateOf<String?>(null)
        private set
    var durationMs by mutableIntStateOf(0)
        private set
    var positionMs by mutableIntStateOf(0)
        private set
    var isMuted by mutableStateOf(false)
        private set

    fun toggle(file: File, src: String, looping: Boolean) {
        if (playingSrc == src) {
            stop()
            return
        }
        stop()
        if (!file.isFile) return

        val mp = MediaPlayer().apply {
            setDataSource(file.absolutePath)
            isLooping = looping
            setOnCompletionListener {
                if (!looping) {
                    playingSrc = null
                    positionMs = 0
                }
            }
            prepare()
            val vol = if (isMuted) 0f else 1f
            setVolume(vol, vol)
            durationMs = duration.coerceAtLeast(0)
            positionMs = 0
            start()
        }
        player = mp
        playingSrc = src
    }

    fun seekTo(fraction: Float) {
        val mp = player ?: return
        if (durationMs <= 0) return
        val target = (fraction.coerceIn(0f, 1f) * durationMs).toInt()
        runCatching {
            mp.seekTo(target)
            positionMs = target
        }
    }

    fun toggleMute() {
        isMuted = !isMuted
        val vol = if (isMuted) 0f else 1f
        player?.run { runCatching { setVolume(vol, vol) } }
    }

    fun refreshProgress() {
        val mp = player ?: return
        runCatching {
            if (mp.isPlaying) {
                positionMs = mp.currentPosition.coerceAtLeast(0)
                durationMs = mp.duration.coerceAtLeast(0)
            }
        }
    }

    fun stop() {
        player?.run {
            runCatching { if (isPlaying) stop() }
            release()
        }
        player = null
        playingSrc = null
        durationMs = 0
        positionMs = 0
    }
}
