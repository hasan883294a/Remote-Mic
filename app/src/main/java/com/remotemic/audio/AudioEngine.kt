package com.remotemic.audio

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioManager
import android.media.AudioRecord
import android.media.AudioTrack
import android.media.MediaRecorder
import android.media.audiofx.AcousticEchoCanceler
import android.media.audiofx.NoiseSuppressor
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.concurrent.CopyOnWriteArrayList

enum class CaptureScenario {
    SPEAKER_NEARBY, CLEAR_SPEECH, DISTANT_VOICE, MUSIC_AMBIENCE, ADVANCED
}

data class AudioConfig(
    val scenario: CaptureScenario = CaptureScenario.SPEAKER_NEARBY,
    val gain: Float = 1.0f,
    val echoCancel: Boolean = true,
    val noiseSuppress: Boolean = true,
    val feedbackSuppress: Boolean = true,
    val sampleRate: Int = 16000,
    val advancedSource: Int = MediaRecorder.AudioSource.MIC
)

class AudioEngine(private val context: Context) {
    private val audioManager = context.getSystemService(Context.AUDIO_SERVICE) as AudioManager
    private var audioRecord: AudioRecord? = null
    private var audioTrack: AudioTrack? = null
    private var aec: AcousticEchoCanceler? = null
    private var ns: NoiseSuppressor? = null
    private var job: Job? = null
    private var config = AudioConfig()

    val clients = CopyOnWriteArrayList<java.util.concurrent.BlockingQueue<ByteArray>>()
    var onLevel: ((Float) -> Unit)? = null
    var isRunning = false
        private set

    fun configure(cfg: AudioConfig) { config = cfg }

    fun start() {
        if (isRunning) return
        val sr = config.sampleRate
        val channelIn = AudioFormat.CHANNEL_IN_MONO
        val channelOut = AudioFormat.CHANNEL_OUT_MONO
        val format = AudioFormat.ENCODING_PCM_16BIT
        val minBuf = AudioRecord.getMinBufferSize(sr, channelIn, format)
        val bufSize = (minBuf * 2).coerceAtLeast(4096)

        val source = when (config.scenario) {
            CaptureScenario.MUSIC_AMBIENCE -> MediaRecorder.AudioSource.UNPROCESSED
            else -> if (config.scenario == CaptureScenario.ADVANCED) config.advancedSource else MediaRecorder.AudioSource.VOICE_COMMUNICATION
        }
        val record = AudioRecord(source, sr, channelIn, format, bufSize)
        audioRecord = record

        // Enable effects if available
        if (config.echoCancel && AcousticEchoCanceler.isAvailable()) {
            aec = AcousticEchoCanceler.create(record.audioSessionId)
            aec?.enabled = true
        }
        if (config.noiseSuppress && NoiseSuppressor.isAvailable()) {
            ns = NoiseSuppressor.create(record.audioSessionId)
            ns?.enabled = true
        }

        val trackBuf = AudioTrack.getMinBufferSize(sr, channelOut, format)
        val track = AudioTrack.Builder()
            .setAudioAttributes(
                AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_VOICE_COMMUNICATION)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH)
                    .build()
            )
            .setAudioFormat(AudioFormat.Builder().setSampleRate(sr).setEncoding(format).setChannelMask(channelOut).build())
            .setBufferSizeInBytes(trackBuf * 2)
            .setTransferMode(AudioTrack.MODE_STREAM)
            .build()
        audioTrack = track

        // Route to Bluetooth SCO if available
        audioManager.mode = AudioManager.MODE_IN_COMMUNICATION
        try { audioManager.startBluetoothSco() } catch (_: Exception) {}
        try { audioManager.isBluetoothScoOn = true } catch (_: Exception) {}

        record.startRecording()
        track.play()
        isRunning = true

        job = CoroutineScope(Dispatchers.IO).launch {
            val buffer = ShortArray(bufSize / 2)
            while (isActive && isRunning) {
                val read = record.read(buffer, 0, buffer.size)
                if (read > 0) {
                    // Apply gain
                    val gain = config.gain
                    for (i in 0 until read) {
                        val v = (buffer[i] * gain).toInt().coerceIn(Short.MIN_VALUE.toInt(), Short.MAX_VALUE.toInt())
                        buffer[i] = v.toShort()
                    }
                    // Feedback suppression: simple notch placeholder (no-op pass-through)
                    // Write to local output
                    track.write(buffer, 0, read)
                    // Level meter
                    var sum = 0f
                    for (i in 0 until read) sum += kotlin.math.abs(buffer[i].toFloat())
                    onLevel?.invoke((sum / read) / Short.MAX_VALUE)

                    // Stream to clients as bytes
                    val bytes = ByteArray(read * 2)
                    var idx = 0
                    for (i in 0 until read) {
                        val s = buffer[i].toInt()
                        bytes[idx++] = (s and 0xFF).toByte()
                        bytes[idx++] = ((s shr 8) and 0xFF).toByte()
                    }
                    clients.forEach { q -> q.offer(bytes.copyOf()) }
                }
            }
        }
    }

    fun stop() {
        isRunning = false
        job?.cancel()
        job = null
        try { audioRecord?.stop() } catch (_: Exception) {}
        audioRecord?.release()
        audioRecord = null
        try { audioTrack?.stop() } catch (_: Exception) {}
        audioTrack?.release()
        audioTrack = null
        aec?.release(); aec = null
        ns?.release(); ns = null
        try { audioManager.stopBluetoothSco() } catch (_: Exception) {}
        audioManager.isBluetoothScoOn = false
        audioManager.mode = AudioManager.MODE_NORMAL
    }

    fun setGain(g: Float) { config = config.copy(gain = g) }

    fun setScenario(s: CaptureScenario) { config = config.copy(scenario = s) }
}