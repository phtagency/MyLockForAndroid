package bd.dev.pht.mylock.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import bd.dev.pht.mylock.R
import bd.dev.pht.mylock.data.SecurityPreferences
import bd.dev.pht.mylock.ui.components.PinPad
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

enum class PinFlowMode {
    FIRST_TIME_SETUP,
    VERIFY_SELF_UNLOCK,
    CHANGE_PIN
}

private enum class PinFlowStep {
    VERIFY_CURRENT,
    CREATE_NEW,
    CONFIRM_NEW
}

@Composable
fun PinSetupScreen(
    mode: PinFlowMode,
    onVerifyPin: (String) -> Boolean,
    onSavePin: (String) -> Boolean,
    onSuccess: () -> Unit,
    onCancel: (() -> Unit)? = null
) {
    val scope = rememberCoroutineScope()
    val initialStep = when (mode) {
        PinFlowMode.FIRST_TIME_SETUP -> PinFlowStep.CREATE_NEW
        PinFlowMode.VERIFY_SELF_UNLOCK -> PinFlowStep.VERIFY_CURRENT
        PinFlowMode.CHANGE_PIN -> PinFlowStep.VERIFY_CURRENT
    }

    var step by remember(mode) { mutableStateOf(initialStep) }
    var enteredPin by remember { mutableStateOf("") }
    var firstPin by remember { mutableStateOf("") }
    var errorMessage by remember { mutableStateOf<String?>(null) }
    var shakeTrigger by remember { mutableIntStateOf(0) }
    var failedAttempts by remember { mutableIntStateOf(0) }
    var lockoutSeconds by remember { mutableIntStateOf(0) }
    var isProcessing by remember { mutableStateOf(false) }

    val mismatchError = stringResource(R.string.pin_error_mismatch)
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

    if (onCancel != null) {
        BackHandler(onBack = onCancel)
    }

    val title = when (mode) {
        PinFlowMode.FIRST_TIME_SETUP -> when (step) {
            PinFlowStep.CREATE_NEW -> stringResource(R.string.pin_create_title)
            else -> stringResource(R.string.pin_confirm_title)
        }
        PinFlowMode.VERIFY_SELF_UNLOCK -> stringResource(R.string.pin_verify_title)
        PinFlowMode.CHANGE_PIN -> when (step) {
            PinFlowStep.VERIFY_CURRENT -> stringResource(R.string.pin_change_current_title)
            PinFlowStep.CREATE_NEW -> stringResource(R.string.pin_change_new_title)
            PinFlowStep.CONFIRM_NEW -> stringResource(R.string.pin_change_confirm_title)
        }
    }

    val subtitle = when (mode) {
        PinFlowMode.FIRST_TIME_SETUP -> when (step) {
            PinFlowStep.CREATE_NEW -> stringResource(R.string.pin_create_subtitle)
            else -> stringResource(R.string.pin_confirm_subtitle)
        }
        PinFlowMode.VERIFY_SELF_UNLOCK -> stringResource(R.string.pin_verify_subtitle)
        PinFlowMode.CHANGE_PIN -> when (step) {
            PinFlowStep.VERIFY_CURRENT -> stringResource(R.string.pin_change_current_subtitle)
            PinFlowStep.CREATE_NEW -> stringResource(R.string.pin_change_new_subtitle)
            PinFlowStep.CONFIRM_NEW -> stringResource(R.string.pin_change_confirm_subtitle)
        }
    }

    val displayedError = if (lockoutSeconds > 0) {
        stringResource(R.string.pin_error_locked_out, lockoutSeconds)
    } else {
        errorMessage
    }

    fun handleComplete(pin: String) {
        if (isProcessing) return
        isProcessing = true
        scope.launch {
            delay(90L)
            when (step) {
                PinFlowStep.VERIFY_CURRENT -> {
                    if (onVerifyPin(pin)) {
                        failedAttempts = 0
                        errorMessage = null
                        if (mode == PinFlowMode.VERIFY_SELF_UNLOCK) {
                            onSuccess()
                        } else {
                            enteredPin = ""
                            step = PinFlowStep.CREATE_NEW
                        }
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
                }
                PinFlowStep.CREATE_NEW -> {
                    firstPin = pin
                    enteredPin = ""
                    errorMessage = null
                    step = PinFlowStep.CONFIRM_NEW
                }
                PinFlowStep.CONFIRM_NEW -> {
                    if (pin == firstPin) {
                        val saved = onSavePin(pin)
                        if (saved) {
                            onSuccess()
                        } else {
                            shakeTrigger += 1
                            enteredPin = ""
                            firstPin = ""
                            step = PinFlowStep.CREATE_NEW
                            errorMessage = mismatchError
                        }
                    } else {
                        shakeTrigger += 1
                        enteredPin = ""
                        firstPin = ""
                        step = PinFlowStep.CREATE_NEW
                        errorMessage = mismatchError
                    }
                }
            }
            isProcessing = false
        }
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
                .padding(horizontal = 24.dp, vertical = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            if (onCancel != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.Start
                ) {
                    IconButton(
                        onClick = onCancel,
                        modifier = Modifier.testTag("pin_cancel_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = stringResource(R.string.action_back),
                            tint = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(36.dp))
            }

            Spacer(modifier = Modifier.weight(1f, fill = true))

            // Emblem Badge
            Surface(
                modifier = Modifier.size(72.dp),
                shape = CircleShape,
                color = MaterialTheme.colorScheme.primaryContainer
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = if (mode == PinFlowMode.VERIFY_SELF_UNLOCK) {
                            Icons.Rounded.Lock
                        } else {
                            Icons.Rounded.Shield
                        },
                        contentDescription = null,
                        modifier = Modifier.size(34.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Step indicator for multi-step setup/change flows
            if (mode != PinFlowMode.VERIFY_SELF_UNLOCK) {
                val totalSteps = if (mode == PinFlowMode.CHANGE_PIN) 3 else 2
                val activeStepIndex = when (mode) {
                    PinFlowMode.FIRST_TIME_SETUP -> if (step == PinFlowStep.CREATE_NEW) 0 else 1
                    PinFlowMode.CHANGE_PIN -> when (step) {
                        PinFlowStep.VERIFY_CURRENT -> 0
                        PinFlowStep.CREATE_NEW -> 1
                        PinFlowStep.CONFIRM_NEW -> 2
                    }
                    else -> 0
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    repeat(totalSteps) { idx ->
                        Box(
                            modifier = Modifier
                                .size(width = if (idx == activeStepIndex) 24.dp else 8.dp, height = 6.dp)
                                .clip(CircleShape)
                                .background(
                                    if (idx <= activeStepIndex) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.outlineVariant
                                    }
                                )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }

            AnimatedContent(
                targetState = Pair(title, subtitle),
                transitionSpec = {
                    (fadeIn() + slideInHorizontally { it / 6 }) togetherWith
                        (fadeOut() + slideOutHorizontally { -it / 6 })
                },
                label = "pin_header_transition"
            ) { (t, s) ->
                Column(
                    modifier = Modifier.widthIn(max = 320.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = t,
                        style = MaterialTheme.typography.headlineMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = s,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }

            Spacer(modifier = Modifier.height(36.dp))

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
                            handleComplete(enteredPin)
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

            Spacer(modifier = Modifier.weight(1.2f, fill = true))

            Text(
                text = stringResource(R.string.setup_privacy_note),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.75f),
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 12.dp)
            )
        }
    }
}
