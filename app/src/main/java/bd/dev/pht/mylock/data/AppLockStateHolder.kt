package bd.dev.pht.mylock.data

/**
 * In-memory coordinator tracking temporarily unlocked packages across the
 * AccessibilityService, LockScreenActivity, and MainActivity lifecycle.
 */
object AppLockStateHolder {

    private val lock = Any()
    private val unlockedPackages = mutableSetOf<String>()
    private var lastForegroundPackage: String? = null
    private var isLockScreenVisible: Boolean = false
    private var myLockSessionUnlocked: Boolean = false

    fun isTemporarilyUnlocked(packageName: String): Boolean = synchronized(lock) {
        unlockedPackages.contains(packageName)
    }

    fun markTemporarilyUnlocked(packageName: String) = synchronized(lock) {
        unlockedPackages.add(packageName)
        lastForegroundPackage = packageName
    }

    fun onForegroundPackageChanged(newPackage: String, relockMode: RelockMode) = synchronized(lock) {
        val previous = lastForegroundPackage
        if (relockMode == RelockMode.IMMEDIATE && previous != null && previous != newPackage) {
            unlockedPackages.remove(previous)
        }
        lastForegroundPackage = newPackage
    }

    fun onScreenOff() = synchronized(lock) {
        unlockedPackages.clear()
        lastForegroundPackage = null
        myLockSessionUnlocked = false
    }

    fun setLockScreenVisible(visible: Boolean) = synchronized(lock) {
        isLockScreenVisible = visible
    }

    fun isLockScreenVisible(): Boolean = synchronized(lock) {
        isLockScreenVisible
    }

    fun isMyLockSessionUnlocked(): Boolean = synchronized(lock) {
        myLockSessionUnlocked
    }

    fun setMyLockSessionUnlocked(unlocked: Boolean) = synchronized(lock) {
        myLockSessionUnlocked = unlocked
    }

    fun clearUnlockedFor(packageName: String) = synchronized(lock) {
        unlockedPackages.remove(packageName)
    }

    fun resetAll() = synchronized(lock) {
        unlockedPackages.clear()
        lastForegroundPackage = null
        isLockScreenVisible = false
        myLockSessionUnlocked = false
    }
}
