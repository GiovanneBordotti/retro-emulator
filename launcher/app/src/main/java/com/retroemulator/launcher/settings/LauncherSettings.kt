package com.retroemulator.launcher.settings

import android.content.Context
import android.os.Environment
import android.view.InputDevice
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

data class RepairControlsResult(
    val success: Boolean,
    val summary: String
)

object LauncherSettings {

    private const val PREF_NAME = "retro_emulator_prefs"
    private const val KEY_BRIGHTNESS = "brightness_percent"
    private const val KEY_ASPECT = "aspect_mode"
    private const val KEY_SMOOTH = "bilinear_smooth"
    private const val KEY_FPS = "show_fps"
    private const val KEY_MENU_COMBO = "menu_combo"
    private const val KEY_QUIT_COMBO = "quit_combo"

    // Generic PS2 USB (DragonRise / Microntek VID 0x0079 = 121, PID 0x0006 = 6)
    private const val DRAGONRISE_VID = 121
    private const val DRAGONRISE_PID = 6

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
     * AND installs the pre-configured PS2 USB (0079:0006) autoconfig profile so controllers
     * work immediately without manual mapping in RetroArch.
     */
    fun syncRetroArchConfig(
        context: Context,
        retroArchPkg: String = "com.retroarch.ra32",
        prefs: LauncherPrefs = load(context),
        resetPlayer1Binds: Boolean = false
    ): File? {
        val sdcard = Environment.getExternalStorageDirectory()
        val realCfg = File(sdcard, "Android/data/$retroArchPkg/files/retroarch.cfg")
        if (!realCfg.exists() || !realCfg.canRead()) {
            return null
        }

        val existingLines = try {
            realCfg.readLines(Charsets.UTF_8)
        } catch (_: Exception) {
            return realCfg
        }

        val autoconfigDirFromCfg = extractCfgValue(existingLines, "joypad_autoconfig_dir")
        val redirectAutoconfigRoot = installPs2GamepadAutoconfig(retroArchPkg, autoconfigDirFromCfg)

        val overrides = buildOverridesMap(prefs)
        if (redirectAutoconfigRoot != null) {
            overrides["joypad_autoconfig_dir"] = redirectAutoconfigRoot.absolutePath
        }
        if (resetPlayer1Binds) {
            // Apply clean PS2 USB (188..199 + Hat) fallback binds for Port 1 as well
            overrides.putAll(buildPs2Player1Binds())
        }

        return try {
            val updatedKeys = HashSet<String>()
            val merged = ArrayList<String>(existingLines.size + overrides.size)

            for (line in existingLines) {
                val trimmed = line.trim()
                val eqIdx = trimmed.indexOf('=')
                if (eqIdx > 0 && !trimmed.startsWith("#")) {
                    val key = trimmed.substring(0, eqIdx).trim()
                    if (resetPlayer1Binds && key.startsWith("input_player1_") && !overrides.containsKey(key)) {
                        // Drop stale/broken manual player1 binds when user clicks Repair Controls
                        continue
                    }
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

    /**
     * One-click repair from SettingsActivity:
     * - Detects exact connected PS2 USB device name/VID/PID on Android
     * - Writes RetroArch autoconfig profile(s) into RetroArch's autoconfig/android/ folder
     * - Resets broken Port 1 manual binds in retroarch.cfg & re-enables mouse pointer clicks
     */
    fun repairRetroArchControls(
        context: Context,
        retroArchPkg: String = "com.retroarch.ra32"
    ): RepairControlsResult {
        val sdcard = Environment.getExternalStorageDirectory()
        val realCfg = File(sdcard, "Android/data/$retroArchPkg/files/retroarch.cfg")
        if (!realCfg.exists()) {
            return RepairControlsResult(
                false,
                "Abra o RetroArch 1 vez primeiro para criar o retroarch.cfg e tente novamente."
            )
        }

        val synced = syncRetroArchConfig(
            context = context,
            retroArchPkg = retroArchPkg,
            prefs = load(context),
            resetPlayer1Binds = true
        )
        val detected = findConnectedPs2Device()
        val devLabel = detected?.let { "${it.name.trim()} (${formatHex(it.vendorId)}:${formatHex(it.productId)})" }
            ?: "USB Joystick (0079:0006)"

        return if (synced != null) {
            RepairControlsResult(
                true,
                "Perfil PS2 USB aplicado ($devLabel), mouse no menu ativado e controles da Porta 1 reparados!"
            )
        } else {
            RepairControlsResult(false, "Não foi possível gravar em retroarch.cfg. Verifique a permissão de armazenamento.")
        }
    }

    /**
     * Installs PS2 USB (0079:0006) autoconfig profiles into RetroArch's autoconfig/android/ folder.
     * Returns an external autoconfig root to write into `joypad_autoconfig_dir` ONLY if the
     * existing configured autoconfig directory is private/unwritable (e.g. /data/user/0/...).
     */
    private fun installPs2GamepadAutoconfig(retroArchPkg: String, cfgAutoconfigDir: String?): File? {
        val sdcard = Environment.getExternalStorageDirectory()
        val externalPkgRoot = File(sdcard, "Android/data/$retroArchPkg/files/autoconfig")
        val legacyRoot = File(sdcard, "RetroArch/autoconfig")

        val configuredRoot = if (!cfgAutoconfigDir.isNullOrBlank() && !cfgAutoconfigDir.startsWith(":")) {
            File(cfgAutoconfigDir)
        } else {
            null
        }

        val candidateRoots = LinkedHashSet<File>()
        if (configuredRoot != null) {
            candidateRoots.add(configuredRoot)
        }
        candidateRoots.add(externalPkgRoot)
        candidateRoots.add(legacyRoot)

        // Always include the exact Windows-detected name + live Android InputDevice name if plugged in
        val detected = findConnectedPs2Device()
        val profiles = linkedMapOf(
            "USB_Joystick_0079_0006.cfg" to buildPs2AutoconfigText(
                deviceName = "USB Joystick          ",
                vid = DRAGONRISE_VID,
                pid = DRAGONRISE_PID
            ),
            "DragonRise_Generic_0079_0006.cfg" to buildPs2AutoconfigText(
                deviceName = "DragonRise Inc.   Generic   USB  Joystick  ",
                vid = DRAGONRISE_VID,
                pid = DRAGONRISE_PID
            )
        )

        if (detected != null) {
            val safeFile = "Detected_PS2_${formatHex(detected.vendorId)}_${formatHex(detected.productId)}.cfg"
            profiles[safeFile] = buildPs2AutoconfigText(
                deviceName = detected.name,
                vid = detected.vendorId,
                pid = detected.productId
            )
        }

        var wroteToConfiguredRoot = false
        var firstWritableFallbackRoot: File? = null

        for (root in candidateRoots) {
            val androidDir = File(root, "android")
            try {
                androidDir.mkdirs()
                if (!androidDir.isDirectory || !androidDir.canWrite()) continue
                for ((fileName, content) in profiles) {
                    File(androidDir, fileName).writeText(content, Charsets.UTF_8)
                }
                if (configuredRoot != null && root.absolutePath == configuredRoot.absolutePath) {
                    wroteToConfiguredRoot = true
                } else if (firstWritableFallbackRoot == null) {
                    firstWritableFallbackRoot = root
                }
            } catch (_: Exception) {
                // Ignore unwritable fallback paths
            }
        }

        return if (wroteToConfiguredRoot) null else firstWritableFallbackRoot
    }

    private fun findConnectedPs2Device(): InputDevice? {
        var fallbackGamepad: InputDevice? = null
        for (id in InputDevice.getDeviceIds()) {
            val dev = InputDevice.getDevice(id) ?: continue
            if (dev.isVirtual) continue
            if (dev.vendorId == DRAGONRISE_VID && dev.productId == DRAGONRISE_PID) {
                return dev
            }
            val src = dev.sources
            val isGamepad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (isGamepad && fallbackGamepad == null) {
                fallbackGamepad = dev
            }
        }
        return fallbackGamepad
    }

    private fun extractCfgValue(lines: List<String>, targetKey: String): String? {
        for (line in lines) {
            val trimmed = line.trim()
            val eqIdx = trimmed.indexOf('=')
            if (eqIdx > 0 && !trimmed.startsWith("#")) {
                val key = trimmed.substring(0, eqIdx).trim()
                if (key == targetKey) {
                    return trimmed.substring(eqIdx + 1).trim().trim('"')
                }
            }
        }
        return null
    }

    private fun buildPs2AutoconfigText(deviceName: String, vid: Int, pid: Int): String {
        return """
            input_driver = "android"
            input_device = "$deviceName"
            input_device_display_name = "Controle PS2 USB (${formatHex(vid)}:${formatHex(pid)})"
            input_vendor_id = "$vid"
            input_product_id = "$pid"
            input_x_btn = "188"
            input_a_btn = "189"
            input_b_btn = "190"
            input_y_btn = "191"
            input_l_btn = "192"
            input_r_btn = "193"
            input_l2_btn = "194"
            input_r2_btn = "195"
            input_select_btn = "196"
            input_start_btn = "197"
            input_l3_btn = "198"
            input_r3_btn = "199"
            input_up_btn = "h0up"
            input_down_btn = "h0down"
            input_left_btn = "h0left"
            input_right_btn = "h0right"
            input_l_x_plus_axis = "+0"
            input_l_x_minus_axis = "-0"
            input_l_y_plus_axis = "+1"
            input_l_y_minus_axis = "-1"
            input_r_x_plus_axis = "+2"
            input_r_x_minus_axis = "-2"
            input_r_y_plus_axis = "+3"
            input_r_y_minus_axis = "-3"
        """.trimIndent() + "\n"
    }

    private fun buildPs2Player1Binds(): Map<String, String> = linkedMapOf(
        "input_player1_joypad_index" to "0",
        "input_player1_x_btn" to "188",
        "input_player1_a_btn" to "189",
        "input_player1_b_btn" to "190",
        "input_player1_y_btn" to "191",
        "input_player1_l_btn" to "192",
        "input_player1_r_btn" to "193",
        "input_player1_l2_btn" to "194",
        "input_player1_r2_btn" to "195",
        "input_player1_select_btn" to "196",
        "input_player1_start_btn" to "197",
        "input_player1_l3_btn" to "198",
        "input_player1_r3_btn" to "199",
        "input_player1_up_btn" to "h0up",
        "input_player1_down_btn" to "h0down",
        "input_player1_left_btn" to "h0left",
        "input_player1_right_btn" to "h0right",
        "input_player1_l_x_plus_axis" to "+0",
        "input_player1_l_x_minus_axis" to "-0",
        "input_player1_l_y_plus_axis" to "+1",
        "input_player1_l_y_minus_axis" to "-1",
        "input_player1_r_x_plus_axis" to "+2",
        "input_player1_r_x_minus_axis" to "-2",
        "input_player1_r_y_plus_axis" to "+3",
        "input_player1_r_y_minus_axis" to "-3"
    )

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
        // Enable BOTH mouse & pointer clicks + allow ALL connected controllers/remotes to navigate menu
        map["menu_mouse_enable"] = "true"
        map["menu_pointer_enable"] = "true"
        map["all_users_control_menu"] = "true"
        // Ensure Android joypad driver + Left Analog acts as D-Pad (works with ANALOG LED on OR off!)
        map["input_joypad_driver"] = "android"
        map["input_autodetect_enable"] = "true"
        map["input_player1_analog_dpad_mode"] = "1"
        map["input_player2_analog_dpad_mode"] = "1"
        map["input_menu_toggle_gamepad_combo"] = prefs.menuCombo.raValue.toString()
        map["input_quit_gamepad_combo"] = prefs.quitCombo.raValue.toString()
        map["quit_press_twice"] = "false"
        map["fps_show"] = if (prefs.showFps) "true" else "false"
        return map
    }

    private fun formatHex(value: Int): String = String.format("%04x", value and 0xFFFF)
}
