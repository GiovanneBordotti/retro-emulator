package com.retroemulator.launcher

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Bundle
import android.provider.Settings
import android.view.InputDevice
import android.view.KeyEvent
import android.view.MotionEvent
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import com.retroemulator.launcher.launcher.RetroArchLauncher
import com.retroemulator.launcher.settings.AspectMode
import com.retroemulator.launcher.settings.GamepadCombo
import com.retroemulator.launcher.settings.LauncherPrefs
import com.retroemulator.launcher.settings.LauncherSettings

class SettingsActivity : Activity() {

    private lateinit var audioManager: AudioManager
    private lateinit var prefs: LauncherPrefs

    private lateinit var rowVolume: LinearLayout
    private lateinit var rowBrightness: LinearLayout
    private lateinit var rowAspect: LinearLayout
    private lateinit var rowSmooth: LinearLayout
    private lateinit var rowFps: LinearLayout
    private lateinit var rowMenuCombo: LinearLayout
    private lateinit var rowQuitCombo: LinearLayout

    private lateinit var txtVolumeValue: TextView
    private lateinit var txtBrightnessValue: TextView
    private lateinit var txtAspectValue: TextView
    private lateinit var txtSmoothValue: TextView
    private lateinit var txtFpsValue: TextView
    private lateinit var txtMenuComboValue: TextView
    private lateinit var txtQuitComboValue: TextView
    private lateinit var txtControllersFound: TextView
    private lateinit var txtLastButton: TextView
    private lateinit var txtComboSummary: TextView

    private lateinit var btnSettingsBack: Button
    private lateinit var btnRepairPs2Controls: Button
    private lateinit var btnMapRetroArch: Button
    private lateinit var btnSetHomeLauncher: Button
    private lateinit var btnResetDefaults: Button

