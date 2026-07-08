package uk.popok.applock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log

class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == Intent.ACTION_BOOT_COMPLETED) {
            Log.d("BootReceiver", "Boot completed detected")
            // Accessibility services are usually restarted automatically by the system
            // if they were enabled before reboot.
            // However, some ROMs might require the app to be "woken up".
        }
    }
}
