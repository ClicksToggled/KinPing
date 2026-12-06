package com.kinping.app

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.media.ToneGenerator
import android.os.Build
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager

/** Plays the alarm sound, vibrates and shows the incoming-call notification. Main thread only. */
object Alarm {
    const val RING_SECONDS = 60

    @Volatile var current: Call? = null
        private set
    private var player: MediaPlayer? = null
    private var tone: ToneGenerator? = null
    private var vibrator: Vibrator? = null
    private var savedVolume = -1
    private var wake: PowerManager.WakeLock? = null
    private var appCtx: Context? = null
    private val autoStop = Runnable { appCtx?.let { stop(it) } }

    private val alarmAttrs: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    fun start(ctx: Context, call: Call) {
        val app = ctx.applicationContext
        appCtx = app
        current = call

        if (wake == null) {
            wake = app.getSystemService(PowerManager::class.java)
                ?.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "kinping:ring")
                ?.apply { acquire((RING_SECONDS + 5) * 1000L) }
        }
        val mode = Store(app).ringMode
        Notifs.showCall(app, call, fullScreen = mode != RingMode.SILENT)
        if (mode == RingMode.LOUD && player == null && tone == null) startSound(app)
        if (mode != RingMode.SILENT) startVibration(app)

        Hub.main.removeCallbacks(autoStop)
        Hub.main.postDelayed(autoStop, RING_SECONDS * 1000L)
        Hub.changed()
    }

    fun stop(ctx: Context) {
        val app = ctx.applicationContext
        Hub.main.removeCallbacks(autoStop)
        try { player?.stop() } catch (_: Exception) { }
        try { player?.release() } catch (_: Exception) { }
        player = null
        try { tone?.stopTone(); tone?.release() } catch (_: Exception) { }
        tone = null
        try { vibrator?.cancel() } catch (_: Exception) { }
        vibrator = null
        if (savedVolume >= 0) {
            try { app.getSystemService(AudioManager::class.java)?.setStreamVolume(AudioManager.STREAM_ALARM, savedVolume, 0) } catch (_: Exception) { }
            savedVolume = -1
        }
        try { wake?.let { if (it.isHeld) it.release() } } catch (_: Exception) { }
        wake = null
        app.getSystemService(NotificationManager::class.java)?.cancel(Notifs.ID_CALL)
        current = null
        Hub.changed()
    }

    private fun startSound(app: Context) {
        // Turn the alarm volume all the way up while ringing; it is put back afterwards.
        val am = app.getSystemService(AudioManager::class.java)
        if (am != null) {
            try {
                savedVolume = am.getStreamVolume(AudioManager.STREAM_ALARM)
                am.setStreamVolume(AudioManager.STREAM_ALARM, am.getStreamMaxVolume(AudioManager.STREAM_ALARM), 0)
            } catch (_: Exception) { savedVolume = -1 }
        }

        val uris = listOf(RingtoneManager.TYPE_ALARM, RingtoneManager.TYPE_RINGTONE, RingtoneManager.TYPE_NOTIFICATION)
            .mapNotNull { RingtoneManager.getDefaultUri(it) }
        for (uri in uris) {
            try {
                player = MediaPlayer().apply {
                    setAudioAttributes(alarmAttrs)
                    setDataSource(app, uri)
                    isLooping = true
                    prepare()
                    start()
                }
                return
            } catch (_: Exception) {
                try { player?.release() } catch (_: Exception) { }
                player = null
            }
        }
        // No sound file on this device: fall back to a generated beeping tone.
        try {
            tone = ToneGenerator(AudioManager.STREAM_ALARM, 100).apply {
                startTone(ToneGenerator.TONE_CDMA_HIGH_PBX_L, RING_SECONDS * 1000)
            }
        } catch (_: Exception) { }
    }

    @Suppress("DEPRECATION")
    private fun startVibration(app: Context) {
        val v = if (Build.VERSION.SDK_INT >= 31) {
            app.getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            app.getSystemService(Vibrator::class.java)
        }
        if (v == null || !v.hasVibrator()) return
        vibrator = v
        try { v.vibrate(VibrationEffect.createWaveform(longArrayOf(0, 800, 600), 0), alarmAttrs) } catch (_: Exception) { }
    }
}

