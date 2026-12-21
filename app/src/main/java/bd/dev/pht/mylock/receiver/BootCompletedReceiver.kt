package bd.dev.pht.mylock.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.data.PermissionHelper
import bd.dev.pht.mylock.data.SecurityPreferences

class BootCompletedReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context?, intent: Intent?) {
        if (context == null || intent == null) return
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED -> {
                AppLockStateHolder.resetAll()
                val prefs = SecurityPreferences(context.applicationContext)
                if (prefs.hasPin()) {
                    val ready = PermissionHelper.checkAll(context.applicationContext).essentialReady
                    prefs.setProtectionNeedsCheck(!ready)
                }
            }
        }
    }
}
