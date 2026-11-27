package com.figurinhas.studio.media

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import java.io.File

class AudioRecorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    var output: File? = null
        private set

    fun start() {
        val file = File(context.cacheDir, "rec_${System.currentTimeMillis()}.m4a")
        val r = if (Build.VERSION.SDK_INT >= 31) MediaRecorder(context)
        else @Suppress("DEPRECATION") MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioEncodingBitRate(96_000)
        r.setAudioSamplingRate(44_100)
        r.setMaxDuration(30_000)
        r.setOutputFile(file.path)
        r.prepare()
        r.start()
        recorder = r
        output = file
    }

    /** Para a gravação e devolve o arquivo (ou null se falhou). */
    fun stop(): File? {
        val r = recorder ?: return null
        recorder = null
        return try {
            r.stop()
            output
        } catch (_: RuntimeException) {
            output?.delete()
            null
        } finally {
            r.release()
        }
    }
}

object AudioPlayer {
    private var player: MediaPlayer? = null

    fun play(file: File, onDone: () -> Unit = {}) {
        stop()
        player = MediaPlayer().apply {
            setDataSource(file.path)
            setOnCompletionListener { stop(); onDone() }
            prepare()
            start()
        }
    }

    fun stop() {
        player?.release()
        player = null
    }
}
