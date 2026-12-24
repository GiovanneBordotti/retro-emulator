package com.retroemulator.launcher

import android.Manifest
import android.app.Activity
import android.app.ActivityManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.widget.AdapterView
import android.widget.Button
import android.widget.HorizontalScrollView
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.ListView
import android.widget.TextView
import android.widget.Toast
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import com.retroemulator.launcher.launcher.RetroArchLauncher
import com.retroemulator.launcher.model.GameEntry
import com.retroemulator.launcher.model.GameSystem
import com.retroemulator.launcher.scanner.RomScanner
import com.retroemulator.launcher.scanner.ScanResult
import com.retroemulator.launcher.settings.LauncherSettings
import com.retroemulator.launcher.ui.CoverLoader
import com.retroemulator.launcher.ui.GameAdapter
import java.util.concurrent.Executors

class MainActivity : Activity() {

    companion object {
        private const val REQ_STORAGE_PERMISSION = 1001
    }

    private lateinit var txtStorageStatus: TextView
    private lateinit var txtRamStatus: TextView
    private lateinit var txtRetroArchStatus: TextView
    private lateinit var systemScroll: HorizontalScrollView
    private lateinit var systemTabsContainer: LinearLayout
    private lateinit var gameListView: ListView
    private lateinit var emptyStateContainer: LinearLayout
    private lateinit var txtEmptyTitle: TextView
    private lateinit var txtEmptyHint: TextView
    private lateinit var btnPermission: Button
    private lateinit var imgCover: ImageView
    private lateinit var txtSelectedTitle: TextView
    private lateinit var txtSelectedMeta: TextView
    private lateinit var btnPlay: Button
    private lateinit var btnRescan: Button
    private lateinit var btnSettings: Button
    private lateinit var btnRetroArch: Button

    private lateinit var gameAdapter: GameAdapter
    private val coverLoader = CoverLoader()
    private val scanExecutor = Executors.newSingleThreadExecutor()

    private var allGames: List<GameEntry> = emptyList()
    private var visibleGames: List<GameEntry> = emptyList()
    private var selectedGameIndex: Int = -1

    // null = "Todos", otherwise a specific GameSystem
    private val filterOptions: List<GameSystem?> = listOf(null) + GameSystem.values().toList()
    private var activeFilterIndex: Int = 0
    private val tabViews = mutableListOf<TextView>()

