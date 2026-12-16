package dev.takeoff.service

import android.Manifest
import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import dev.takeoff.MainActivity
import dev.takeoff.TakeoffApplication
import dev.takeoff.a11y.AgentRuntimeRegistry

class TakeoffAgentService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as? TakeoffApplication
        when (intent?.action) {
            ACTION_STOP_ALL -> {
                app?.fastScreenCapturer?.stopProjection()
                app?.agentController?.stopSession(reason = "Stopped from notification")
                stopSelf()
                return START_NOT_STICKY
            }
            ACTION_STOP_VOICE -> {
                val projectionStillActive = app?.fastScreenCapturer?.isReady() == true
                if (!projectionStillActive) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                startForegroundWithTypes(app, wantMic = false, wantProjection = true)
                return START_NOT_STICKY
            }
            ACTION_START_PROJECTION -> {
                val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
                val projData = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA, Intent::class.java)
                } else {
                    @Suppress("DEPRECATION")
                    intent.getParcelableExtra(EXTRA_PROJECTION_DATA)
                }
                val startedForeground = startForegroundWithTypes(
                    app = app,
                    wantMic = AgentRuntimeRegistry.agentActive.value,
                    wantProjection = true,
                )
                if (!startedForeground || resultCode != Activity.RESULT_OK || projData == null) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                val ok = app?.fastScreenCapturer?.startProjection(resultCode, projData) == true
                if (ok) {
                    AgentRuntimeRegistry.appendLog(
                        "Hardware screen capture stream active",
                        "Capture",
                        isLocal = true,
                    )
                } else {
                    AgentRuntimeRegistry.appendLog(
                        "Hardware projection unavailable; using accessibility capture",
                        "Capture",
                        isLocal = true,
                    )
                    if (!AgentRuntimeRegistry.agentActive.value) {
                        stopSelf()
                    }
                }
                return START_NOT_STICKY
            }
            ACTION_STOP_PROJECTION -> {
                app?.fastScreenCapturer?.stopProjection()
                if (!AgentRuntimeRegistry.agentActive.value) {
                    stopSelf()
                } else {
                    startForegroundWithTypes(app, wantMic = true, wantProjection = false)
                }
                return START_NOT_STICKY
            }
            else -> {
                val wantProjection = app?.fastScreenCapturer?.isReady() == true
                val started = startForegroundWithTypes(app, wantMic = true, wantProjection = wantProjection)
                if (!started) {
                    app?.agentController?.stopSession(
                        errorMessage = "Foreground service blocked by system",
                    )
                    stopSelf()
                }
                return START_NOT_STICKY
            }
        }
    }

    private fun startForegroundWithTypes(
        app: TakeoffApplication?,
        wantMic: Boolean,
        wantProjection: Boolean,
    ): Boolean {
        ensureChannel()
        val hasMicPermission = ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.RECORD_AUDIO,
        ) == PackageManager.PERMISSION_GRANTED
        val includeMic = wantMic && hasMicPermission
        val projectionReady = wantProjection || (app?.fastScreenCapturer?.isReady() == true)

        val serviceType = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            var mask = 0
            if (includeMic) {
                mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && projectionReady) {
                mask = mask or ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            }
            mask
        } else {
            0
        }

        val notification = buildNotification(micActive = includeMic, projectionActive = projectionReady)
        return runCatching {
            ServiceCompat.startForeground(this, NOTIFICATION_ID, notification, serviceType)
        }.isSuccess
    }

    private fun ensureChannel() {
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "Takeoff Live Agent",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "Keeps fast screen capture and voice active while Takeoff operates across apps"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    private fun buildNotification(micActive: Boolean, projectionActive: Boolean): Notification {
        val openIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val openPending = PendingIntent.getActivity(
            this,
            0,
            openIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val stopIntent = Intent(this, TakeoffAgentService::class.java).apply {
            action = ACTION_STOP_ALL
        }
        val stopPending = PendingIntent.getService(
            this,
            1,
            stopIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        val subtitle = when {
            micActive && projectionActive -> "Voice and hardware screen capture active"
            projectionActive -> "Fast hardware screen capture ready"
            else -> "Listening for voice commands"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_btn_speak_now)
            .setContentTitle("Takeoff agent active")
            .setContentText(subtitle)
            .setOngoing(true)
            .setContentIntent(openPending)
            .addAction(0, "Stop", stopPending)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "takeoff_agent_channel"
        private const val NOTIFICATION_ID = 1001
        private const val ACTION_STOP_ALL = "dev.takeoff.action.STOP_AGENT"
        private const val ACTION_STOP_VOICE = "dev.takeoff.action.STOP_VOICE"
        private const val ACTION_START_PROJECTION = "dev.takeoff.action.START_PROJECTION"
        private const val ACTION_STOP_PROJECTION = "dev.takeoff.action.STOP_PROJECTION"
        private const val EXTRA_RESULT_CODE = "result_code"
        private const val EXTRA_PROJECTION_DATA = "projection_data"

        fun start(context: Context) {
            val intent = Intent(context, TakeoffAgentService::class.java)
            ContextCompat.startForegroundService(context, intent)
        }

        fun startProjection(context: Context, resultCode: Int, data: Intent) {
            val intent = Intent(context, TakeoffAgentService::class.java).apply {
                action = ACTION_START_PROJECTION
                putExtra(EXTRA_RESULT_CODE, resultCode)
                putExtra(EXTRA_PROJECTION_DATA, data)
            }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stopProjection(context: Context) {
            context.startService(
                Intent(context, TakeoffAgentService::class.java).apply {
                    action = ACTION_STOP_PROJECTION
                },
            )
        }

        fun stopVoiceSession(context: Context) {
            val app = context.applicationContext as? TakeoffApplication
            if (app?.fastScreenCapturer?.isReady() == true) {
                context.startService(
                    Intent(context, TakeoffAgentService::class.java).apply {
                        action = ACTION_STOP_VOICE
                    },
                )
            } else {
                context.stopService(Intent(context, TakeoffAgentService::class.java))
            }
        }

        fun stop(context: Context) {
            context.stopService(Intent(context, TakeoffAgentService::class.java))
        }
    }
}
