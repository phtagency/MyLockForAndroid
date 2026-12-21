package bd.dev.pht.mylock

import android.app.Application
import bd.dev.pht.mylock.data.SecurityPreferences

class MyLockApp : Application() {
    lateinit var securityPreferences: SecurityPreferences
        private set

    override fun onCreate() {
        super.onCreate()
        securityPreferences = SecurityPreferences(this)
    }
}
