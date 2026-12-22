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
        syncRetroArchConfig(context, "com.retroarch.ra32", prefs)
    }

    fun resetDefaults(context: Context): LauncherPrefs {
        val defaults = LauncherPrefs()
        save(context, defaults)
        return defaults
    }

    /**
     * Safely merges our Mali-450 / user settings directly INTO RetroArch's real retroarch.cfg
     * so we NEVER wipe out RetroArch's internal libretro_directory, assets_directory,
     * joypad_autoconfig_dir, or system_directory (which causes black-screen freezes on launch).
     */
    fun syncRetroArchConfig(
        context: Context,
        retroArchPkg: String = "com.retroarch.ra32",
        prefs: LauncherPrefs = load(context)
    ): File? {
        val sdcard = Environment.getExternalStorageDirectory()
        val realCfg = File(sdcard, "Android/data/$retroArchPkg/files/retroarch.cfg")
        if (!realCfg.exists() || !realCfg.canRead()) {
            return null
        }

        val overrides = buildOverridesMap(prefs)
        return try {
            val existingLines = realCfg.readLines(Charsets.UTF_8)
            val updatedKeys = HashSet<String>()
            val merged = ArrayList<String>(existingLines.size + overrides.size)

            for (line in existingLines) {
                val trimmed = line.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0 && !trimmed.startsWith("#")) {
                    val key = trimmed.substring(0, eqIdx).trim()
                    val newVal = overrides[key]
                    if (newVal != null) {
                        merged.add("$key = \"$newVal\"")
                        updatedKeys.add(key)
                        continue
                    }
                }
                merged.add(line)
            }

            for ((key, value) in overrides) {
                if (!updatedKeys.contains(key)) {
                    merged.add("$key = \"$value\"")
                }
            }

            realCfg.writeText(merged.joinToString("\n") + "\n", Charsets.UTF_8)
            realCfg
        } catch (_: Exception) {
            realCfg
        }
    }

    private fun buildOverridesMap(prefs: LauncherPrefs): LinkedHashMap<String, String> {
        val map = LinkedHashMap<String, String>()
        // Mali-450 (OpenGL ES 2.0): use gl and keep threaded video off to avoid EGL freeze on external intents
        map["video_driver"] = "gl"
        map["video_threaded"] = "false"
        map["video_shader_enable"] = "false"
        map["video_hard_sync"] = "false"
        map["video_smooth"] = if (prefs.bilinearSmooth) "true" else "false"
        map["video_scale_integer"] = if (prefs.aspectMode.integerScale) "true" else "false"
        map["aspect_ratio_index"] = prefs.aspectMode.raIndex.toString()
        map["audio_driver"] = "opensl"
        map["audio_latency"] = "64"
        map["rewind_enable"] = "false"
        map["run_ahead_enabled"] = "false"
        map["input_overlay_enable"] = "false"
        map["input_overlay_hide_in_menu"] = "true"
        map["input_autodetect_enable"] = "true"
        map["input_menu_toggle_gamepad_combo"] = prefs.menuCombo.raValue.toString()
        map["input_quit_gamepad_combo"] = prefs.quitCombo.raValue.toString()
        map["quit_press_twice"] = "false"
        map["fps_show"] = if (prefs.showFps) "true" else "false"
        return map
    }
}
