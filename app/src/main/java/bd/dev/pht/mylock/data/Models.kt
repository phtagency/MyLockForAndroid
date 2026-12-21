package bd.dev.pht.mylock.data

import androidx.compose.ui.graphics.ImageBitmap

enum class ThemeMode {
    SYSTEM,
    LIGHT,
    DARK
}

enum class RelockMode {
    IMMEDIATE,
    SCREEN_OFF
}

enum class AppFilter {
    ALL,
    LOCKED,
    UNLOCKED
}

data class InstalledAppItem(
    val packageName: String,
    val label: String,
    val icon: ImageBitmap?,
    val isLocked: Boolean,
    val isSystemApp: Boolean
)

data class PermissionStatus(
    val accessibilityEnabled: Boolean = false,
    val overlayGranted: Boolean = false,
    val usageAccessGranted: Boolean = false
) {
    val essentialReady: Boolean
        get() = accessibilityEnabled && overlayGranted

    val activeCount: Int
        get() = listOf(accessibilityEnabled, overlayGranted, usageAccessGranted).count { it }
}
