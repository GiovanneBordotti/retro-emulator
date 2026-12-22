package com.retroemulator.launcher.settings

import android.content.Context
import android.os.Environment
import java.io.File

enum class AspectMode(val id: String, val label: String, val raIndex: Int, val integerScale: Boolean) {
    CLASSIC_4_3("4_3", "4:3 Clássico (Original)", 0, false),
    WIDE_16_9("16_9", "16:9 Tela Cheia", 1, false),
    CORE_AUTO("auto", "Automático do Console", 22, false),
    PIXEL_PERFECT("pixel", "Pixel Perfect (Nítido)", 0, true);

    companion object {
        fun fromId(id: String?): AspectMode = values().firstOrNull { it.id == id } ?: CLASSIC_4_3
    }
}

enum class GamepadCombo(val raValue: Int, val label: String) {
    START_SELECT(4, "Start + Select"),
    L1_R1_START_SELECT(3, "L1 + R1 + Start + Select"),
    L3_R3(2, "L3 + R3 (Analógicos)"),
    HOLD_START(7, "Segurar Start (2s)"),
    DOWN_L1_R1_Y(1, "Baixo + L1 + R1 + Y"),
    DISABLED(0, "Desativado (usar Menu)");

    companion object {
        fun fromRaValue(value: Int, fallback: GamepadCombo): GamepadCombo {
            return values().firstOrNull { it.raValue == value } ?: fallback
        }
    }
}

data class LauncherPrefs(
    val brightnessPercent: Int = 100,
    val aspectMode: AspectMode = AspectMode.CLASSIC_4_3,
    val bilinearSmooth: Boolean = false,
    val showFps: Boolean = false,
    val menuCombo: GamepadCombo = GamepadCombo.START_SELECT,
    val quitCombo: GamepadCombo = GamepadCombo.L1_R1_START_SELECT
)

object LauncherSettings {

    private const val PREF_NAME = "retro_emulator_prefs"
    private const val KEY_BRIGHTNESS = "brightness_percent"
    private const val KEY_ASPECT = "aspect_mode"
    private const val KEY_SMOOTH = "bilinear_smooth"
    private const val KEY_FPS = "show_fps"
    private const val KEY_MENU_COMBO = "menu_combo"
    private const val KEY_QUIT_COMBO = "quit_combo"

    val MENU_COMBO_OPTIONS = listOf(
        GamepadCombo.START_SELECT,
        GamepadCombo.HOLD_START,
        GamepadCombo.L3_R3,
        GamepadCombo.DOWN_L1_R1_Y
    )

    val QUIT_COMBO_OPTIONS = listOf(
        GamepadCombo.L1_R1_START_SELECT,
        GamepadCombo.L3_R3,
        GamepadCombo.HOLD_START,
        GamepadCombo.START_SELECT,
        GamepadCombo.DISABLED
    )

    fun load(context: Context): LauncherPrefs {
        val sp = context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        return LauncherPrefs(
            brightnessPercent = sp.getInt(KEY_BRIGHTNESS, 100).coerceIn(20, 100),
            aspectMode = AspectMode.fromId(sp.getString(KEY_ASPECT, AspectMode.CLASSIC_4_3.id)),
            bilinearSmooth = sp.getBoolean(KEY_SMOOTH, false),
            showFps = sp.getBoolean(KEY_FPS, false),
            menuCombo = GamepadCombo.fromRaValue(
                sp.getInt(KEY_MENU_COMBO, GamepadCombo.START_SELECT.raValue),
                GamepadCombo.START_SELECT
            ),
            quitCombo = GamepadCombo.fromRaValue(
                sp.getInt(KEY_QUIT_COMBO, GamepadCombo.L1_R1_START_SELECT.raValue),
                GamepadCombo.L1_R1_START_SELECT
            )
        )
    }

