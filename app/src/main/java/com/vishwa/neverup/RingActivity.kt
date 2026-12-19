package com.vishwa.neverup

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.Color
import android.location.Location
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.text.Editable
import android.text.TextWatcher
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.EditText
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

class RingActivity : Activity() {

    // Exactly 50 words.
    private val sample =
        "Every morning is a new chance to stand up and begin again. " +
        "Small steps taken each day build a strong body and a strong mind. " +
        "Never ever give up on yourself, because the work you do today " +
        "shapes the person you will be tomorrow. Get up now and keep going."

    private lateinit var info: TextView
    private lateinit var timeInfo: TextView
    private lateinit var placesInfo: TextView
    private lateinit var tiredButton: Button
    private lateinit var sampleView: TextView
    private lateinit var typeBox: EditText
    private lateinit var wordCount: TextView

    private val handler = Handler(Looper.getMainLooper())
    private val ticker = object : Runnable {
        override fun run() {
            updateStatus()
            handler.postDelayed(this, 1000L)
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or
                WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON
        )

        val scroll = ScrollView(this)
        scroll.setBackgroundColor(Color.BLACK)
        val root = LinearLayout(this)
        root.orientation = LinearLayout.VERTICAL
        root.setPadding(50, 100, 50, 50)
        scroll.addView(root)

        val title = TextView(this)
        title.text = "Never Ever Give Up"
        title.textSize = 26f
        title.setTextColor(Color.WHITE)
        root.addView(title)

        info = TextView(this)
        info.textSize = 18f
        info.setTextColor(Color.parseColor("#E50914"))
        info.setPadding(0, 40, 0, 10)
        root.addView(info)

        timeInfo = TextView(this)
        timeInfo.textSize = 18f
        timeInfo.setTextColor(Color.WHITE)
        timeInfo.setPadding(0, 0, 0, 10)
        root.addView(timeInfo)

        placesInfo = TextView(this)
        placesInfo.textSize = 15f
        placesInfo.setTextColor(Color.parseColor("#B0B7BF"))
        placesInfo.setPadding(0, 0, 0, 40)
        root.addView(placesInfo)

        tiredButton = Button(this)
        tiredButton.text = "Emergency: I cannot get up"
        tiredButton.setOnClickListener {
            sampleView.visibility = View.VISIBLE
            typeBox.visibility = View.VISIBLE
            wordCount.visibility = View.VISIBLE
            tiredButton.visibility = View.GONE
        }
        root.addView(tiredButton)

        sampleView = TextView(this)
        sampleView.text = sample
        sampleView.textSize = 17f
        sampleView.setTextColor(Color.WHITE)
        sampleView.setPadding(0, 30, 0, 30)
        sampleView.visibility = View.GONE
        root.addView(sampleView)

        typeBox = EditText(this)
        typeBox.hint = "Type the text above here"
        typeBox.setTextColor(Color.WHITE)
        typeBox.setHintTextColor(Color.GRAY)
        typeBox.visibility = View.GONE
        typeBox.addTextChangedListener(object : TextWatcher {
            override fun afterTextChanged(s: Editable?) {
                checkTyping(s.toString())
            }
            override fun beforeTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
            override fun onTextChanged(s: CharSequence?, a: Int, b: Int, c: Int) {}
        })
        root.addView(typeBox)

        wordCount = TextView(this)
        wordCount.setTextColor(Color.GRAY)
        wordCount.visibility = View.GONE
        root.addView(wordCount)

        setContentView(scroll)
    }

    override fun onResume() {
        super.onResume()
        handler.post(ticker)
    }

    override fun onPause() {
        handler.removeCallbacks(ticker)
        super.onPause()
    }

    private fun prefs() = getSharedPreferences("alarm", Context.MODE_PRIVATE)

    private fun updateStatus() {
        val p = prefs()
        val mode = p.getInt("mode", 0)
        val km = p.getFloat("km", 1f)

        if (mode == 1) {
            info.text = "Go to one of your saved places to stop the alarm"
            timeInfo.text = ""
            val n = (p.getString("places", "") ?: "").split("\n").count { it.isNotBlank() }
            placesInfo.text = if (n == 0) "No saved places yet. Use Emergency"
            else "You have $n saved places"
            return
        }

        val walked = p.getFloat("walked", 0f)
        info.text = "Walked " + walked.toInt() + " m of " + (km * 1000).toInt() + " m"
        placesInfo.text = ""

        if (p.getBoolean("counting", false)) {
            val left = (p.getLong("deadline", 0L) - System.currentTimeMillis()) / 1000L
            val s = if (left < 0) 0L else left
            timeInfo.text = "Time left: " + String.format("%d:%02d", s / 60, s % 60)
        } else {
            timeInfo.text = "Move 100 m to stop the sound"
        }
    }

    private fun words(text: String): List<String> =
        text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }

    private fun checkTyping(typedText: String) {
        val target = words(sample)
        val typed = words(typedText)
        wordCount.text = "${minOf(typed.size, target.size)} of ${target.size} words"
        if (typed.size >= target.size && typed.take(target.size) == target) {
            val s = Intent(this, RingService::class.java)
            s.action = RingService.ACTION_STOP
            startService(s)
            finish()
        }
    }

    @Deprecated("Deprecated in Java")
    override fun onBackPressed() {
        // Back is blocked while the alarm rings.
    }
}
