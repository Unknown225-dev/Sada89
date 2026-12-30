package com.example.service

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import com.example.MainActivity
import com.example.R
import com.example.SadaApp
import com.example.data.model.RecordingPhase
import com.example.util.FormatUtils
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

class RecordingService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var observerJob: Job? = null
    private var lastSecondDisplayed: Long = -1L
    private var lastPausedDisplayed: Boolean? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val engine = (application as SadaApp).container.audioEngine
        when (intent?.action) {
            ACTION_START -> {
                val notification = buildNotification(isPaused = false, elapsedMs = 0L)
                val fgsType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
                } else {
                    0
                }
                ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, fgsType)
                observeRecordingState()
            }
            ACTION_PAUSE -> engine.pauseRecording()
            ACTION_RESUME -> engine.resumeRecording()
            ACTION_BOOKMARK -> engine.addBookmark(getString(R.string.record_bookmark))
            ACTION_STOP -> {
                serviceScope.launch {
                    engine.stopAndSave()
                    stopForegroundAndSelf()
                }
            }
            ACTION_DETACH -> stopForegroundAndSelf()
        }
        return START_NOT_STICKY
    }

    private fun observeRecordingState() {
        if (observerJob != null) return
        val engine = (application as SadaApp).container.audioEngine
        observerJob = serviceScope.launch {
            engine.state.collectLatest { state ->
                when (state.phase) {
                    is RecordingPhase.Recording, is RecordingPhase.Paused -> {
                        val isPaused = state.phase is RecordingPhase.Paused
                        val sec = state.elapsedMs / 1000L
                        if (sec != lastSecondDisplayed || isPaused != lastPausedDisplayed) {
                            lastSecondDisplayed = sec
                            lastPausedDisplayed = isPaused
                            val mgr = getSystemService(NotificationManager::class.java)
                            mgr?.notify(
                                NOTIFICATION_ID,
                                buildNotification(isPaused = isPaused, elapsedMs = state.elapsedMs)
                            )
                        }
                    }
                    is RecordingPhase.Idle, is RecordingPhase.Error -> {
                        stopForegroundAndSelf()
                    }
                    is RecordingPhase.Saving -> Unit
                }
            }
        }
    }

    private fun buildNotification(isPaused: Boolean, elapsedMs: Long): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val contentPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val toggleAction = if (isPaused) ACTION_RESUME else ACTION_PAUSE
        val toggleLabel = if (isPaused) {
            getString(R.string.notif_action_resume)
        } else {
            getString(R.string.notif_action_pause)
        }

        val togglePending = PendingIntent.getService(
            this,
            1,
            Intent(this, RecordingService::class.java).setAction(toggleAction),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val bookmarkPending = PendingIntent.getService(
            this,
            2,
            Intent(this, RecordingService::class.java).setAction(ACTION_BOOKMARK),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopPending = PendingIntent.getService(
            this,
            3,
            Intent(this, RecordingService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val title = if (isPaused) {
            getString(R.string.notif_paused_title)
        } else {
            getString(R.string.notif_recording_title)
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_sada_mic)
            .setContentTitle(title)
            .setContentText(FormatUtils.formatDurationShort(elapsedMs))
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(contentPending)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .addAction(0, toggleLabel, togglePending)
            .addAction(0, getString(R.string.notif_action_bookmark), bookmarkPending)
            .addAction(0, getString(R.string.notif_action_stop), stopPending)
            .build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = getString(R.string.notif_channel_desc)
                setShowBadge(false)
            }
            val manager = getSystemService(NotificationManager::class.java)
            manager?.createNotificationChannel(channel)
        }
    }

    private fun stopForegroundAndSelf() {
        observerJob?.cancel()
        observerJob = null
        lastSecondDisplayed = -1L
        lastPausedDisplayed = null
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val CHANNEL_ID = "sada_recording_channel"
        const val NOTIFICATION_ID = 4102

        const val ACTION_START = "com.example.sada.ACTION_START"
        const val ACTION_PAUSE = "com.example.sada.ACTION_PAUSE"
        const val ACTION_RESUME = "com.example.sada.ACTION_RESUME"
        const val ACTION_BOOKMARK = "com.example.sada.ACTION_BOOKMARK"
        const val ACTION_STOP = "com.example.sada.ACTION_STOP"
        const val ACTION_DETACH = "com.example.sada.ACTION_DETACH"

        fun startService(context: Context) {
            val intent = Intent(context, RecordingService::class.java).setAction(ACTION_START)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun detachService(context: Context) {
            val intent = Intent(context, RecordingService::class.java).setAction(ACTION_DETACH)
            context.startService(intent)
        }
    }
}
