package LasTrack.duxtami.app.ui.maps

import LasTrack.duxtami.app.MainActivity
import LasTrack.duxtami.app.R
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Bundle
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import android.Manifest
import android.content.pm.PackageManager
import java.util.Locale
import javax.inject.Inject
import kotlin.math.roundToInt

/**
 * Rich Foreground Service delivering modern Android Live Updates / Promoted Ongoing Notifications.
 * Displays live distance, duration (chronometer), speed, elevation, GPS accuracy, and working
 * Pause / Resume / Open controls directly in the status bar, notification shade, and lock screen.
 */
@AndroidEntryPoint
class TrackerService : Service() {

    @Inject
    lateinit var recordingManager: TrackRecordingManager

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var updateJob: Job? = null
    private var foregroundStarted = false

    companion object {
        const val CHANNEL_ID = "lastrack_live_tracking_v2"
        const val NOTIFICATION_ID = 2001

        const val ACTION_START = "LasTrack.action.START_TRACKING"
        const val ACTION_PAUSE = "LasTrack.action.PAUSE_TRACKING"
        const val ACTION_RESUME = "LasTrack.action.RESUME_TRACKING"
        const val ACTION_STOP = "LasTrack.action.STOP_TRACKING"

        // Android 16 (API 36) Live Updates / Promoted Ongoing notification extra key
        private const val EXTRA_REQUEST_PROMOTED_ONGOING = "android.requestPromotedOngoing"

        fun start(context: Context) {
            val intent = Intent(context, TrackerService::class.java).apply { action = ACTION_START }
            ContextCompat.startForegroundService(context, intent)
        }

        fun stop(context: Context) {
            runCatching { context.stopService(Intent(context, TrackerService::class.java)) }
        }
    }

