package com.vishwa.neverup

import android.Manifest
import android.app.Activity
import android.app.AlarmManager
import android.app.AlertDialog
import android.app.PendingIntent
import android.app.TimePickerDialog
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.graphics.Typeface
import android.graphics.drawable.GradientDrawable
import android.location.LocationManager
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import android.widget.Toast
import java.util.Calendar

class MainActivity : Activity() {

    private val bg = Color.parseColor("#000000")
    private val red = Color.parseColor("#E50914")
    private val card = Color.parseColor("#14181D")
    private val line = Color.parseColor("#333A42")

    private lateinit var info: TextView
    private lateinit var sub: TextView

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(bg)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(40, 90, 40, 60)
        scroll.addView(root)

        val title = TextView(this)
        title.text = "Never Ever Give Up Alarm"
        title.textSize = 26f
        title.setTextColor(Color.WHITE)
        title.typeface = Typeface.DEFAULT_BOLD
        title.gravity = Gravity.CENTER
        root.addView(title)

        sub = TextView(this)
        sub.textSize = 15f
        sub.setTextColor(Color.parseColor("#B0B7BF"))
        sub.gravity = Gravity.CENTER
        sub.setPadding(0, 10, 0, 40)
        root.addView(sub)

        info = TextView(this)
        info.textSize = 18f
        info.setTextColor(Color.WHITE)
        info.gravity = Gravity.CENTER
        info.setPadding(24, 40, 24, 40)
        info.background = rounded(card, red)
        root.addView(info)