    private val usbReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            triggerRomScan()
        }
    }
    private var usbReceiverRegistered = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        bindViews()
        setupSystemTabs()
        setupListeners()
        registerUsbReceiver()
    }

    override fun onResume() {
        super.onResume()
        applySavedBrightness()
        updateTelemetry()
        if (hasStoragePermission()) {
            btnPermission.visibility = View.GONE
            triggerRomScan()
        } else {
            showPermissionState()
            requestStoragePermission()
        }
    }

    override fun onStop() {
        super.onStop()
        // Free cover bitmaps immediately so RetroArch gets maximum RAM on 1 GB TV Box
        coverLoader.clearMemory()
    }

    override fun onTrimMemory(level: Int) {
        super.onTrimMemory(level)
        if (level >= TRIM_MEMORY_UI_HIDDEN) {
            coverLoader.clearMemory()
        }
    }

    override fun onDestroy() {
        super.onDestroy()
        if (usbReceiverRegistered) {
            unregisterReceiver(usbReceiver)
            usbReceiverRegistered = false
        }
        coverLoader.shutdown()
        scanExecutor.shutdownNow()
    }

    override fun onRequestPermissionsResult(
        requestCode: Int,
        permissions: Array<out String>,
        grantResults: IntArray
    ) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults)
        if (requestCode == REQ_STORAGE_PERMISSION) {
            if (grantResults.isNotEmpty() && grantResults[0] == PackageManager.PERMISSION_GRANTED) {
                btnPermission.visibility = View.GONE
                triggerRomScan()
            } else {
                showPermissionState()
            }
        }
    }

    private var lastMotionDirection = 0
    private var lastMotionTimeMs = 0L

    override fun onGenericMotionEvent(event: MotionEvent): Boolean {
        if ((event.source and android.view.InputDevice.SOURCE_CLASS_JOYSTICK) != 0 &&
            event.action == MotionEvent.ACTION_MOVE
        ) {
            val hatY = event.getAxisValue(MotionEvent.AXIS_HAT_Y)
            val axisY = event.getAxisValue(MotionEvent.AXIS_Y)
            val hatX = event.getAxisValue(MotionEvent.AXIS_HAT_X)
            val axisX = event.getAxisValue(MotionEvent.AXIS_X)

            val dy = if (kotlin.math.abs(hatY) > 0.5f) hatY else axisY
            val dx = if (kotlin.math.abs(hatX) > 0.5f) hatX else axisX

            val dir = when {
                dy < -0.5f -> 1 // UP
                dy > 0.5f -> 2  // DOWN
                dx < -0.5f -> 3 // LEFT
                dx > 0.5f -> 4  // RIGHT
                else -> 0
            }
            val now = android.os.SystemClock.uptimeMillis()
            if (dir == 0) {
                lastMotionDirection = 0
                return super.onGenericMotionEvent(event)
            }
            if (dir == lastMotionDirection && (now - lastMotionTimeMs) < 170L) {
                return true
            }
            lastMotionDirection = dir
            lastMotionTimeMs = now

            when (dir) {
                1 -> moveSelectionBy(-1)
                2 -> moveSelectionBy(+1)
                3 -> selectFilterTab((activeFilterIndex - 1 + filterOptions.size) % filterOptions.size)
                4 -> selectFilterTab((activeFilterIndex + 1) % filterOptions.size)
            }
            return true
        }
        return super.onGenericMotionEvent(event)
    }

    private fun moveSelectionBy(delta: Int) {
        if (visibleGames.isEmpty()) return
        val next = (selectedGameIndex + delta + visibleGames.size) % visibleGames.size
        selectGame(next)
        gameListView.setSelection(next)
        gameListView.requestFocus()
    }

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.action == KeyEvent.ACTION_DOWN) {
            when (event.keyCode) {
                KeyEvent.KEYCODE_BUTTON_L1,
                KeyEvent.KEYCODE_BUTTON_5,
                KeyEvent.KEYCODE_PAGE_UP -> {
                    selectFilterTab((activeFilterIndex - 1 + filterOptions.size) % filterOptions.size)
                    return true
                }

                KeyEvent.KEYCODE_BUTTON_R1,
                KeyEvent.KEYCODE_BUTTON_6,
                KeyEvent.KEYCODE_PAGE_DOWN -> {
                    selectFilterTab((activeFilterIndex + 1) % filterOptions.size)
                    return true
                }

                KeyEvent.KEYCODE_BUTTON_2,
                KeyEvent.KEYCODE_BUTTON_3 -> {
                    // Generic PS2 USB: Circle (189) or Cross (190) launches focused game or clicks focused button
                    val focused = currentFocus
                    if (focused is Button) {
                        focused.performClick()
                    } else if (visibleGames.isNotEmpty()) {
                        launchSelectedGame()
                    }
                    return true
                }

                KeyEvent.KEYCODE_BUTTON_Y,
                KeyEvent.KEYCODE_BUTTON_4,
                KeyEvent.KEYCODE_F5 -> {
                    Toast.makeText(this, "Reescaneando ROMs...", Toast.LENGTH_SHORT).show()
                    triggerRomScan()
                    return true
                }

                KeyEvent.KEYCODE_BUTTON_X,
                KeyEvent.KEYCODE_BUTTON_1,
                KeyEvent.KEYCODE_MENU -> {
                    openRetroArchMenu()
                    return true
                }

                KeyEvent.KEYCODE_BUTTON_START,
                KeyEvent.KEYCODE_BUTTON_10,
                KeyEvent.KEYCODE_SETTINGS -> {
                    openSettingsScreen()
                    return true
                }

                KeyEvent.KEYCODE_BACK -> {
                    // Keep focus in game list and avoid exiting accidentally if used as Home launcher
                    if (visibleGames.isNotEmpty() && !gameListView.hasFocus()) {
                        gameListView.requestFocus()
                        return true
                    }
                    return true
                }
            }
        }
        return super.dispatchKeyEvent(event)
    }

    private fun bindViews() {
        txtStorageStatus = findViewById(R.id.txtStorageStatus)
        txtRamStatus = findViewById(R.id.txtRamStatus)
        txtRetroArchStatus = findViewById(R.id.txtRetroArchStatus)
        systemScroll = findViewById(R.id.systemScroll)
        systemTabsContainer = findViewById(R.id.systemTabsContainer)
        gameListView = findViewById(R.id.gameListView)
        emptyStateContainer = findViewById(R.id.emptyStateContainer)
        txtEmptyTitle = findViewById(R.id.txtEmptyTitle)
        txtEmptyHint = findViewById(R.id.txtEmptyHint)
        btnPermission = findViewById(R.id.btnPermission)
        imgCover = findViewById(R.id.imgCover)
        txtSelectedTitle = findViewById(R.id.txtSelectedTitle)
        txtSelectedMeta = findViewById(R.id.txtSelectedMeta)
        btnPlay = findViewById(R.id.btnPlay)
        btnRescan = findViewById(R.id.btnRescan)
        btnSettings = findViewById(R.id.btnSettings)
        btnRetroArch = findViewById(R.id.btnRetroArch)

        gameAdapter = GameAdapter(this)
        gameListView.adapter = gameAdapter
    }

    private fun setupSystemTabs() {
        val inflater = LayoutInflater.from(this)
        systemTabsContainer.removeAllViews()
        tabViews.clear()

        filterOptions.forEachIndexed { index, system ->
            val tab = inflater.inflate(R.layout.item_system, systemTabsContainer, false) as TextView
            tab.text = system?.displayName ?: "Todos"
            tab.setOnClickListener { selectFilterTab(index) }
            tab.setOnFocusChangeListener { _, hasFocus ->
                if (hasFocus) {
                    selectFilterTab(index, moveFocusToList = false)
                }
            }
            systemTabsContainer.addView(tab)
            tabViews.add(tab)
        }
        updateTabVisuals()
    }

    private fun setupListeners() {
        gameListView.onItemSelectedListener = object : AdapterView.OnItemSelectedListener {
            override fun onItemSelected(
                parent: AdapterView<*>?,
                view: View?,
                position: Int,
                id: Long
            ) {
                selectGame(position)
            }

            override fun onNothingSelected(parent: AdapterView<*>?) = Unit
        }

        gameListView.setOnItemClickListener { _, _, position, _ ->
            if (selectedGameIndex == position) {
                launchSelectedGame()
            } else {
                selectGame(position)
            }
        }

        btnPlay.setOnClickListener { launchSelectedGame() }
        btnRescan.setOnClickListener {
            Toast.makeText(this, "Reescaneando ROMs...", Toast.LENGTH_SHORT).show()
            triggerRomScan()
        }
        btnSettings.setOnClickListener { openSettingsScreen() }
        btnRetroArch.setOnClickListener { openRetroArchMenu() }
        btnPermission.setOnClickListener { requestStoragePermission() }
    }

    private fun registerUsbReceiver() {
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_MEDIA_MOUNTED)
            addAction(Intent.ACTION_MEDIA_UNMOUNTED)
            addAction(Intent.ACTION_MEDIA_EJECT)
            addDataScheme("file")
        }
        ContextCompat.registerReceiver(
            this,
            usbReceiver,
            filter,
            ContextCompat.RECEIVER_EXPORTED
        )
        usbReceiverRegistered = true
    }

    private fun hasStoragePermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.READ_EXTERNAL_STORAGE
        ) == PackageManager.PERMISSION_GRANTED
    }

    private fun requestStoragePermission() {
        val perms = if (Build.VERSION.SDK_INT <= Build.VERSION_CODES.Q) {
            arrayOf(
                Manifest.permission.READ_EXTERNAL_STORAGE,
                Manifest.permission.WRITE_EXTERNAL_STORAGE
            )
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
        ActivityCompat.requestPermissions(this, perms, REQ_STORAGE_PERMISSION)
    }

    private fun openSettingsScreen() {
        startActivity(Intent(this, SettingsActivity::class.java))
    }

    private fun applySavedBrightness() {
        val prefs = LauncherSettings.load(this)
        val lp = window.attributes
        lp.screenBrightness = (prefs.brightnessPercent / 100f).coerceIn(0.2f, 1.0f)
        window.attributes = lp
    }

    private fun showPermissionState() {
        gameListView.visibility = View.GONE
        emptyStateContainer.visibility = View.VISIBLE
        txtEmptyTitle.text = getString(R.string.btn_grant_permission)
        txtEmptyHint.text = getString(R.string.permission_needed)
        btnPermission.visibility = View.VISIBLE
        btnPermission.requestFocus()
        updatePreview(null)
    }

    private fun triggerRomScan() {
        if (!hasStoragePermission()) {
            showPermissionState()
            return
        }

        scanExecutor.execute {
            val result = RomScanner.scan(applicationContext)
            runOnUiThread {
                applyScanResult(result)
            }
        }
    }

    private fun applyScanResult(result: ScanResult) {
        allGames = result.games
        txtStorageStatus.text = if (result.usbDetected) {
            "USB: Conectado"
        } else {
            "Armaz.: Interno"
        }
        txtStorageStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (result.usbDetected) R.color.accent_green else R.color.text_secondary
            )
        )
        updateTabCounts()
        applyActiveFilter(moveFocusToList = true)
        updateTelemetry()
    }

    private fun selectFilterTab(index: Int, moveFocusToList: Boolean = true) {
        if (index !in filterOptions.indices) return
        activeFilterIndex = index
        updateTabVisuals()
        applyActiveFilter(moveFocusToList)

        val tab = tabViews[index]
        systemScroll.post {
            val targetX = (tab.left - (systemScroll.width - tab.width) / 2).coerceAtLeast(0)
            systemScroll.smoothScrollTo(targetX, 0)
        }
    }

    private fun updateTabVisuals() {
        tabViews.forEachIndexed { index, tab ->
            tab.isSelected = (index == activeFilterIndex)
        }
    }

    private fun updateTabCounts() {
        val countsBySystem = allGames.groupingBy { it.system }.eachCount()
        filterOptions.forEachIndexed { index, system ->
            val label = system?.displayName ?: "Todos"
            val count = if (system == null) allGames.size else (countsBySystem[system] ?: 0)
            tabViews[index].text = if (count > 0) "$label ($count)" else label
        }
    }

    private fun applyActiveFilter(moveFocusToList: Boolean) {
        val activeSystem = filterOptions[activeFilterIndex]
        visibleGames = if (activeSystem == null) {
            allGames
        } else {
            allGames.filter { it.system == activeSystem }
        }

        if (visibleGames.isEmpty()) {
            selectedGameIndex = -1
            gameAdapter.submitList(emptyList(), -1)
            gameListView.visibility = View.GONE
            emptyStateContainer.visibility = View.VISIBLE
            btnPermission.visibility = View.GONE
            txtEmptyTitle.text = getString(R.string.empty_title)
            txtEmptyHint.text = if (activeSystem == null) {
                getString(R.string.empty_hint)
            } else {
                "Nenhum jogo encontrado em ROMs/${activeSystem.folderName}.\n\n" +
                    "Core configurado: ${activeSystem.coreDisplayName}\n" +
                    "Extensões aceitas: ${activeSystem.extensions.joinToString(", ")}"
            }
            updatePreview(null)
            return
        }

        emptyStateContainer.visibility = View.GONE
        gameListView.visibility = View.VISIBLE
        selectedGameIndex = 0
        gameAdapter.submitList(visibleGames, 0)
        gameListView.setSelection(0)
        updatePreview(visibleGames[0])

        if (moveFocusToList) {
            gameListView.requestFocus()
        }
    }

    private fun selectGame(position: Int) {
        if (position !in visibleGames.indices) return
        selectedGameIndex = position
        gameAdapter.setSelectedPosition(position)
        updatePreview(visibleGames[position])
    }

    private fun updatePreview(game: GameEntry?) {
        if (game == null) {
            coverLoader.load(imgCover, null)
            txtSelectedTitle.text = getString(R.string.app_name)
            txtSelectedMeta.text = "Pronto para Capcom/CPS, Neo Geo, Arcade, PS1, SNES, Mega Drive, GBA, NES e Atari 2600."
            btnPlay.isEnabled = false
            btnPlay.alpha = 0.5f
            return
        }

        coverLoader.load(imgCover, game.coverFile)
        txtSelectedTitle.text = game.title
        val storageTag = if (game.isExternalUsb) "USB" else "Interno"
        txtSelectedMeta.text =
            "${game.system.displayName} • ${game.system.coreDisplayName}\n" +
                "${game.romFile.name} (${game.formattedSize()} • $storageTag)"
        btnPlay.isEnabled = true
        btnPlay.alpha = 1.0f
    }

    private fun launchSelectedGame() {
        val game = visibleGames.getOrNull(selectedGameIndex) ?: return
        coverLoader.clearMemory()
        val result = RetroArchLauncher.launchGame(this, game)
        if (!result.success) {
            Toast.makeText(
                this,
                result.message ?: getString(R.string.retroarch_missing),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun openRetroArchMenu() {
        val result = RetroArchLauncher.openRetroArch(this)
        if (!result.success) {
            Toast.makeText(
                this,
                result.message ?: getString(R.string.retroarch_missing),
                Toast.LENGTH_LONG
            ).show()
        }
    }

    private fun updateTelemetry() {
        val am = getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager
        val memInfo = ActivityManager.MemoryInfo()
        am.getMemoryInfo(memInfo)
        val availMb = memInfo.availMem / (1024 * 1024)
        txtRamStatus.text = "RAM livre: ${availMb} MB"
        txtRamStatus.setTextColor(
            ContextCompat.getColor(
                this,
                if (availMb < 200) R.color.accent_amber else R.color.text_secondary
            )
        )

        val raPkg = RetroArchLauncher.detectInstalledPackage(this)
        if (raPkg != null) {
            val tag = if (raPkg == "com.retroarch.ra32") "32-bit OK" else "OK"
            txtRetroArchStatus.text = "RetroArch: $tag"
            txtRetroArchStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_green))
        } else {
            txtRetroArchStatus.text = "RetroArch: Ausente"
            txtRetroArchStatus.setTextColor(ContextCompat.getColor(this, R.color.accent_red))
        }
    }
}
