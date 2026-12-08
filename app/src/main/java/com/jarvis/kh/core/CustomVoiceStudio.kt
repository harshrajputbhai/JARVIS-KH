package com.jarvis.kh.core

import android.content.Context
import android.media.MediaPlayer
import android.media.MediaRecorder
import android.os.Build
import android.os.Environment
import java.io.File

class CustomVoiceStudio(private val context: Context) {
    val voicesDir = File(Environment.getExternalStorageDirectory(), "JARVIS_KH/voices")
    private var recorder: MediaRecorder? = null
    private var player: MediaPlayer? = null

    init { try { voicesDir.mkdirs() } catch (_: Exception) {} }

    fun startRecordingClip(clipName: String): String = try {
        voicesDir.mkdirs()
        val safe = clipName.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "jarvis_voice_${System.currentTimeMillis()}" }
        val out = File(voicesDir, "$safe.m4a")
        recorder = (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) MediaRecorder(context) else @Suppress("DEPRECATION") MediaRecorder()).apply {
            setAudioSource(MediaRecorder.AudioSource.MIC)
            setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
            setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
            setAudioSamplingRate(44100)
            setAudioEncodingBitRate(128000)
            setOutputFile(out.absolutePath)
            prepare(); start()
        }
        "Recording started: ${out.name}"
    } catch (e: Exception) { "Record error: ${e.message}" }

    fun stopRecordingClip(): String = try {
        recorder?.stop(); recorder?.release(); recorder = null
        "Voice clip saved in /sdcard/JARVIS_KH/voices/, Sir!"
    } catch (e: Exception) { recorder = null; "Stop error: ${e.message}" }

    fun playClip(file: File) {
        try {
            player?.release()
            player = MediaPlayer().apply { setDataSource(file.absolutePath); prepare(); start() }
        } catch (_: Exception) {}
    }
}
