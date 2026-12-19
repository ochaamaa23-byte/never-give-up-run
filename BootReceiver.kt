package com.vishwa.neverup

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val serviceIntent = Intent(context, RingService::class.java).apply {
            action = RingService.ACTION_START
        }
        context.startForegroundService(serviceIntent)
    }
}
