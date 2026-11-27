package com.stepan.boostr.service

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent

/** Po restartu telefonu (nebo aktualizaci appky) znovu spustí Boostr na pozadí. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            -> BoostrService.start(context)
        }
    }
}