        root.addView(makeButton("Set alarm time", red, red) { pickTime() }, params(40))
        root.addView(makeButton("Choose distance (1 to 10 km)", card, line) { chooseDistance() }, params(20))
        root.addView(makeButton("Walk or run", card, line) { choosePace() }, params(20))
        root.addView(makeButton("Stop mode: distance or place", card, line) { chooseMode() }, params(20))
        root.addView(makeButton("Save this place", card, line) { savePlace() }, params(20))
        root.addView(makeButton("Clear saved places", card, line) { clearPlaces() }, params(20))
        root.addView(makeButton("Cancel alarm", card, line) { cancelAlarm() }, params(20))
        root.addView(makeButton("Allow permissions", card, line) { askPermissions() }, params(20))

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        refresh()
    }

    private fun makeButton(text: String, fill: Int, stroke: Int, onClick: () -> Unit): Button {
        val b = Button(this)
        b.text = text
        b.setTextColor(Color.WHITE)
        b.background = rounded(fill, stroke)
        b.setOnClickListener { onClick() }
        return b
    }

    private fun params(top: Int): LinearLayout.LayoutParams {
        val p = LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,
            LinearLayout.LayoutParams.WRAP_CONTENT
        )
        p.topMargin = top
        return p
    }

    private fun rounded(fill: Int, stroke: Int): GradientDrawable {
        val g = GradientDrawable()
        g.setColor(fill)
        g.cornerRadius = 28f
        g.setStroke(3, stroke)
        return g
    }

    private fun prefs() = getSharedPreferences("alarm", Context.MODE_PRIVATE)

    private fun placeCount(): Int {
        val raw = prefs().getString("places", "") ?: ""
        return raw.split("\n").count { it.isNotBlank() }
    }

    private fun refresh() {
        val h = prefs().getInt("hour", -1)
        val m = prefs().getInt("minute", 0)
        val km = prefs().getFloat("km", 1f).toInt()
        val pace = prefs().getInt("pace", 12)
        val mode = prefs().getInt("mode", 0)
        val minutes = km * pace
        val how = if (pace == 12) "walk" else "run"

        sub.text = if (mode == 0)
            "To stop: $how $km km in $minutes minutes"
        else
            "To stop: reach one of your saved places"

        val alarmLine = if (h < 0) "No alarm set"
        else "Alarm at " + String.format("%02d:%02d", h, m)
        info.text = alarmLine + "\nDistance: $km km (" + how + ", $minutes min)" +
            "\nSaved places: " + placeCount()
    }

    private fun pickTime() {
        val now = Calendar.getInstance()
        TimePickerDialog(this, { _, h, m ->
            prefs().edit().putInt("hour", h).putInt("minute", m).apply()
            schedule(this, h, m)
            refresh()
        }, now.get(Calendar.HOUR_OF_DAY), now.get(Calendar.MINUTE), true).show()
    }

    private fun chooseDistance() {
        val items = Array(10) { (it + 1).toString() + " km" }
        AlertDialog.Builder(this)
            .setTitle("Distance")
            .setItems(items) { _, which ->
                prefs().edit().putFloat("km", (which + 1).toFloat()).apply()
                refresh()
            }
            .show()
    }

    private fun choosePace() {
        val items = arrayOf("Walk (12 min per km)", "Run (6 min per km)")
        AlertDialog.Builder(this)
            .setTitle("Walk or run")
            .setItems(items) { _, which ->
                prefs().edit().putInt("pace", if (which == 0) 12 else 6).apply()
                refresh()
            }
            .show()
    }

    private fun chooseMode() {
        val items = arrayOf("Walk the distance", "Reach a saved place")
        AlertDialog.Builder(this)
            .setTitle("How to stop the alarm")
            .setItems(items) { _, which ->
                prefs().edit().putInt("mode", which).apply()
                refresh()
            }
            .show()
    }

    private fun savePlace() {
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            Toast.makeText(this, "First tap Allow permissions", Toast.LENGTH_LONG).show()
            return
        }
        if (placeCount() >= 5) {
            Toast.makeText(this, "5 places saved. Clear them first", Toast.LENGTH_LONG).show()
            return
        }
        val lm = getSystemService(Context.LOCATION_SERVICE) as LocationManager
        val loc = lm.getLastKnownLocation(LocationManager.GPS_PROVIDER)
            ?: lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER)
        if (loc == null) {
            Toast.makeText(
                this,
                "No location yet. Open Google Maps, wait for the blue dot, then try again",
                Toast.LENGTH_LONG
            ).show()
            return
        }
        val old = prefs().getString("places", "") ?: ""
        val newLine = "Place " + (placeCount() + 1) + "|" + loc.latitude + "|" + loc.longitude
        val all = if (old.isBlank()) newLine else old + "\n" + newLine
        prefs().edit().putString("places", all).apply()
        Toast.makeText(this, "Place saved", Toast.LENGTH_SHORT).show()
        refresh()
    }

    private fun clearPlaces() {
        prefs().edit().putString("places", "").apply()
        refresh()
    }

    private fun cancelAlarm() {
        prefs().edit().putInt("hour", -1).apply()
        val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
        am.cancel(pending(this))
        refresh()
    }

    private fun askPermissions() {
        if (Build.VERSION.SDK_INT >= 33 &&
            checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            requestPermissions(arrayOf(Manifest.permission.POST_NOTIFICATIONS), 1)
            return
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            requestPermissions(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION), 2)
            return
        }
        if (Build.VERSION.SDK_INT >= 31) {
            val am = getSystemService(Context.ALARM_SERVICE) as AlarmManager
            if (!am.canScheduleExactAlarms()) {
                startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM))
                return
            }
        }
        AlertDialog.Builder(this)
            .setMessage("All permissions are on")
            .setPositiveButton("OK", null)
            .show()
    }

    companion object {
        fun pending(c: Context): PendingIntent {
            val i = Intent(c, AlarmReceiver::class.java)
            return PendingIntent.getBroadcast(
                c, 100, i,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
        }

        fun schedule(c: Context, hour: Int, minute: Int) {
            val cal = Calendar.getInstance()
            cal.set(Calendar.HOUR_OF_DAY, hour)
            cal.set(Calendar.MINUTE, minute)
            cal.set(Calendar.SECOND, 0)
            if (cal.timeInMillis <= System.currentTimeMillis()) {
                cal.add(Calendar.DAY_OF_YEAR, 1)
            }
            val am = c.getSystemService(Context.ALARM_SERVICE) as AlarmManager
            am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, cal.timeInMillis, pending(c))
        }
    }
}
