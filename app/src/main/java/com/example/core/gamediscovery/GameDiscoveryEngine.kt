package com.example.core.gamediscovery

import android.content.Context
import android.content.Intent
import android.content.pm.ApplicationInfo
import android.content.pm.PackageManager
import android.graphics.drawable.Drawable
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DiscoveredApp(
    val packageName: String,
    val displayName: String,
    val isLikelyGame: Boolean,
    val isInstalled: Boolean
)

class GameDiscoveryEngine(private val context: Context) {

    private val pm: PackageManager = context.packageManager

    fun isPackageInstalled(packageName: String): Boolean {
        return try {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                pm.getPackageInfo(packageName, PackageManager.PackageInfoFlags.of(0))
            } else {
                @Suppress("DEPRECATION")
                pm.getPackageInfo(packageName, 0)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    fun loadAppIcon(packageName: String): Drawable? {
        return try {
            pm.getApplicationIcon(packageName)
        } catch (_: Exception) {
            null
        }
    }

    fun launchGame(packageName: String): Boolean {
        val intent = pm.getLaunchIntentForPackage(packageName) ?: return false
        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }

    suspend fun scanLaunchableApps(): List<DiscoveredApp> = withContext(Dispatchers.IO) {
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val resolveInfos = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.queryIntentActivities(mainIntent, PackageManager.ResolveInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.queryIntentActivities(mainIntent, 0)
        }
        resolveInfos
            .mapNotNull { info ->
                val appInfo = info.activityInfo?.applicationInfo ?: return@mapNotNull null
                val pkg = appInfo.packageName ?: return@mapNotNull null
                if (pkg == context.packageName) return@mapNotNull null
                val label = info.loadLabel(pm)?.toString()?.takeIf { it.isNotBlank() } ?: pkg
                val isGame = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    appInfo.category == ApplicationInfo.CATEGORY_GAME
                } else {
                    @Suppress("DEPRECATION")
                    (appInfo.flags and ApplicationInfo.FLAG_IS_GAME) != 0
                }
                DiscoveredApp(
                    packageName = pkg,
                    displayName = label,
                    isLikelyGame = isGame || pkg in TARGET_PACKAGES,
                    isInstalled = true
                )
            }
            .distinctBy { it.packageName }
            .sortedWith(compareByDescending<DiscoveredApp> { it.isLikelyGame }.thenBy { it.displayName })
    }

    companion object {
        const val PKG_EFOOTBALL = "jp.konami.pesam"
        const val PKG_CODM_GLOBAL = "com.activision.callofduty.shooter"
        const val PKG_CODM_GARENA = "com.garena.game.codm"
        val TARGET_PACKAGES = setOf(PKG_EFOOTBALL, PKG_CODM_GLOBAL, PKG_CODM_GARENA)
    }
}
