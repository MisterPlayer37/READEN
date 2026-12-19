package com.readen.reader.ui

import android.media.MediaPlayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.io.File

class AudioPlayerController {
    private var player: MediaPlayer? = null
    var playingSrc by mutableStateOf<String?>(null)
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
                }
            }
            prepare()
            start()
        }
        player = mp
        playingSrc = src
    }

    fun stop() {
        player?.run {
            runCatching { if (isPlaying) stop() }
            release()
        }
        player = null
        playingSrc = null
    }
}
