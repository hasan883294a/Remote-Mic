package com.remotemic.record

import android.content.Context
import android.media.MediaRecorder
import java.io.File

class Recorder(private val context: Context) {
    private var recorder: MediaRecorder? = null
    var outputFile: File? = null
        private set
    var isRecording = false
        private set

    fun start(): File? {
        if (isRecording) return outputFile
        val dir = context.getExternalFilesDir(null) ?: context.filesDir
        val file = File(dir, "recording_${System.currentTimeMillis()}.m4a")
        outputFile = file
        val r = MediaRecorder()
        r.setAudioSource(MediaRecorder.AudioSource.MIC)
        r.setOutputFormat(MediaRecorder.OutputFormat.MPEG_4)
        r.setAudioEncoder(MediaRecorder.AudioEncoder.AAC)
        r.setAudioSamplingRate(44100)
        r.setAudioEncodingBitRate(128000)
        r.setOutputFile(file.absolutePath)
        r.prepare()
        r.start()
        recorder = r
        isRecording = true
        return file
    }

    fun stop() {
        try { recorder?.stop() } catch (_: Exception) {}
        recorder?.release()
        recorder = null
        isRecording = false
    }
}