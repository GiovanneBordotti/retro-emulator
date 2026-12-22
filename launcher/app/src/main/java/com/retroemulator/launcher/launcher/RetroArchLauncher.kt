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

        // Check that RetroArch has been opened at least once so its base retroarch.cfg & directories exist
        val baseCfg = File(externalFilesDir, "retroarch.cfg")
        if (!baseCfg.exists()) {
            return LaunchResult(
                false,
                "Abra o RetroArch 1 vez primeiro (botão RETROARCH), aceite as permissões e baixe o núcleo ${game.system.coreDisplayName}!"
            )
        }

        // Safely merge our user settings into RetroArch's real retroarch.cfg (preserving all internal paths)
        val mergedCfg = LauncherSettings.syncRetroArchConfig(context, pkg)
        val configFile = mergedCfg?.absolutePath ?: baseCfg.absolutePath

        val defaultIme = Settings.Secure.getString(
            context.contentResolver,
            Settings.Secure.DEFAULT_INPUT_METHOD
        ) ?: "com.android.inputmethod.latin/.LatinIME"

        val intent = Intent(Intent.ACTION_MAIN).apply {
            component = ComponentName(pkg, RETRO_ACTIVITY)
            addCategory(Intent.CATEGORY_LAUNCHER)
            addFlags(
                Intent.FLAG_ACTIVITY_NEW_TASK or
                    Intent.FLAG_ACTIVITY_CLEAR_TOP or
                    Intent.FLAG_ACTIVITY_CLEAR_TASK
            )
            putExtra("ROM", game.romFile.absolutePath)
            putExtra("LIBRETRO", corePath)
            putExtra("CONFIGFILE", configFile)
            putExtra("DATADIR", dataDir)
            putExtra("APK", appInfo.sourceDir)
            putExtra("SDCARD", sdcardPath)
            putExtra("EXTERNAL", externalFilesDir)
            putExtra("IME", defaultIme)
            putExtra("REFRESH", "60")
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
}
