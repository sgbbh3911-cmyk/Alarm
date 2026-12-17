package com.example.chargealarm

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            val p = context.getSharedPreferences("alarm", Context.MODE_PRIVATE)
            if (p.getBoolean("enabled", false)) {
                try {
                    context.startForegroundService(Intent(context, AlarmService::class.java))
                } catch (e: Exception) {
                }
            }
        }
    }
}