    fun save(context: Context, prefs: LauncherPrefs) {
        context.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_BRIGHTNESS, prefs.brightnessPercent.coerceIn(20, 100))
            .putString(KEY_ASPECT, prefs.aspectMode.id)
            .putBoolean(KEY_SMOOTH, prefs.bilinearSmooth)
            .putBoolean(KEY_FPS, prefs.showFps)
            .putInt(KEY_MENU_COMBO, prefs.menuCombo.raValue)
            .putInt(KEY_QUIT_COMBO, prefs.quitCombo.raValue)
            .apply()
        syncRetroArchConfig(context, prefs)
    }

    fun resetDefaults(context: Context): LauncherPrefs {
        val defaults = LauncherPrefs()
        save(context, defaults)
        return defaults
    }

    /**
     * Generates a clean RetroArch 32-bit config tuned for Meoflix FLIXTER (Mali-450 GL ES 2.0 + 1 GB RAM)
     * with the user's chosen aspect ratio, smooth filter, FPS overlay, Quick Menu combo, and Quit combo.
     */
    fun syncRetroArchConfig(context: Context, prefs: LauncherPrefs = load(context)): File? {
        val cfgContent = buildRetroArchConfigText(prefs)

        val candidates = listOfNotNull(
            File(Environment.getExternalStorageDirectory(), "RetroEmulator/retroarch-runtime.cfg"),
            context.getExternalFilesDir(null)?.let { File(it, "retroarch-runtime.cfg") }
        )

        for (target in candidates) {
            try {
                target.parentFile?.mkdirs()
                target.writeText(cfgContent, Charsets.UTF_8)
                if (target.exists() && target.canRead()) {
                    return target
                }
            } catch (_: Exception) {
                // Fallback to next candidate
            }
        }
        return null
    }

    fun buildRetroArchConfigText(prefs: LauncherPrefs): String {
        val smoothStr = if (prefs.bilinearSmooth) "true" else "false"
        val intScaleStr = if (prefs.aspectMode.integerScale) "true" else "false"
        val fpsStr = if (prefs.showFps) "true" else "false"

        return """
            # Gerado automaticamente pelo Retro Emulator — Meoflix FLIXTER
            # Hardware alvo: Android 7.0 | armeabi-v7a | Mali-450 (GL ES 2.0) | 1 GB RAM

            video_driver = "gl"
            video_threaded = "true"
            video_vsync = "true"
            video_hard_sync = "false"
            video_shader_enable = "false"
            video_smooth = "$smoothStr"
            video_scale_integer = "$intScaleStr"
            aspect_ratio_index = "${prefs.aspectMode.raIndex}"
            video_crop_overscan = "true"
            video_fullscreen = "true"
            video_max_swapchain_images = "3"
            video_frame_delay = "0"
            video_font_enable = "true"

            audio_driver = "opensl"
            audio_enable = "true"
            audio_sync = "true"
            audio_latency = "64"
            audio_out_rate = "44100"
            audio_resampler = "nearest"

            rewind_enable = "false"
            run_ahead_enabled = "false"
            cheevos_enable = "false"
            discord_allow = "false"
            network_cmd_enable = "false"
            pause_nonactive = "true"

            menu_driver = "ozone"
            menu_show_advanced_settings = "true"
            input_overlay_enable = "false"
            input_overlay_hide_in_menu = "true"
            menu_pause_libretro = "true"
            menu_mouse_enable = "true"
            menu_pointer_enable = "false"

            input_autodetect_enable = "true"
            input_max_users = "2"
            input_menu_toggle_gamepad_combo = "${prefs.menuCombo.raValue}"
            input_quit_gamepad_combo = "${prefs.quitCombo.raValue}"
            quit_press_twice = "false"

            core_updater_buildbot_cores_url = "https://buildbot.libretro.com/nightly/android/latest/armeabi-v7a/"
            core_updater_auto_extract_archive = "true"

            fps_show = "$fpsStr"
            memory_show = "false"
        """.trimIndent() + "\n"
    }
}