    private var lastMotionDir = 0
    private var lastMotionMs = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_settings)

        audioManager = getSystemService(Context.AUDIO_SERVICE) as AudioManager
        prefs = LauncherSettings.load(this)

        bindViews()
        bindInteractions()
        applyWindowBrightness(prefs.brightnessPercent)
        refreshUi()
        rowVolume.requestFocus()
    }

    override fun onResume() {
        super.onResume()
        refreshConnectedControllers()
        refreshVolumeText()
    }

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and InputDevice.SOURCE_CLASS_JOYSTICK) != 0 &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val dx = if (kotlin.math.abs(hatX) > 0.5f) hatX else event.getAxisValue(MotionEvent.AXIS_X)
            val dy = if (kotlin.math.abs(hatY) > 0.5f) hatY else event.getAxisValue(MotionEvent.AXIS_Y)

            val dir = when {
                dx < -0.5f -> 1
                dx > 0.5f -> 2
                dy < -0.5f -> 3
                dy > 0.5f -> 4
                else -> 0
            }
            val now = android.os.SystemClock.uptimeMillis()
            if (dir == 0) {
                lastMotionDir = 0
                return super.onGenericMotionEvent(event)
            }
            if (dir == lastMotionDir && (now - lastMotionMs) < 180L) return true
            lastMotionDir = dir
            lastMotionMs = now

            val devName = event.device?.name?.trim() ?: "Gamepad"
            txtLastButton.text = "Eixo detectado: ${when (dir) { 1 -> "ESQUERDA"; 2 -> "DIREITA"; 3 -> "CIMA"; else -> "BAIXO" }}\nDispositivo: $devName"

            when (dir) {
                1 -> adjustFocusedSetting(-1)
                2 -> adjustFocusedSetting(+1)
                3 -> currentFocus?.focusSearch(View.FOCUS_UP)?.requestFocus()
                4 -> currentFocus?.focusSearch(View.FOCUS_DOWN)?.requestFocus()
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            val dev = event.device
            val deviceName = dev?.let {
                "${it.name.trim()} [${String.format("%04x:%04x", it.vendorId and 0xFFFF, it.productId and 0xFFFF)}]"
            } ?: "Teclado / Controle"
            val keyName = KeyEvent.keyCodeToString(event.keyCode).removePrefix("KEYCODE_")
            txtLastButton.text = "Último comando: $keyName (código ${event.keyCode})\nDispositivo: $deviceName"

            when (event.keyCode) {
                KeyEvent.KEYCODE_DPAD_LEFT -> {
                    if (adjustFocusedSetting(-1)) return true
                }
                KeyEvent.KEYCODE_DPAD_RIGHT -> {
                    if (adjustFocusedSetting(+1)) return true
                }
                KeyEvent.KEYCODE_BUTTON_2 -> {
                    // Generic PS2 Circle (189): confirm / click focused item
                    currentFocus?.performClick()
                    return true
                }
                KeyEvent.KEYCODE_BUTTON_B,
                KeyEvent.KEYCODE_BUTTON_3,
                KeyEvent.KEYCODE_ESCAPE -> {
                    finish()
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun bindViews() {
        rowVolume = findViewById(R.id.rowVolume)
        rowBrightness = findViewById(R.id.rowBrightness)
        rowAspect = findViewById(R.id.rowAspect)
        rowSmooth = findViewById(R.id.rowSmooth)
        rowFps = findViewById(R.id.rowFps)
        rowMenuCombo = findViewById(R.id.rowMenuCombo)
        rowQuitCombo = findViewById(R.id.rowQuitCombo)

        txtVolumeValue = findViewById(R.id.txtVolumeValue)
        txtBrightnessValue = findViewById(R.id.txtBrightnessValue)
        txtAspectValue = findViewById(R.id.txtAspectValue)
        txtSmoothValue = findViewById(R.id.txtSmoothValue)
        txtFpsValue = findViewById(R.id.txtFpsValue)
        txtMenuComboValue = findViewById(R.id.txtMenuComboValue)
        txtQuitComboValue = findViewById(R.id.txtQuitComboValue)
        txtControllersFound = findViewById(R.id.txtControllersFound)
        txtLastButton = findViewById(R.id.txtLastButton)
        txtComboSummary = findViewById(R.id.txtComboSummary)

        btnSettingsBack = findViewById(R.id.btnSettingsBack)
        btnRepairPs2Controls = findViewById(R.id.btnRepairPs2Controls)
        btnMapRetroArch = findViewById(R.id.btnMapRetroArch)
        btnSetHomeLauncher = findViewById(R.id.btnSetHomeLauncher)
        btnResetDefaults = findViewById(R.id.btnResetDefaults)
    }

    private fun bindInteractions() {
        rowVolume.setOnClickListener { stepVolume(+1) }
        rowBrightness.setOnClickListener { stepBrightness(+10) }
        rowAspect.setOnClickListener { cycleAspect(+1) }
        rowSmooth.setOnClickListener { toggleSmooth() }
        rowFps.setOnClickListener { toggleFps() }
        rowMenuCombo.setOnClickListener { cycleMenuCombo(+1) }
        rowQuitCombo.setOnClickListener { cycleQuitCombo(+1) }

        btnSettingsBack.setOnClickListener { finish() }

        btnRepairPs2Controls.setOnClickListener {
            val pkg = RetroArchLauncher.detectInstalledPackage(this) ?: "com.retroarch.ra32"
            val result = LauncherSettings.repairRetroArchControls(this, pkg)
            Toast.makeText(this, result.summary, Toast.LENGTH_LONG).show()
            refreshConnectedControllers()
        }

        btnMapRetroArch.setOnClickListener {
            val result = RetroArchLauncher.openRetroArch(this)
            if (!result.success) {
                Toast.makeText(this, result.message, Toast.LENGTH_LONG).show()
            } else {
                Toast.makeText(
                    this,
                    "No RetroArch: Configurações → Entrada → Controles Porta 1",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        btnSetHomeLauncher.setOnClickListener {
            val opened = tryStartIntent(Intent(Settings.ACTION_HOME_SETTINGS)) ||
                tryStartIntent(Intent(Settings.ACTION_SETTINGS))
            if (!opened) {
                Toast.makeText(
                    this,
                    "Use o Activity Launcher para abrir Configurações → App de início.",
                    Toast.LENGTH_LONG
                ).show()
            }
        }

        btnResetDefaults.setOnClickListener {
            prefs = LauncherSettings.resetDefaults(this)
            applyWindowBrightness(prefs.brightnessPercent)
            refreshUi()
            Toast.makeText(this, "Padrões Meoflix restaurados!", Toast.LENGTH_SHORT).show()
        }
    }

    private fun adjustFocusedSetting(delta: Int): Boolean {
        return when (currentFocus?.id) {
            R.id.rowVolume -> {
                stepVolume(delta)
                true
            }
            R.id.rowBrightness -> {
                stepBrightness(delta * 10)
                true
            }
            R.id.rowAspect -> {
                cycleAspect(delta)
                true
            }
            R.id.rowSmooth -> {
                toggleSmooth()
                true
            }
            R.id.rowFps -> {
                toggleFps()
                true
            }
            R.id.rowMenuCombo -> {
                cycleMenuCombo(delta)
                true
            }
            R.id.rowQuitCombo -> {
                cycleQuitCombo(delta)
                true
            }
            else -> false
        }
    }

    private fun stepVolume(delta: Int) {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val next = (current + delta).coerceIn(0, maxVol)
        audioManager.setStreamVolume(AudioManager.STREAM_MUSIC, next, 0)
        refreshVolumeText()
    }

    private fun stepBrightness(deltaPercent: Int) {
        val next = (prefs.brightnessPercent + deltaPercent).coerceIn(20, 100)
        prefs = prefs.copy(brightnessPercent = next)
        LauncherSettings.save(this, prefs)
        applyWindowBrightness(next)
        refreshUi()
    }

    private fun cycleAspect(delta: Int) {
        val all = AspectMode.values()
        val idx = (all.indexOf(prefs.aspectMode) + delta + all.size) % all.size
        prefs = prefs.copy(aspectMode = all[idx])
        LauncherSettings.save(this, prefs)
        refreshUi()
    }

    private fun toggleSmooth() {
        prefs = prefs.copy(bilinearSmooth = !prefs.bilinearSmooth)
        LauncherSettings.save(this, prefs)
        refreshUi()
    }

    private fun toggleFps() {
        prefs = prefs.copy(showFps = !prefs.showFps)
        LauncherSettings.save(this, prefs)
        refreshUi()
    }

    private fun cycleMenuCombo(delta: Int) {
        val opts = LauncherSettings.MENU_COMBO_OPTIONS
        val currentIdx = opts.indexOf(prefs.menuCombo).coerceAtLeast(0)
        val next = opts[(currentIdx + delta + opts.size) % opts.size]
        var nextQuit = prefs.quitCombo
        // Avoid accidental conflict where Quick Menu and Quit share the exact same combo
        if (nextQuit == next && nextQuit != GamepadCombo.DISABLED) {
            nextQuit = GamepadCombo.L1_R1_START_SELECT
        }
        prefs = prefs.copy(menuCombo = next, quitCombo = nextQuit)
        LauncherSettings.save(this, prefs)
        refreshUi()
    }

    private fun cycleQuitCombo(delta: Int) {
        val opts = LauncherSettings.QUIT_COMBO_OPTIONS
        val currentIdx = opts.indexOf(prefs.quitCombo).coerceAtLeast(0)
        var next = opts[(currentIdx + delta + opts.size) % opts.size]
        if (next == prefs.menuCombo && next != GamepadCombo.DISABLED) {
            val skipIdx = (opts.indexOf(next) + delta + opts.size) % opts.size
            next = opts[skipIdx]
        }
        prefs = prefs.copy(quitCombo = next)
        LauncherSettings.save(this, prefs)
        refreshUi()
    }

    private fun applyWindowBrightness(percent: Int) {
        val lp = window.attributes
        lp.screenBrightness = (percent / 100f).coerceIn(0.2f, 1.0f)
        window.attributes = lp
    }

    private fun refreshUi() {
        refreshVolumeText()
        txtBrightnessValue.text = "◀  ${prefs.brightnessPercent}%  ▶"
        txtAspectValue.text = "◀  ${prefs.aspectMode.label}  ▶"
        txtSmoothValue.text = if (prefs.bilinearSmooth) "◀  Suavizado (Bilinear)  ▶" else "◀  Nítido (Pixel Art)  ▶"
        txtFpsValue.text = if (prefs.showFps) "◀  Ativado  ▶" else "◀  Desativado  ▶"
        txtMenuComboValue.text = "◀  ${prefs.menuCombo.label}  ▶"
        txtQuitComboValue.text = "◀  ${prefs.quitCombo.label}  ▶"

        txtComboSummary.text =
            "Durante o jogo no RetroArch:\n" +
                "• Menu Preliminar (Pausa / Save State / Load State / Trocar Botões): ${prefs.menuCombo.label}\n" +
                "• Sair direto e voltar ao Launcher: ${prefs.quitCombo.label}\n" +
                "• Brilho HDMI da TV também pode ser ajustado no controle remoto da TV."

        refreshConnectedControllers()
    }

    private fun refreshVolumeText() {
        val maxVol = audioManager.getStreamMaxVolume(AudioManager.STREAM_MUSIC).coerceAtLeast(1)
        val current = audioManager.getStreamVolume(AudioManager.STREAM_MUSIC)
        val pct = (current * 100) / maxVol
        txtVolumeValue.text = if (pct == 0) "◀  Mudo (0%)  ▶" else "◀  $pct%  ▶"
    }

    private fun refreshConnectedControllers() {
        val gamepads = mutableListOf<String>()
        for (id in InputDevice.getDeviceIds()) {
            val dev = InputDevice.getDevice(id) ?: continue
            val src = dev.sources
            val isGamepad = (src and InputDevice.SOURCE_GAMEPAD) == InputDevice.SOURCE_GAMEPAD ||
                (src and InputDevice.SOURCE_JOYSTICK) == InputDevice.SOURCE_JOYSTICK
            if (isGamepad && !dev.isVirtual) {
                val vidPid = String.format("%04x:%04x", dev.vendorId and 0xFFFF, dev.productId and 0xFFFF)
                gamepads.add("${dev.name.trim()} [$vidPid]")
            }
        }
        txtControllersFound.text = if (gamepads.isEmpty()) {
            "Controles detectados: Nenhum gamepad USB/Wireless ativo (use teclado ou conecte o controle)"
        } else {
            "Controles detectados (${gamepads.size}): ${gamepads.joinToString(", ")}"
        }
    }

    private fun tryStartIntent(intent: Intent): Boolean {
        return try {
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            startActivity(intent)
            true
        } catch (_: Exception) {
            false
        }
    }
}
