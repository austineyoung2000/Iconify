package com.drdisagree.reconify.services.receivers

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.drdisagree.reconify.services.schedulers.UpdateScheduler

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            UpdateScheduler.scheduleUpdates(context)
        }
    }
}
