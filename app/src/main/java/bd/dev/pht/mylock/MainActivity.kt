package bd.dev.pht.mylock

import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.animation.Crossfade
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Settings
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.ui.MainTab
import bd.dev.pht.mylock.ui.MyLockViewModel
import bd.dev.pht.mylock.ui.screens.AppsScreen
import bd.dev.pht.mylock.ui.screens.PermissionsScreen
import bd.dev.pht.mylock.ui.screens.PinFlowMode
import bd.dev.pht.mylock.ui.screens.PinSetupScreen
import bd.dev.pht.mylock.ui.screens.SettingsScreen
import bd.dev.pht.mylock.ui.theme.MyLockTheme
import kotlinx.coroutines.launch

class MainActivity : ComponentActivity() {

    private val viewModel: MyLockViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        setContent {
            val state by viewModel.uiState.collectAsStateWithLifecycle()
            val lifecycleOwner = LocalLifecycleOwner.current
            val snackbarHostState = remember { SnackbarHostState() }
            val scope = rememberCoroutineScope()

            var requiresSelfUnlock by remember {
                mutableStateOf(
                    state.isPinSet && state.lockSelf && !AppLockStateHolder.isMyLockSessionUnlocked()
                )
            }

            // Refresh permissions and installed apps when returning from Settings or another app
            DisposableEffect(lifecycleOwner, state.isPinSet, state.lockSelf) {
                val observer = LifecycleEventObserver { _, event ->
                    when (event) {
                        Lifecycle.Event.ON_RESUME -> {
                            viewModel.refreshPermissions()
                            if (state.isPinSet && state.lockSelf && !AppLockStateHolder.isMyLockSessionUnlocked()) {
                                requiresSelfUnlock = true
                            }
                        }
                        Lifecycle.Event.ON_STOP -> {
                            if (state.lockSelf && !isChangingConfigurations) {
                                AppLockStateHolder.setMyLockSessionUnlocked(false)
                            }
                        }
                        else -> Unit
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }

            val pinCreatedMsg = stringResource(R.string.pin_created_toast)
            val pinChangedMsg = stringResource(R.string.pin_changed_toast)

            MyLockTheme(themeMode = state.themeMode) {
                when {
                    !state.isPinSet -> {
                        PinSetupScreen(
                            mode = PinFlowMode.FIRST_TIME_SETUP,
                            onVerifyPin = viewModel::verifyPin,
                            onSavePin = viewModel::savePin,
                            onSuccess = {
                                requiresSelfUnlock = false
                                viewModel.onFirstPinCreated()
                                scope.launch { snackbarHostState.showSnackbar(pinCreatedMsg) }
                            }
                        )
                    }
                    requiresSelfUnlock -> {
                        PinSetupScreen(
                            mode = PinFlowMode.VERIFY_SELF_UNLOCK,
                            onVerifyPin = viewModel::verifyPin,
                            onSavePin = viewModel::savePin,
                            onSuccess = {
                                AppLockStateHolder.setMyLockSessionUnlocked(true)
                                requiresSelfUnlock = false
                            }
                        )
                    }
                    state.isChangePinOpen -> {
                        PinSetupScreen(
                            mode = PinFlowMode.CHANGE_PIN,
                            onVerifyPin = viewModel::verifyPin,
                            onSavePin = viewModel::savePin,
                            onSuccess = {
                                viewModel.closeChangePin()
                                scope.launch { snackbarHostState.showSnackbar(pinChangedMsg) }
                            },
                            onCancel = viewModel::closeChangePin
                        )
                    }
                    else -> {
                        MyLockMainShell(
                            selectedTab = state.selectedTab,
                            onTabSelected = viewModel::onTabSelected,
                            snackbarHostState = snackbarHostState,
                            content = { contentModifier ->
                                Crossfade(
                                    targetState = state.selectedTab,
                                    label = "main_tab_crossfade",
                                    modifier = contentModifier
                                ) { tab ->
                                    Box(
                                        modifier = Modifier.fillMaxSize(),
                                        contentAlignment = Alignment.TopCenter
                                    ) {
                                        when (tab) {
                                            MainTab.APPS -> AppsScreen(
                                                apps = state.filteredApps,
                                                isLoading = state.isLoadingApps,
                                                searchQuery = state.searchQuery,
                                                selectedFilter = state.selectedFilter,
                                                lockedCount = state.lockedCount,
                                                totalCount = state.apps.size,
                                                permissions = state.permissions,
                                                onSearchQueryChange = viewModel::onSearchQueryChange,
                                                onFilterSelected = viewModel::onFilterSelected,
                                                onToggleLock = viewModel::toggleAppLock,
                                                onOpenSetup = { viewModel.onTabSelected(MainTab.SETUP) }
                                            )
                                            MainTab.SETUP -> PermissionsScreen(
                                                permissions = state.permissions,
                                                onContinueToApps = { viewModel.onTabSelected(MainTab.APPS) }
                                            )
                                            MainTab.SETTINGS -> SettingsScreen(
                                                themeMode = state.themeMode,
                                                relockMode = state.relockMode,
                                                lockSelf = state.lockSelf,
                                                permissions = state.permissions,
                                                onThemeModeChange = viewModel::setThemeMode,
                                                onRelockModeChange = viewModel::setRelockMode,
                                                onLockSelfChange = viewModel::setLockSelf,
                                                onChangePinClick = viewModel::openChangePin,
                                                onOpenPermissionsClick = { viewModel.onTabSelected(MainTab.SETUP) }
                                            )
                                        }
                                    }
                                }
                            }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MyLockMainShell(
    selectedTab: MainTab,
    onTabSelected: (MainTab) -> Unit,
    snackbarHostState: SnackbarHostState,
    content: @Composable (Modifier) -> Unit
) {
    val navItems = listOf(
        Triple(
            MainTab.APPS,
            stringResource(R.string.nav_apps),
            Pair(Icons.Rounded.Apps, Icons.Outlined.Apps)
        ),
        Triple(
            MainTab.SETUP,
            stringResource(R.string.nav_setup),
            Pair(Icons.Rounded.Shield, Icons.Outlined.Shield)
        ),
        Triple(
            MainTab.SETTINGS,
            stringResource(R.string.nav_settings),
            Pair(Icons.Rounded.Settings, Icons.Outlined.Settings)
        )
    )

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useRail = maxWidth >= 600.dp

        if (useRail) {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    NavigationRail(
                        containerColor = MaterialTheme.colorScheme.surface
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationRailItem(
                                selected = selected,
                                onClick = { onTabSelected(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                    content(Modifier.weight(1f))
                }
            }
        } else {
            Scaffold(
                containerColor = MaterialTheme.colorScheme.background,
                snackbarHost = { SnackbarHost(snackbarHostState) },
                contentWindowInsets = WindowInsets.safeDrawing,
                bottomBar = {
                    NavigationBar(
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        navItems.forEach { (tab, label, icons) ->
                            val selected = selectedTab == tab
                            NavigationBarItem(
                                selected = selected,
                                onClick = { onTabSelected(tab) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) icons.first else icons.second,
                                        contentDescription = label
                                    )
                                },
                                label = { Text(label) },
                                modifier = Modifier.testTag("nav_${tab.name.lowercase()}")
                            )
                        }
                    }
                }
            ) { innerPadding ->
                content(Modifier.padding(innerPadding))
            }
        }
    }
}
