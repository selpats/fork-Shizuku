package moe.shizuku.manager.utils

import android.app.UiModeManager
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemProperties
import android.provider.Settings
import moe.shizuku.manager.ShizukuApplication
import moe.shizuku.manager.ShizukuSettings
import com.topjohnwu.superuser.Shell

private val appContext = ShizukuApplication.appContext

object EnvironmentUtils {

    @JvmStatic
    fun isWatch(): Boolean {
        return (appContext.getSystemService(UiModeManager::class.java).currentModeType
                == Configuration.UI_MODE_TYPE_WATCH)
    }

    @JvmStatic
    fun isTelevision(): Boolean {
        return (appContext.getSystemService(UiModeManager::class.java).currentModeType
                == Configuration.UI_MODE_TYPE_TELEVISION ||
                appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_LEANBACK))
    }

    fun isTlsSupported(): Boolean {
        return if (isTelevision())
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
            else Build.VERSION.SDK_INT >= Build.VERSION_CODES.R
    }

    fun isWifiRequired(): Boolean {
        return (getAdbTcpPort() <= 0 || !ShizukuSettings.getTcpMode())
    }

    fun isRooted(): Boolean {
        return Shell.getShell().isRoot
    }

    fun getAdbTcpPort(): Int {
        var port = SystemProperties.getInt("service.adb.tcp.port", -1)
        if (port == -1) port = SystemProperties.getInt("persist.adb.tcp.port", -1)
        if (port == -1 && isTelevision() && !isTlsSupported()) port = ShizukuSettings.getTcpPort()
        return port
    }

    fun isWifiConnected(): Boolean {
        val cm = appContext.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val network = cm.activeNetwork ?: return false
        val capabilities = cm.getNetworkCapabilities(network) ?: return false
        return capabilities.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)
    }

    /**
     * Starting with Android 17 (API 37), the framework returns a redacted value ("0") for
     * [Settings.Global.ADB_ENABLED] and [Settings.Global.DEVELOPMENT_SETTINGS_ENABLED] to
     * third-party apps (`@Readable(redactedValue = "0")`), so these settings can no longer
     * be trusted to tell whether USB debugging / developer options are on.
     */
    fun isAdbSettingsRedacted(): Boolean = Build.VERSION.SDK_INT >= 37

    /**
     * Whether ADB (USB or wireless debugging) is enabled.
     *
     * On Android 17+ the settings value is redacted, so fall back to other signals and
     * assume it's enabled when we can't tell: the following connection attempt will
     * report a real error if it isn't.
     */
    fun isAdbEnabled(context: Context): Boolean {
        val cr = context.contentResolver
        if (Settings.Global.getInt(cr, Settings.Global.ADB_ENABLED, 0) != 0) return true
        if (!isAdbSettingsRedacted()) return false

        if (Settings.Global.getInt(cr, "adb_wifi_enabled", 0) != 0) return true
        return when (runCatching { SystemProperties.get("init.svc.adbd", "") }.getOrDefault("")) {
            "running" -> true
            "stopped" -> false
            else -> true
        }
    }

    /**
     * Whether developer options are enabled. Assumed enabled on Android 17+, where the
     * settings value is redacted for third-party apps.
     */
    fun isDeveloperOptionsEnabled(context: Context): Boolean {
        return runCatching {
            Settings.Global.getInt(context.contentResolver, Settings.Global.DEVELOPMENT_SETTINGS_ENABLED, 0) != 0
        }.getOrDefault(true) || isAdbSettingsRedacted()
    }
}
