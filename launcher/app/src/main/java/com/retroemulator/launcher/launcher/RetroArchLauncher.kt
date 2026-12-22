package com.retroemulator.launcher.launcher

import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Environment
import android.provider.Settings
import com.retroemulator.launcher.model.GameEntry
import com.retroemulator.launcher.settings.LauncherSettings
import java.io.File

data class LaunchResult(
    val success: Boolean,
    val message: String? = null
)

object RetroArchLauncher {

    // Prefer 32-bit RetroArch (ra32) for Meoflix FLIXTER (armeabi-v7a)
    private val CANDIDATE_PACKAGES = listOf(
        "com.retroarch.ra32",
        "com.retroarch",
        "com.retroarch.aarch64"
    )

    private const val RETRO_ACTIVITY = "com.retroarch.browser.retroactivity.RetroActivityFuture"

    fun detectInstalledPackage(context: Context): String? {
        val pm = context.packageManager
        for (pkg in CANDIDATE_PACKAGES) {
            try {
                pm.getPackageInfo(pkg, 0)
                return pkg
            } catch (_: PackageManager.NameNotFoundException) {
                // Try next candidate
            }
        }
        return null
    }

    fun openRetroArch(context: Context): LaunchResult {
        val pkg = detectInstalledPackage(context)
            ?: return LaunchResult(false, "RetroArch 32-bit não encontrado. Instale o RetroArch_ra32.apk.")

        val launchIntent = context.packageManager.getLaunchIntentForPackage(pkg)
            ?: return LaunchResult(false, "Não foi possível abrir o RetroArch ($pkg).")

        launchIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        return try {
            context.startActivity(launchIntent)
            LaunchResult(true)
        } catch (e: Exception) {
            LaunchResult(false, "Erro ao abrir RetroArch: ${e.localizedMessage}")
        }
    }

    fun launchGame(context: Context, game: GameEntry): LaunchResult {
        if (!game.romFile.exists()) {
            return LaunchResult(false, "Arquivo da ROM não encontrado. Verifique o pendrive USB.")
        }

        val pkg = detectInstalledPackage(context)
            ?: return LaunchResult(false, "RetroArch 32-bit não instalado. Instale o RetroArch_ra32.apk.")

        val appInfo = try {
            context.packageManager.getApplicationInfo(pkg, 0)
        } catch (e: Exception) {
            return LaunchResult(false, "Erro ao consultar RetroArch: ${e.localizedMessage}")
        }

        val sdcardPath = Environment.getExternalStorageDirectory().absolutePath
        val dataDir = "/data/data/$pkg"
        val externalFilesDir = "$sdcardPath/Android/data/$pkg/files"
        val corePath = "$dataDir/cores/${game.system.coreFile}"
        val configFile = resolveConfigFile(context, game, externalFilesDir)
        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: "com.android.inputmethod.latin/.LatinIME"

        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, RETRO_ACTIVITY)
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED)
            putExtra("ROM", game.romFile.absolutePath)
            putExtra("LIBRETRO", corePath)
            putExtra("CONFIGFILE", configFile)
            putExtra("DATADIR", dataDir)
            putExtra("APK", appInfo.sourceDir)
            putExtra("SDCARD", sdcardPath)
            putExtra("EXTERNAL", externalFilesDir)
            putExtra("IME", defaultIme)
            putExtra("REFRESH", 60.0)
        }

        return try {
            context.startActivity(intent)
            LaunchResult(true)
        } catch (e: Exception) {
            LaunchResult(
                false,
                "Falha ao iniciar ${game.system.coreDisplayName}: ${e.localizedMessage}"
            )
        }
    }

    private fun resolveConfigFile(context: Context, game: GameEntry, externalFilesDir: String): String {
        // 1. Always sync runtime config from LauncherSettings (aspect ratio, quick menu combo, quit combo, FPS)
        val runtimeCfg = LauncherSettings.syncRetroArchConfig(context)
        if (runtimeCfg != null && runtimeCfg.exists() && runtimeCfg.canRead()) {
            return runtimeCfg.absolutePath
        }
        // 2. Fallback to USB custom config if storage write is unavailable
        val romRoot = game.romFile.parentFile?.parentFile
        val usbCustomCfg = romRoot?.let { File(it, "config/retroarch-meoflix-s905w.cfg") }
        if (usbCustomCfg != null && usbCustomCfg.exists() && usbCustomCfg.canRead()) {
            return usbCustomCfg.absolutePath
        }
        return "$externalFilesDir/retroarch.cfg"
    }
}
