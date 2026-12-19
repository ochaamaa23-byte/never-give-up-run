package com.vishwa.neverup

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.content.pm.ServiceInfo
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import android.os.VibrationEffect
import android.os.Vibrator

class RingService : Service(), LocationListener {

    companion object {
        const val ACTION_START = "START"
        const val ACTION_STOP = "STOP"
        const val CHANNEL_ID = "never_up_alarm"
        const val NOTIF_ID = 42
        const val MOVE_START_METERS = 100f
        const val PLACE_RADIUS_METERS = 20f
    }

    private val prefs: SharedPreferences by lazy {
        getSharedPreferences("alarm", Context.MODE_PRIVATE)
    }
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var lm: LocationManager? = null
    private var lastLocation: Location? = null

    private val deadlineCheck = object : Runnable {
        override fun run() {
            val counting = prefs.getBoolean("counting", false)
            val deadline = prefs.getLong("deadline", 0L)
            if (counting && System.currentTimeMillis() > deadline) {
                prefs.edit()
                    .putBoolean("counting", false)
                    .putFloat("walked", 0f)
                    .apply()
                lastLocation = null
                startRinging()
                updateNotification("Time is over. Alarm again. Start moving.")
            }
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            finishAlarm()
            return START_NOT_STICKY
        }
        beginAlarm()
        return START_STICKY
    }

    private fun beginAlarm() {
        createChannel()
        val n = buildNotification("Alarm ringing. Start moving to stop it.")
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIF_ID, n,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_LOCATION or
                    ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
            )
        } else {
            startForeground(NOTIF_ID, n)
        }

        prefs.edit()
            .putBoolean("counting", false)
            .putFloat("walked", 0f)
            .apply()
        lastLocation = null

        // Schedule tomorrow's alarm so it repeats every day.
        val hour = prefs.getInt("hour", -1)
        val minute = prefs.getInt("minute", 0)
        if (hour >= 0) {
            MainActivity.schedule(this, hour, minute)
        }

        startRinging()
        startTracking()
        handler.removeCallbacks(deadlineCheck)
        handler.post(deadlineCheck)

        val ring = Intent(this, RingActivity::class.java)
        ring.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        try {
            startActivity(ring)
        } catch (e: Exception) {
        }
    }

    private fun startRinging() {
        if (player != null) return
        val uri = RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
        val mp = MediaPlayer()
        mp.setAudioAttributes(
            AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
        )
        mp.setDataSource(this, uri)
        mp.isLooping = true
        mp.prepare()
        mp.start()
        player = mp

        vibrator = getSystemService(Context.VIBRATOR_SERVICE) as Vibrator
        val pattern = longArrayOf(0, 800, 600)
        if (Build.VERSION.SDK_INT >= 26) {
            vibrator?.vibrate(VibrationEffect.createWaveform(pattern, 0))
        } else {
            @Suppress("DEPRECATION")
            vibrator?.vibrate(pattern, 0)
        }
    }

    private fun stopRinging() {
        try {
            player?.stop()
        } catch (e: Exception) {
        }
        player?.release()
        player = null
        vibrator?.cancel()
    }

    private fun startTracking() {
        try {
            val manager = getSystemService(Context.LOCATION_SERVICE) as LocationManager
            lm = manager
            manager.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, 2000L, 3f, this
            )
        } catch (e: SecurityException) {
        }
    }

    override fun onLocationChanged(loc: Location) {
        if (loc.hasAccuracy() && loc.accuracy > 40f) return

        // Way 2: reach a saved place (within 20 metres).
        if (prefs.getInt("mode", 0) == 1) {
            checkPlaces(loc)
            return
        }

        // Way 1: walk the chosen distance.
        val last = lastLocation
        lastLocation = loc
        if (last == null) return
        val step = last.distanceTo(loc)
        if (step < 2f) return

        val walked = prefs.getFloat("walked", 0f) + step
        prefs.edit().putFloat("walked", walked).apply()

        val km = prefs.getFloat("km", 1f)
        if (walked >= km * 1000f) {
            finishAlarm()
            return
        }

        // After 100 metres of movement: sound stops, the time limit starts.
        if (player != null && walked >= MOVE_START_METERS) {
            stopRinging()
            val pace = prefs.getInt("pace", 12)
            val minutes = km * pace
            val deadline = System.currentTimeMillis() + (minutes * 60000f).toLong()
            prefs.edit()
                .putBoolean("counting", true)
                .putLong("deadline", deadline)
                .apply()
            updateNotification("Good. Keep going. Finish the distance before time ends.")
        }
    }

    private fun checkPlaces(loc: Location) {
        val raw = prefs.getString("places", "") ?: ""
        for (line in raw.split("\n")) {
            val p = line.split("|")
            if (p.size < 3) continue
            val lat = p[1].toDoubleOrNull() ?: continue
            val lng = p[2].toDoubleOrNull() ?: continue
            val place = Location("saved")
            place.latitude = lat
            place.longitude = lng
            if (loc.distanceTo(place) <= PLACE_RADIUS_METERS) {
                finishAlarm()
                return
            }
        }
    }

    private fun finishAlarm() {
        handler.removeCallbacks(deadlineCheck)
        stopRinging()
        lm?.removeUpdates(this)
        prefs.edit()
            .putBoolean("counting", false)
            .putFloat("walked", 0f)
            .apply()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val ch = NotificationChannel(
                CHANNEL_ID, "Never Ever Give Up Alarm",
                NotificationManager.IMPORTANCE_HIGH
            )
            ch.setSound(null, null)
            getSystemService(NotificationManager::class.java).createNotificationChannel(ch)
        }
    }

    private fun buildNotification(text: String): Notification {
        val open = Intent(this, RingActivity::class.java)
        open.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP)
        val pi = PendingIntent.getActivity(
            this, 200, open,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        return Notification.Builder(this, CHANNEL_ID)
            .setContentTitle("Never Ever Give Up")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
            .setCategory(Notification.CATEGORY_ALARM)
            .setOngoing(true)
            .setFullScreenIntent(pi, true)
            .setContentIntent(pi)
            .build()
    }

    private fun updateNotification(text: String) {
        getSystemService(NotificationManager::class.java)
            .notify(NOTIF_ID, buildNotification(text))
    }

    @Deprecated("Deprecated in Java")
    override fun onStatusChanged(p: String?, s: Int, e: Bundle?) {}
    override fun onProviderEnabled(p: String) {}
    override fun onProviderDisabled(p: String) {}

    override fun onDestroy() {
        handler.removeCallbacks(deadlineCheck)
        lm?.removeUpdates(this)
        stopRinging()
        super.onDestroy()
    }
}
