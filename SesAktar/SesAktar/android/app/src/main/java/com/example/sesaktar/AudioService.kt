package com.example.sesaktar

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.os.Build
import android.os.IBinder
import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

class AudioService : Service() {
    companion object {
        @Volatile var active = false
        const val PORT = 5005
    }

    @Volatile private var server: ServerSocket? = null
    @Volatile private var client: Socket? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == "STOP") { shutdown(); stopSelf(); return START_NOT_STICKY }
        if (active) return START_NOT_STICKY
        goForeground()
        active = true
        Thread { serve() }.start()
        return START_NOT_STICKY
    }

    private fun goForeground() {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel("ses", "Ses Aktar", NotificationManager.IMPORTANCE_LOW))
        val n = Notification.Builder(this, "ses")
            .setContentTitle("Ses Aktar çalışıyor")
            .setSmallIcon(android.R.drawable.ic_media_play)
            .build()
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK)
        else startForeground(1, n)
    }

    private fun serve() {
        try {
            val ss = ServerSocket().apply { reuseAddress = true; bind(InetSocketAddress(PORT)) }
            server = ss
            while (active) {
                val s = try { ss.accept() } catch (e: Exception) { break }
                client = s
                try { play(s) } catch (e: Exception) { }
                try { s.close() } catch (e: Exception) { }
            }
        } catch (e: Exception) { }
        active = false
    }

    private fun play(s: Socket) {
        val inp = DataInputStream(s.getInputStream())
        val rate = inp.readInt()
        val ch = inp.readInt()
        val mask = if (ch == 1) AudioFormat.CHANNEL_OUT_MONO else AudioFormat.CHANNEL_OUT_STEREO
        val min = AudioTrack.getMinBufferSize(rate, mask, AudioFormat.ENCODING_PCM_16BIT)
        val track = AudioTrack.Builder()
            .setAudioAttributes(AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_MEDIA)
                .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC).build())
            .setAudioFormat(AudioFormat.Builder()
                .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                .setSampleRate(rate).setChannelMask(mask).build())
            .setBufferSizeInBytes(min * 2)
            .setPerformanceMode(AudioTrack.PERFORMANCE_MODE_LOW_LATENCY)
            .build()
        track.play()
        val buf = ByteArray(4096)
        try {
            while (active) {
                val n = inp.read(buf)
                if (n < 0) break
                track.write(buf, 0, n)
            }
        } finally {
            try { track.stop() } catch (e: Exception) { }
            track.release()
        }
    }

    private fun shutdown() {
        active = false
        try { client?.close() } catch (e: Exception) { }
        try { server?.close() } catch (e: Exception) { }
    }

    override fun onDestroy() { shutdown(); super.onDestroy() }
}