    override fun onCreate() {
        super.onCreate()
        createNotificationChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val status = recordingManager.status.value
        when (intent?.action) {
            ACTION_STOP -> {
                stopTrackingForeground()
                return START_NOT_STICKY
            }
            ACTION_PAUSE -> {
                if (status == RecordingStatus.IDLE) {
                    stopTrackingForeground()
                    return START_NOT_STICKY
                }
                recordingManager.pauseRecording()
                if (!foregroundStarted && !ensureForeground(isRecording = false)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                pushCurrentNotification()
                return START_NOT_STICKY
            }
            ACTION_RESUME -> {
                if (status == RecordingStatus.IDLE) {
                    stopTrackingForeground()
                    return START_NOT_STICKY
                }
                recordingManager.resumeRecording()
                if (!foregroundStarted && !ensureForeground(isRecording = true)) {
                    stopSelf()
                    return START_NOT_STICKY
                }
                pushCurrentNotification()
                startNotificationUpdates()
                return START_NOT_STICKY
            }
            null -> {
                // Process was killed and restarted by the OS; never launch a bogus location FGS when IDLE.
                if (status == RecordingStatus.IDLE) {
                    stopSelf()
                    return START_NOT_STICKY
                }
            }
        }

        val isRecording = recordingManager.status.value != RecordingStatus.PAUSED
        if (!ensureForeground(isRecording = isRecording)) {
            stopSelf()
            return START_NOT_STICKY
        }

        startNotificationUpdates()
        return START_NOT_STICKY
    }

    private fun ensureForeground(isRecording: Boolean): Boolean {
        val notification = buildLiveNotification(
            isRecording = isRecording,
            stats = recordingManager.stats.value,
        )
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                startForeground(
                    NOTIFICATION_ID,
                    notification,
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION,
                )
            } else {
                startForeground(NOTIFICATION_ID, notification)
            }
            foregroundStarted = true
            true
        } catch (_: RuntimeException) {
            // Handles ForegroundServiceStartNotAllowedException / SecurityException on API 31–35
            false
        }
    }

    private fun stopTrackingForeground() {
        updateJob?.cancel()
        foregroundStarted = false
        runCatching { stopForeground(STOP_FOREGROUND_REMOVE) }
        stopSelf()
    }

    private fun startNotificationUpdates() {
        updateJob?.cancel()
        updateJob = serviceScope.launch {
            while (isActive) {
                delay(1000L)
                val status = recordingManager.status.value
                if (status == RecordingStatus.IDLE) {
                    stopTrackingForeground()
                    break
                }
                pushCurrentNotification()
            }
        }
    }

    private fun pushCurrentNotification() {
        val status = recordingManager.status.value
        if (status == RecordingStatus.IDLE) return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notification = buildLiveNotification(
            isRecording = status == RecordingStatus.RECORDING,
            stats = recordingManager.stats.value,
        )
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun buildLiveNotification(isRecording: Boolean, stats: RecordingStats): Notification {
        val tapIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val toggleActionIntent = PendingIntent.getService(
            this,
            if (isRecording) 1 else 2,
            Intent(this, TrackerService::class.java).apply {
                action = if (isRecording) ACTION_PAUSE else ACTION_RESUME
            },
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )

        val distStr = if (stats.distanceMeters < 1000.0) {
            String.format(Locale.US, "%.0f m", stats.distanceMeters)
        } else {
            String.format(Locale.US, "%.2f km", stats.distanceMeters / 1000.0)
        }
        val durSec = stats.durationMillis / 1000L
        val h = durSec / 3600L
        val m = (durSec % 3600L) / 60L
        val s = durSec % 60L
        val timeStr = if (h > 0) {
            String.format(Locale.US, "%d:%02d:%02d", h, m, s)
        } else {
            String.format(Locale.US, "%02d:%02d", m, s)
        }
        val speedStr = String.format(Locale.US, "%.1f km/h", stats.currentSpeedKmh)
        val avgStr = String.format(Locale.US, "%.1f km/h", stats.avgSpeedKmh)
        val eleStr = stats.currentElevationMeters?.let { "${it.roundToInt()} m" } ?: "—"
        val accStr = stats.accuracyMeters?.let { "±${it.roundToInt()}m" } ?: "GPS"

        val title = if (isRecording) "Live Recording · $distStr" else "Paused · $distStr"
        val summary = "$timeStr · $speedStr · $accStr"
        val expanded = "Distance: $distStr  •  Time: $timeStr\nSpeed: $speedStr (avg $avgStr)\nElevation: $eleStr  •  GPS: $accStr  •  ${stats.pointCount} pts"

        val extras = Bundle().apply {
            putBoolean(EXTRA_REQUEST_PROMOTED_ONGOING, true)
        }

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setContentTitle(title)
            .setContentText(summary)
            .setSubText(if (isRecording) "Live Location" else "Paused")
            .setStyle(NotificationCompat.BigTextStyle().bigText(expanded).setSummaryText("LastTrack GPS"))
            .setSmallIcon(R.drawable.ic_launcher_monochrome)
            .setColor(0xFF006B58.toInt())
            .setContentIntent(tapIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setSilent(true)
            .setShowWhen(true)
            .setWhen(System.currentTimeMillis() - stats.durationMillis)
            .setUsesChronometer(isRecording)
            .setChronometerCountDown(false)
            .setCategory(NotificationCompat.CATEGORY_NAVIGATION)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setForegroundServiceBehavior(NotificationCompat.FOREGROUND_SERVICE_IMMEDIATE)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .addExtras(extras)
            .addAction(
                if (isRecording) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play,
                if (isRecording) "Pause" else "Resume",
                toggleActionIntent,
            )
            .addAction(
                android.R.drawable.ic_menu_mylocation,
                "Open Map",
                tapIntent,
            )

        // Reflectively invoke Android 16 (API 36) setShortCriticalText for live status bar pill chip when available
        runCatching {
            val method = NotificationCompat.Builder::class.java.getMethod("setShortCriticalText", String::class.java)
            method.invoke(builder, if (isRecording) distStr else "Paused")
        }

        return builder.build()
    }

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                "Live Track Recording",
                NotificationManager.IMPORTANCE_DEFAULT,
            ).apply {
                description = "Shows real-time live GPS distance, speed, duration and controls while recording"
                setSound(null, null)
                enableVibration(false)
                setShowBadge(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            }
            val manager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            manager.createNotificationChannel(channel)
        }
    }

    override fun onDestroy() {
        updateJob?.cancel()
        serviceScope.cancel()
        foregroundStarted = false
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null
}