/** Notification channels and notifications. */
object Notifs {
    const val CH_SERVICE = "service"
    const val CH_CALL = "calls"
    const val CH_REPLY = "replies"
    const val ID_SERVICE = 1
    const val ID_CALL = 2
    private const val ID_REPLY_BASE = 1000

    private fun nm(ctx: Context) = ctx.getSystemService(NotificationManager::class.java)

    fun createChannels(ctx: Context) {
        val nm = nm(ctx) ?: return
        nm.createNotificationChannel(NotificationChannel(CH_SERVICE, "Ready to receive calls", NotificationManager.IMPORTANCE_MIN).apply {
            description = "Keeps KinPing listening in the background. You can hide this one."
            setShowBadge(false)
        })
        nm.createNotificationChannel(NotificationChannel(CH_CALL, "Incoming calls", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When someone rings this device"
            setSound(null, null) // the app plays the alarm sound itself
            enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
        })
        nm.createNotificationChannel(NotificationChannel(CH_REPLY, "Replies", NotificationManager.IMPORTANCE_HIGH).apply {
            description = "When someone answers your call"
        })
    }

    private fun openApp(ctx: Context) = PendingIntent.getActivity(
        ctx, 0, Intent(ctx, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
    )

    fun service(ctx: Context, myName: String): Notification =
        Notification.Builder(ctx, CH_SERVICE)
            .setSmallIcon(R.drawable.ic_bell)
            .setContentTitle("KinPing is ready")
            .setContentText("Others can ring \"$myName\"")
            .setContentIntent(openApp(ctx))
            .setOngoing(true)
            .build()

    fun showCall(ctx: Context, call: Call, fullScreen: Boolean) {
        val full = PendingIntent.getActivity(
            ctx, 1,
            Intent(ctx, RingActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )
        val icon = Icon.createWithResource(ctx, R.drawable.ic_bell)
        val n = Notification.Builder(ctx, CH_CALL)
            .setSmallIcon(R.drawable.ic_bell)
            .setColor(0xFF25B2E6.toInt())
            .setContentTitle("${call.fromName} is calling you")
            .setContentText(call.text)
            .setStyle(Notification.BigTextStyle().bigText(call.text))
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .apply { if (fullScreen) setFullScreenIntent(full, true) }
            .setContentIntent(full)
            .setOngoing(true)
            .setDeleteIntent(ActionReceiver.intent(ctx, ActionReceiver.STOP, null, 4))
            .addAction(Notification.Action.Builder(icon, "On my way", ActionReceiver.intent(ctx, ActionReceiver.ACK, call.fromIp, 3)).build())
            .addAction(Notification.Action.Builder(icon, "Stop", ActionReceiver.intent(ctx, ActionReceiver.STOP, null, 4)).build())
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        try { nm(ctx)?.notify(ID_CALL, n) } catch (_: Exception) { }
    }

    fun showReply(ctx: Context, fromName: String, text: String) {
        val n = Notification.Builder(ctx, CH_REPLY)
            .setSmallIcon(R.drawable.ic_bell)
            .setColor(0xFF2B8A3E.toInt())
            .setContentTitle(fromName)
            .setContentText(text)
            .setContentIntent(openApp(ctx))
            .setAutoCancel(true)
            .build()
        try { nm(ctx)?.notify(ID_REPLY_BASE + (fromName.hashCode() and 0xFFFF), n) } catch (_: Exception) { }
    }
}

/** Handles the "On my way!" and "Stop" buttons on the call notification. */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val ACK = "com.kinping.app.ACK"
        const val STOP = "com.kinping.app.STOP"

        fun intent(ctx: Context, action: String, ip: String?, code: Int): PendingIntent = PendingIntent.getBroadcast(
            ctx, code,
            Intent(ctx, ActionReceiver::class.java).setAction(action).putExtra("ip", ip),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        )

        /** Stops ringing and, for "On my way!", tells the caller. */
        fun answer(ctx: Context, ack: Boolean, ip: String?) {
            Alarm.stop(ctx)
            if (ack && !ip.isNullOrEmpty()) Net.send(ip, Net.ackMessage(Store(ctx), "On my way"))
        }
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        answer(ctx, intent.action == ACK, intent.getStringExtra("ip"))
    }
}

/** Starts listening again after the device restarts or the app is updated. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        IntercomService.start(ctx)
    }
}
