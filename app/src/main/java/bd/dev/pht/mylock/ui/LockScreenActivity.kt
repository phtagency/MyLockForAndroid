package bd.dev.pht.mylock.ui

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bd.dev.pht.mylock.R
import bd.dev.pht.mylock.data.AppLockStateHolder
import bd.dev.pht.mylock.data.InstalledAppsRepository
import bd.dev.pht.mylock.data.SecurityPreferences
import bd.dev.pht.mylock.ui.components.PinPad
import bd.dev.pht.mylock.ui.theme.MyLockTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Dedicated full-screen foreground PIN gate launched immediately when a locked app opens.
 * Sets FLAG_SECURE to prevent screenshots/recent-tasks leaks and routes Back presses to Home.
 */
class LockScreenActivity : ComponentActivity() {

    private lateinit var securityPreferences: SecurityPreferences
    private lateinit var appsRepository: InstalledAppsRepository
    private var targetPackage: String = ""

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_SECURE)

        securityPreferences = SecurityPreferences(this)
        appsRepository = InstalledAppsRepository(this)
        targetPackage = intent.getStringExtra(EXTRA_TARGET_PACKAGE).orEmpty()

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    returnToHome()
                }
            }
        )

        val appLabel = if (targetPackage.isNotEmpty()) {
            appsRepository.getAppLabel(targetPackage)
        } else {
            getString(R.string.app_name)
        }
        val appIcon = if (targetPackage.isNotEmpty()) {
            appsRepository.getAppIcon(targetPackage)
        } else {
            null
        }

        setContent {
            val themeMode by securityPreferences.themeMode.collectAsState()
            MyLockTheme(themeMode = themeMode) {
                AppLockOverlayContent(
                    appLabel = appLabel,
                    appIcon = appIcon,
                    onVerifyPin = { pin -> securityPreferences.verifyPin(pin) },
                    onUnlocked = {
                        if (targetPackage.isNotEmpty()) {
                            AppLockStateHolder.markTemporarilyUnlocked(targetPackage)
                        }
                        AppLockStateHolder.setLockScreenVisible(false)
                        finish()
                        if (android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, 0)
                        } else {
                            @Suppress("DEPRECATION")
                            overridePendingTransition(0, 0)
                        }
                    },
                    onReturnHome = { returnToHome() }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AppLockStateHolder.setLockScreenVisible(true)
    }

    override fun onStop() {
        AppLockStateHolder.setLockScreenVisible(false)
        super.onStop()
    }

    override fun onDestroy() {
        AppLockStateHolder.setLockScreenVisible(false)
        super.onDestroy()
    }

    private fun returnToHome() {
        AppLockStateHolder.setLockScreenVisible(false)
        val homeIntent = Intent(Intent.ACTION_MAIN).apply {
            addCategory(Intent.CATEGORY_HOME)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK
        }
        startActivity(homeIntent)
        finish()
    }

    companion object {
        const val EXTRA_TARGET_PACKAGE = "bd.dev.pht.mylock.EXTRA_TARGET_PACKAGE"
    }
}

@Composable
private fun AppLockOverlayContent(
    appLabel: String,
    appIcon: ImageBitmap?,
    onVerifyPin: (String) -> Boolean,
    onUnlocked: () -> Unit,
    onReturnHome: () -> Unit
) {
    val scope = rememberCoroutineScope()
    var enteredPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutSeconds by remember { mutableIntStateOf(0) }
    var isProcessing by remember { mutableStateOf(false) }

    val incorrectError = stringResource(R.string.pin_error_incorrect)

    LaunchedEffect(lockoutSeconds) {
        if (lockoutSeconds > 0) {
            delay(1000L)
            lockoutSeconds -= 1
            if (lockoutSeconds == 0) {
                errorMessage = null
            }
        }
    }

    val displayedError = if (lockoutSeconds > 0) {
        stringResource(R.string.pin_error_locked_out, lockoutSeconds)
    } else {
        errorMessage
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colors = listOf(
                        MaterialTheme.colorScheme.background,
                        MaterialTheme.colorScheme.surfaceContainerLow
                    )
                )
            )
            .systemBarsPadding()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 24.dp, vertical = 20.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Spacer(modifier = Modifier.height(12.dp))

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = stringResource(R.string.cd_app_icon, appLabel),
                        modifier = Modifier
                            .size(72.dp)
                            .clip(RoundedCornerShape(18.dp))
                    )
                } else {
                    Surface(
                        modifier = Modifier.size(72.dp),
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.primaryContainer
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Rounded.Lock,
                                contentDescription = null,
                                modifier = Modifier.size(34.dp),
                                tint = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(18.dp))

                Text(
                    text = appLabel,
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onBackground,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = stringResource(R.string.lock_screen_enter_pin, appLabel),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }

            PinPad(
                enteredLength = enteredPin.length,
                pinLength = SecurityPreferences.PIN_LENGTH,
                errorMessage = displayedError,
                shakeTrigger = shakeTrigger,
                enabled = lockoutSeconds == 0 && !isProcessing,
                onDigitPress = { digit ->
                    if (enteredPin.length < SecurityPreferences.PIN_LENGTH) {
                        errorMessage = null
                        enteredPin += digit.toString()
                        if (enteredPin.length == SecurityPreferences.PIN_LENGTH) {
                            isProcessing = true
                            val attempt = enteredPin
                            scope.launch {
                                delay(80L)
                                if (onVerifyPin(attempt)) {
                                    onUnlocked()
                                } else {
                                    failedAttempts += 1
                                    shakeTrigger += 1
                                    enteredPin = ""
                                    if (failedAttempts >= 5) {
                                        lockoutSeconds = 15
                                        failedAttempts = 0
                                    } else {
                                        errorMessage = incorrectError
                                    }
                                }
                                isProcessing = false
                            }
                        }
                    }
                },
                onBackspacePress = {
                    if (enteredPin.isNotEmpty()) {
                        enteredPin = enteredPin.dropLast(1)
                        errorMessage = null
                    }
                },
                onClearPress = {
                    enteredPin = ""
                    errorMessage = null
                }
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                TextButton(
                    onClick = onReturnHome,
                    modifier = Modifier.testTag("lock_screen_home_button")
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Home,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.size(8.dp))
                    Text(text = stringResource(R.string.lock_screen_go_home))
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = stringResource(R.string.lock_screen_protected_by),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f)
                )
            }
        }
    }
}
