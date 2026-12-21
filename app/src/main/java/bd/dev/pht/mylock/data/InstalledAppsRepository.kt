package bd.dev.pht.mylock.data

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.Drawable
import android.os.Build
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import bd.dev.pht.mylock.service.AppLockAccessibilityService
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

class InstalledAppsRepository(context: Context) {

    private val appContext = context.applicationContext
    private val packageManager: PackageManager = appContext.packageManager
    private val selfPackageName: String = appContext.packageName
    private val iconCache = mutableMapOf<String, ImageBitmap>()

    suspend fun loadLaunchableApps(lockedPackages: Set<String>): List<InstalledAppItem> =
        withContext(Dispatchers.IO) {
            val excludedPackages = resolveExcludedPackages()
            val launcherIntent = Intent(Intent.ACTION_MAIN).apply {
                addCategory(Intent.CATEGORY_LAUNCHER)
            }

            val resolved = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    launcherIntent,
                    PackageManager.ResolveInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(launcherIntent, 0)
            }

            resolved
                .mapNotNull { info ->
                    val pkg = info.activityInfo?.packageName ?: return@mapNotNull null
                    if (excludedPackages.contains(pkg)) return@mapNotNull null
                    val label = info.loadLabel(packageManager)?.toString()?.trim()
                        ?.takeIf { it.isNotEmpty() } ?: pkg
                    val appInfo = info.activityInfo?.applicationInfo
                    val isSystem = appInfo != null &&
                        (appInfo.flags and ApplicationInfo.FLAG_SYSTEM) != 0 &&
                        (appInfo.flags and ApplicationInfo.FLAG_UPDATED_SYSTEM_APP) == 0

                    val icon = iconCache[pkg] ?: runCatching {
                        info.loadIcon(packageManager).toImageBitmap(ICON_SIZE_PX)
                    }.getOrNull()?.also { iconCache[pkg] = it }

                    InstalledAppItem(
                        packageName = pkg,
                        label = label,
                        icon = icon,
                        isLocked = lockedPackages.contains(pkg),
                        isSystemApp = isSystem
                    )
                }
                .distinctBy { it.packageName }
                .sortedWith(
                    compareByDescending<InstalledAppItem> { it.isLocked }
                        .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
                )
        }

    fun getAppLabel(packageName: String): String {
        return runCatching {
            val appInfo = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.getApplicationInfo(
                    packageName,
                    PackageManager.ApplicationInfoFlags.of(0)
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.getApplicationInfo(packageName, 0)
            }
            packageManager.getApplicationLabel(appInfo).toString()
        }.getOrDefault(packageName)
    }

    fun getAppIcon(packageName: String): ImageBitmap? {
        iconCache[packageName]?.let { return it }
        return runCatching {
            val drawable = packageManager.getApplicationIcon(packageName)
            drawable.toImageBitmap(LARGE_ICON_SIZE_PX).also { iconCache[packageName] = it }
        }.getOrNull()
    }

    private fun resolveExcludedPackages(): Set<String> {
        val homeIntent = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME)
        val homePackages = runCatching {
            val homes = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                packageManager.queryIntentActivities(
                    homeIntent,
                    PackageManager.ResolveInfoFlags.of(PackageManager.MATCH_DEFAULT_ONLY.toLong())
                )
            } else {
                @Suppress("DEPRECATION")
                packageManager.queryIntentActivities(homeIntent, PackageManager.MATCH_DEFAULT_ONLY)
            }
            homes.mapNotNull { it.activityInfo?.packageName }.toSet()
        }.getOrDefault(emptySet())

        return buildSet {
            add(selfPackageName)
            addAll(AppLockAccessibilityService.PROTECTED_SYSTEM_PACKAGES)
            addAll(homePackages)
        }
    }

    private fun Drawable.toImageBitmap(sizePx: Int): ImageBitmap {
        if (this is BitmapDrawable && bitmap != null && !bitmap.isRecycled) {
            return Bitmap.createScaledBitmap(bitmap, sizePx, sizePx, true).asImageBitmap()
        }
        val bitmap = Bitmap.createBitmap(sizePx, sizePx, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        setBounds(0, 0, canvas.width, canvas.height)
        draw(canvas)
        return bitmap.asImageBitmap()
    }

    companion object {
        private const val ICON_SIZE_PX = 128
        private const val LARGE_ICON_SIZE_PX = 192
    }
}
