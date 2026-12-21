package bd.dev.pht.mylock.service

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.data.SecurityPreferences
import bd.dev.pht.mylock.ui.LockScreenActivity

class AppLockAccessibilityService : AccessibilityService() {

    private val securityPreferences: SecurityPreferences by lazy {
        SecurityPreferences(applicationContext)
    }
    private var receiverRegistered = false
    private var cachedHomePackages: Set<String> = emptySet()

    private val screenStateReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == Intent.ACTION_SCREEN_OFF) {
                AppLockStateHolder.onScreenOff()
            }
        }
    }

    override fun onServiceConnected() {
        super.onServiceConnected()
        cachedHomePackages = resolveHomePackages()
        securityPreferences.setProtectionNeedsCheck(false)
        registerScreenReceiver()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        val currentEvent = event ?: return
        if (currentEvent.eventType != AccessibilityEvent.TYPE_WINDOW_STATE_CHANGED) return

        val pkg = currentEvent.packageName?.toString()?.trim().orEmpty()
        if (pkg.isEmpty()) return

        try {
            if (!securityPreferences.hasPin()) return
            if (isNeverLockPackage(pkg)) {
                val relockMode = securityPreferences.getRelockModeSnapshot()
                if (cachedHomePackages.contains(pkg)) {
                    AppLockStateHolder.onForegroundPackageChanged(pkg, relockMode)
                }
                return
            }

            if (isActiveInputMethod(pkg)) return

            val relockMode = securityPreferences.getRelockModeSnapshot()
            AppLockStateHolder.onForegroundPackageChanged(pkg, relockMode)

            if (!securityPreferences.isPackageLocked(pkg)) return
            if (AppLockStateHolder.isTemporarilyUnlocked(pkg)) return
            if (AppLockStateHolder.isLockScreenVisible()) return

            launchLockScreen(pkg)
        } catch (_: Exception) {
            AppLockStateHolder.setLockScreenVisible(false)
        }
    }

    override fun onInterrupt() {
        AppLockStateHolder.setLockScreenVisible(false)
    }

    override fun onDestroy() {
        unregisterScreenReceiver()
        AppLockStateHolder.setLockScreenVisible(false)
        super.onDestroy()
    }

    private fun launchLockScreen(targetPackage: String) {
        AppLockStateHolder.setLockScreenVisible(true)
        val lockIntent = Intent(this, LockScreenActivity::class.java).apply {
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_EXCLUDE_FROM_RECENTS or
                    Intent.FLAG_ACTIVITY_NO_ANIMATION
            )
            putExtra(LockScreenActivity.EXTRA_TARGET_PACKAGE, targetPackage)
        }
        runCatching { startActivity(lockIntent) }
            .onFailure { AppLockStateHolder.setLockScreenVisible(false) }
    }

    private fun isNeverLockPackage(pkg: String): Boolean {
        if (pkg == packageName) return true
        if (PROTECTED_SYSTEM_PACKAGES.contains(pkg)) return true
        if (cachedHomePackages.isEmpty()) {
            cachedHomePackages = resolveHomePackages()
        }
        return cachedHomePackages.contains(pkg)
    }

    private fun isActiveInputMethod(pkg: String): Boolean {
        val imm = getSystemService(Context.INPUT_METHOD_SERVICE) as? InputMethodManager
            ?: return false
        return runCatching {
            imm.enabledInputMethodList.any { it.packageName == pkg }
        }.getOrDefault(false)
    }

    private fun resolveHomePackages(): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        return runCatching {
            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            resolved.mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun registerScreenReceiver() {
        if (receiverRegistered) return
        val filter = IntentFilter(Intent.ACTION_SCREEN_OFF)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                registerReceiver(screenStateReceiver, filter, Context.RECEIVER_NOT_EXPORTED)
            } else {
                registerReceiver(screenStateReceiver, filter)
            }
            receiverRegistered = true
        }
    }

    private fun unregisterScreenReceiver() {
        if (!receiverRegistered) return
        runCatching { unregisterReceiver(screenStateReceiver) }
        receiverRegistered = false
    }

    companion object {
        internal val PROTECTED_SYSTEM_PACKAGES = setOf(
            "com.android.systemui",
            "android",
            "com.android.permissioncontroller",
            "com.google.android.permissioncontroller",
            "com.google.android.inputmethod.latin"
        )

        internal fun shouldSkipLocking(
            candidatePackage: String,
            selfPackage: String,
            homePackages: Set<String>
        ): Boolean {
            if (candidatePackage.isBlank()) return true
            if (candidatePackage == selfPackage) return true
            if (PROTECTED_SYSTEM_PACKAGES.contains(candidatePackage)) return true
            return homePackages.contains(candidatePackage)
        }
    }
}
