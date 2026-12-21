package bd.dev.pht.mylock

import android.content.Context
import android.content.Intent
import androidx.test.core.app.ApplicationProvider
import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.data.SecurityPreferences
import bd.dev.pht.mylock.data.ThemeMode
import bd.dev.pht.mylock.receiver.BootCompletedReceiver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class MyLockRobolectricTest {

    @Test
    fun appMetadataStrings_matchRequestedBranding() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        assertEquals("MyLock", context.getString(R.string.app_name))
        assertEquals("Parvej Husen Talukder", context.getString(R.string.developer_name))
        assertEquals("pht.dev.bd", context.getString(R.string.developer_website))
    }

    @Test
    fun securityPreferences_persistsLockedPackagesAndThemeMode() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val prefs = SecurityPreferences(context)

        prefs.setPackageLocked("org.mozilla.firefox", true)
        assertTrue(prefs.isPackageLocked("org.mozilla.firefox"))

        prefs.setPackageLocked("org.mozilla.firefox", false)
        assertFalse(prefs.isPackageLocked("org.mozilla.firefox"))

        prefs.setThemeMode(ThemeMode.DARK)
        assertEquals(ThemeMode.DARK, prefs.themeMode.value)
    }

    @Test
    fun bootCompletedReceiver_resetsTemporaryUnlocks() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        AppLockStateHolder.markTemporarilyUnlocked("org.mozilla.firefox")
        assertTrue(AppLockStateHolder.isTemporarilyUnlocked("org.mozilla.firefox"))

        val receiver = BootCompletedReceiver()
        receiver.onReceive(context, Intent(Intent.ACTION_BOOT_COMPLETED))

        assertFalse(AppLockStateHolder.isTemporarilyUnlocked("org.mozilla.firefox"))
    }
}
