package com.remotemic.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.remotemic.R
import com.remotemic.audio.AudioEngine
import com.remotemic.stream.StreamServer

class MicForegroundService : Service() {
    lateinit var audioEngine: AudioEngine
        private set
    lateinit var streamServer: StreamServer
        private set
    var isRunning = false
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        audioEngine = AudioEngine(this)
        streamServer = StreamServer(8080)
        streamServer.engine = audioEngine
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val action = intent?.action
        when (action) {
            ACTION_START -> startCapture()
            ACTION_STOP -> stopCapture()
        }
        return START_STICKY
    }

    private fun startCapture() {
        if (isRunning) return
        startForeground(NOTIF_ID, buildNotification("LIVE"))
        try { streamServer.start() } catch (_: Exception) {}
        audioEngine.start()
        isRunning = true
    }

    private fun stopCapture() {
        if (!isRunning) return
        audioEngine.stop()
        try { streamServer.stop() } catch (_: Exception) {}
        isRunning = false
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        instance = null
        if (isRunning) {
            audioEngine.stop()
            try { streamServer.stop() } catch (_: Exception) {}
        }
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val ch = NotificationChannel(CHANNEL_ID, "Remote Mic", NotificationManager.IMPORTANCE_LOW)
            (getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification =
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle("Remote Mic")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setOngoing(true)
            .build()

    companion object {
        var instance: MicForegroundService? = null
            private set
        const val CHANNEL_ID = "remotemic"
        const val NOTIF_ID = 1
        const val ACTION_START = "com.remotemic.START"
        const val ACTION_STOP = "com.remotemic.STOP"

        fun start(context: Context) {
            val i = Intent(context, MicForegroundService::class.java).apply { action = ACTION_START }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) context.startForegroundService(i) else context.startService(i)
        }
        fun stop(context: Context) {
            val i = Intent(context, MicForegroundService::class.java).apply { action = ACTION_STOP }
            context.startService(i)
        }
    }
}