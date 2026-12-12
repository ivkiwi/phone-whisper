package com.kafkasl.phonewhisper

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import androidx.lifecycle.MutableLiveData
import java.io.IOException
import java.util.UUID
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.runBlocking

/** Explicitly enabled from settings. Only the HTTP listener needs to survive switching apps. */
class RecordingService : Service() {
    private val requests = SupervisorJob()
    private lateinit var server: RecordingServer

    override fun onBind(intent: Intent?) = null

    override fun onCreate() {
        super.onCreate()
        val title = getString(R.string.recording_api)
        val channel = "recording_api"
        getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(channel, title, NotificationManager.IMPORTANCE_LOW)
        )
        val settings = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        startForeground(1, Notification.Builder(this, channel)
            .setSmallIcon(R.drawable.ic_mic)
            .setContentTitle(title)
            .setContentText(getString(R.string.recording_api_on))
            .setContentIntent(settings)
            .setOngoing(true)
            .build())

        server = RecordingServer(PORT, token(this), cacheDir) { file ->
            runBlocking(requests) { DictationEngine.transcribeRecording(applicationContext, Uri.fromFile(file)) }
        }
        try {
            server.start(30_000)
            running.value = true
        } catch (_: IOException) {
            Toast.makeText(this, R.string.recording_api_failed, Toast.LENGTH_LONG).show()
            stopSelf()
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int) = START_NOT_STICKY

    override fun onDestroy() {
        running.value = false
        requests.cancel()
        server.stop()
        super.onDestroy()
    }

    companion object {
        const val PORT = 18761
        val running = MutableLiveData(false)

        fun token(context: Context): String {
            val prefs = context.getSharedPreferences("phonewhisper", MODE_PRIVATE)
            return prefs.getString("recording_token", null) ?: UUID.randomUUID().toString().also {
                prefs.edit().putString("recording_token", it).apply()
            }
        }
    }
}
