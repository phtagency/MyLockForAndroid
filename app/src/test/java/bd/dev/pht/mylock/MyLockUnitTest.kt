package bd.dev.pht.mylock

import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.data.RelockMode
import bd.dev.pht.mylock.data.SecurityPreferences
import bd.dev.pht.mylock.service.AppLockAccessibilityService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MyLockUnitTest {

    @Before
    fun setUp() {
        AppLockStateHolder.resetAll()
    }

    @Test
    fun pinFormatValidation_acceptsOnlyFourDigits() {
        assertTrue(SecurityPreferences.isValidPinFormat("1234"))
        assertTrue(SecurityPreferences.isValidPinFormat("0000"))
        assertFalse(SecurityPreferences.isValidPinFormat("123"))
        assertFalse(SecurityPreferences.isValidPinFormat("12345"))
        assertFalse(SecurityPreferences.isValidPinFormat("12a4"))
        assertFalse(SecurityPreferences.isValidPinFormat(""))
    }

    @Test
    fun stateHolder_relocksImmediatelyOnAppSwitch() {
        val targetApp = "org.mozilla.firefox"
        val otherApp = "com.android.launcher3"

        AppLockStateHolder.markTemporarilyUnlocked(targetApp)
        assertTrue(AppLockStateHolder.isTemporarilyUnlocked(targetApp))

        AppLockStateHolder.onForegroundPackageChanged(otherApp, RelockMode.IMMEDIATE)
        assertFalse(AppLockStateHolder.isTemporarilyUnlocked(targetApp))
    }

    @Test
    fun stateHolder_keepsUnlockedOnSwitchWhenScreenOffModeSelected() {
        val targetApp = "org.videolan.vlc"
        val otherApp = "com.android.launcher3"

        AppLockStateHolder.markTemporarilyUnlocked(targetApp)
        AppLockStateHolder.onForegroundPackageChanged(otherApp, RelockMode.SCREEN_OFF)
        assertTrue(AppLockStateHolder.isTemporarilyUnlocked(targetApp))

        AppLockStateHolder.onScreenOff()
        assertFalse(AppLockStateHolder.isTemporarilyUnlocked(targetApp))
    }

    @Test
    fun accessibilityService_skipsSelfSystemUiAndHomeLauncher() {
        val selfPkg = "bd.dev.pht.mylock"
        val homes = setOf("com.android.launcher3", "com.google.android.apps.nexuslauncher")

        assertTrue(AppLockAccessibilityService.shouldSkipLocking("", selfPkg, homes))
        assertTrue(AppLockAccessibilityService.shouldSkipLocking(selfPkg, selfPkg, homes))
        assertTrue(AppLockAccessibilityService.shouldSkipLocking("com.android.systemui", selfPkg, homes))
        assertTrue(AppLockAccessibilityService.shouldSkipLocking("android", selfPkg, homes))
        assertTrue(AppLockAccessibilityService.shouldSkipLocking("com.android.launcher3", selfPkg, homes))
        assertFalse(AppLockAccessibilityService.shouldSkipLocking("org.mozilla.firefox", selfPkg, homes))
    }
}
