package bd.dev.pht.mylock.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import bd.dev.pht.mylock.MyLockApp
import bd.dev.pht.mylock.data.AppFilter
import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.data.InstalledAppItem
import bd.dev.pht.mylock.data.InstalledAppsRepository
import bd.dev.pht.mylock.data.PermissionHelper
import bd.dev.pht.mylock.data.PermissionStatus
import bd.dev.pht.mylock.data.RelockMode
import bd.dev.pht.mylock.data.SecurityPreferences
import bd.dev.pht.mylock.data.ThemeMode
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class MainTab {
    APPS,
    SETUP,
    SETTINGS
}

data class MyLockUiState(
    val apps: List<InstalledAppItem> = emptyList(),
    val filteredApps: List<InstalledAppItem> = emptyList(),
    val isLoadingApps: Boolean = true,
    val searchQuery: String = "",
    val selectedFilter: AppFilter = AppFilter.ALL,
    val lockedCount: Int = 0,
    val permissions: PermissionStatus = PermissionStatus(),
    val selectedTab: MainTab = MainTab.APPS,
    val isPinSet: Boolean = false,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val relockMode: RelockMode = RelockMode.IMMEDIATE,
    val lockSelf: Boolean = true,
    val isChangePinOpen: Boolean = false
)

class MyLockViewModel(application: Application) : AndroidViewModel(application) {

    val securityPreferences: SecurityPreferences =
        (application as? MyLockApp)?.securityPreferences ?: SecurityPreferences(application)

    private val appsRepository = InstalledAppsRepository(application)

    private val _allApps = MutableStateFlow<List<InstalledAppItem>>(emptyList())
    private val _isLoadingApps = MutableStateFlow(true)
    private val _searchQuery = MutableStateFlow("")
    private val _selectedFilter = MutableStateFlow(AppFilter.ALL)
    private val _permissions = MutableStateFlow(PermissionHelper.checkAll(application))
    private val _selectedTab = MutableStateFlow(MainTab.APPS)
    private val _isChangePinOpen = MutableStateFlow(false)

    val uiState: StateFlow<MyLockUiState> = combine(
        _allApps,
        _isLoadingApps,
        _searchQuery,
        _selectedFilter,
        securityPreferences.lockedPackages,
        _permissions,
        _selectedTab,
        securityPreferences.isPinSet,
        securityPreferences.themeMode,
        securityPreferences.relockMode,
        securityPreferences.lockSelf,
        _isChangePinOpen
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val allApps = values[0] as List<InstalledAppItem>
        val isLoading = values[1] as Boolean
        val query = values[2] as String
        val filter = values[3] as AppFilter
        @Suppress("UNCHECKED_CAST")
        val lockedSet = values[4] as Set<String>
        val permissions = values[5] as PermissionStatus
        val tab = values[6] as MainTab
        val isPinSet = values[7] as Boolean
        val themeMode = values[8] as ThemeMode
        val relockMode = values[9] as RelockMode
        val lockSelf = values[10] as Boolean
        val isChangePinOpen = values[11] as Boolean

        val syncedApps = allApps.map { it.copy(isLocked = lockedSet.contains(it.packageName)) }
            .sortedWith(
                compareByDescending<InstalledAppItem> { it.isLocked }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            )

        val trimmedQuery = query.trim()
        val filtered = syncedApps.filter { app ->
            val matchesFilter = when (filter) {
                AppFilter.ALL -> true
                AppFilter.LOCKED -> app.isLocked
                AppFilter.UNLOCKED -> !app.isLocked
            }
            val matchesQuery = trimmedQuery.isEmpty() ||
                app.label.contains(trimmedQuery, ignoreCase = true) ||
                app.packageName.contains(trimmedQuery, ignoreCase = true)
            matchesFilter && matchesQuery
        }

        MyLockUiState(
            apps = syncedApps,
            filteredApps = filtered,
            isLoadingApps = isLoading,
            searchQuery = query,
            selectedFilter = filter,
            lockedCount = syncedApps.count { it.isLocked },
            permissions = permissions,
            selectedTab = tab,
            isPinSet = isPinSet,
            themeMode = themeMode,
            relockMode = relockMode,
            lockSelf = lockSelf,
            isChangePinOpen = isChangePinOpen
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = MyLockUiState(
            isPinSet = securityPreferences.hasPin(),
            permissions = PermissionHelper.checkAll(application),
            themeMode = securityPreferences.themeMode.value,
            relockMode = securityPreferences.relockMode.value,
            lockSelf = securityPreferences.lockSelf.value
        )
    )

    init {
        loadApps()
    }

    fun loadApps() {
        viewModelScope.launch {
            _isLoadingApps.value = true
            val locked = securityPreferences.getLockedPackagesSnapshot()
            _allApps.value = appsRepository.loadLaunchableApps(locked)
            _isLoadingApps.value = false
        }
    }

    fun refreshPermissions() {
        _permissions.update { PermissionHelper.checkAll(getApplication()) }
    }

    fun onSearchQueryChange(query: String) {
        _searchQuery.value = query
    }

    fun onFilterSelected(filter: AppFilter) {
        _selectedFilter.value = filter
    }

    fun onTabSelected(tab: MainTab) {
        _selectedTab.value = tab
    }

    fun toggleAppLock(packageName: String, locked: Boolean) {
        securityPreferences.setPackageLocked(packageName, locked)
        if (!locked) {
            AppLockStateHolder.clearUnlockedFor(packageName)
        }
    }

    fun setThemeMode(mode: ThemeMode) {
        securityPreferences.setThemeMode(mode)
    }

    fun setRelockMode(mode: RelockMode) {
        securityPreferences.setRelockMode(mode)
    }

    fun setLockSelf(enabled: Boolean) {
        securityPreferences.setLockSelf(enabled)
    }

    fun openChangePin() {
        _isChangePinOpen.value = true
    }

    fun closeChangePin() {
        _isChangePinOpen.value = false
    }

    fun savePin(pin: String): Boolean {
        return securityPreferences.savePin(pin)
    }

    fun verifyPin(pin: String): Boolean {
        return securityPreferences.verifyPin(pin)
    }

    fun onFirstPinCreated() {
        AppLockStateHolder.setMyLockSessionUnlocked(true)
        if (!PermissionHelper.checkAll(getApplication()).essentialReady) {
            _selectedTab.value = MainTab.SETUP
        } else {
            _selectedTab.value = MainTab.APPS
        }
    }
}
