package com.retroemulator.launcher.scanner

import android.content.Context
import android.os.Environment
import com.retroemulator.launcher.model.GameEntry
import com.retroemulator.launcher.model.GameSystem
import java.io.File
import java.util.Locale

data class ScanResult(
    val games: List<GameEntry>,
    val usbDetected: Boolean,
    val scannedRoots: List<String>
)

object RomScanner {

    private val BIOS_NAMES = setOf(
        "neogeo", "pgm", "qsound", "qsound_hle", "skns", "ym2608",
        "isgsm", "midssio", "cpzn1", "cpzn2", "taitofx1",
        "scph1001", "scph5500", "scph5501", "scph5502", "scph7001", "psxonpsp660"
    )

    private val COVER_EXTENSIONS = listOf("jpg", "jpeg", "png", "webp")

    // Friendly names for classic MAME / Neo Geo short ROM filenames
    private val ARCADE_TITLES = mapOf(
        "mslug" to "Metal Slug",
        "mslug2" to "Metal Slug 2",
        "mslug2t" to "Metal Slug 2 Turbo",
        "mslugx" to "Metal Slug X",
        "mslug3" to "Metal Slug 3",
        "mslug4" to "Metal Slug 4",
        "mslug5" to "Metal Slug 5",
        "mk" to "Mortal Kombat",
        "mk2" to "Mortal Kombat II",
        "mk3" to "Mortal Kombat 3",
        "umk3" to "Ultimate Mortal Kombat 3",
        "sf" to "Street Fighter",
        "sf2" to "Street Fighter II: The World Warrior",
        "sf2ce" to "Street Fighter II: Champion Edition",
        "sf2hf" to "Street Fighter II: Hyper Fighting",
        "sf2t" to "Street Fighter II: Hyper Fighting",
        "ssf2" to "Super Street Fighter II",
        "ssf2t" to "Super Street Fighter II Turbo",
        "sfa" to "Street Fighter Alpha",
        "sfa2" to "Street Fighter Alpha 2",
        "sfa3" to "Street Fighter Alpha 3",
        "sfiii" to "Street Fighter III: New Generation",
        "sfiii2" to "Street Fighter III: 2nd Impact",
        "sfiii3" to "Street Fighter III: 3rd Strike",
        "sfiii3n" to "Street Fighter III: 3rd Strike",
        "sfiii3nr1" to "Street Fighter III: 3rd Strike",
        "msh" to "Marvel Super Heroes",
        "mshvsf" to "Marvel Super Heroes vs. Street Fighter",
        "mvsc" to "Marvel vs. Capcom",
        "xmvsf" to "X-Men vs. Street Fighter",
        "vsav" to "Vampire Savior (Darkstalkers 3)",
        "dstlk" to "Darkstalkers",
        "avsp" to "Alien vs. Predator",
        "ddsom" to "Dungeons & Dragons: Shadow over Mystara",
        "kof94" to "The King of Fighters '94",
        "kof95" to "The King of Fighters '95",
        "kof96" to "The King of Fighters '96",
        "kof97" to "The King of Fighters '97",
        "kof98" to "The King of Fighters '98",
        "kof99" to "The King of Fighters '99",
        "kof2000" to "The King of Fighters 2000",
        "kof2002" to "The King of Fighters 2002",
        "dino" to "Cadillacs and Dinosaurs",
        "punisher" to "The Punisher",
        "ffight" to "Final Fight",
        "captcomm" to "Captain Commando",
        "knights" to "Knights of the Round",
        "ssriders" to "Sunset Riders",
        "simpsons" to "The Simpsons",
        "tmnt" to "Teenage Mutant Ninja Turtles",
        "tmnt2" to "TMNT: Turtles in Time",
        "samsho" to "Samurai Shodown",
        "samsho2" to "Samurai Shodown II",
        "garou" to "Garou: Mark of the Wolves",
        "fatfury1" to "Fatal Fury",
        "fatfury2" to "Fatal Fury 2",
        "rbff2" to "Real Bout Fatal Fury 2",
        "aof" to "Art of Fighting",
        "blazstar" to "Blazing Star",
        "pulstar" to "Pulstar",
        "windjammers" to "Windjammers",
        "wjammers" to "Windjammers",
        "s1945" to "Strikers 1945",
        "1944" to "1944: The Loop Master",
        "pacman" to "Pac-Man",
        "galaga" to "Galaga",
        "dkong" to "Donkey Kong",
        "outrun" to "OutRun"
    )

    private data class StorageRoot(
        val dir: File,
        val isExternalUsb: Boolean
    )

    fun scan(context: Context): ScanResult {
        val roots = discoverStorageRoots(context)
        val games = mutableListOf<GameEntry>()
        val seenPaths = HashSet<String>()
        var usbDetected = false

        for (root in roots) {
            if (root.isExternalUsb) {
                usbDetected = true
            }
            val romsRoot = findRomsRoot(root.dir) ?: continue
            val coversRoot = findChildIgnoreCase(romsRoot, "covers")

            for (system in GameSystem.values()) {
                val systemDirs = findSystemDirs(romsRoot, system)
                for (sysDir in systemDirs) {
                    scanSystemDir(
                        sysDir = sysDir,
                        system = system,
                        coversRoot = coversRoot,
                        isExternalUsb = root.isExternalUsb,
                        seenPaths = seenPaths,
                        output = games
                    )
                }
            }
        }

        games.sortWith(compareBy<GameEntry> { it.system.ordinal }.thenBy { it.title.lowercase(Locale.ROOT) })

        return ScanResult(
            games = games,
            usbDetected = usbDetected,
            scannedRoots = roots.map { it.dir.absolutePath }
        )
    }

    private fun discoverStorageRoots(context: Context): List<StorageRoot> {
        val result = mutableListOf<StorageRoot>()
        val canonicalSeen = HashSet<String>()

        fun addRoot(dir: File?, isExternal: Boolean) {
            if (dir == null || !dir.exists() || !dir.isDirectory || !dir.canRead()) return
            val canonical = runCatching { dir.canonicalPath }.getOrDefault(dir.absolutePath)
            if (canonicalSeen.add(canonical)) {
                result.add(StorageRoot(dir, isExternal))
            }
        }

        val internal = Environment.getExternalStorageDirectory()
        addRoot(internal, isExternal = false)

        // Discover external volumes reported by Android Framework
        context.getExternalFilesDirs(null).forEach { appDir ->
            if (appDir != null) {
                val path = appDir.absolutePath
                val idx = path.indexOf("/Android/data/")
                if (idx > 0) {
                    val volumeRoot = File(path.substring(0, idx))
                    val isExternal = volumeRoot.absolutePath != internal.absolutePath
                    addRoot(volumeRoot, isExternal)
                }
            }
        }

        // Android 7.0 TV Boxes commonly mount USB sticks under /storage/* or /mnt/*
        val storageDir = File("/storage")
        if (storageDir.exists() && storageDir.isDirectory) {
            storageDir.listFiles()?.forEach { child ->
                val name = child.name.lowercase(Locale.ROOT)
                if (name != "emulated" && name != "self" && !name.startsWith("knox")) {
                    addRoot(child, isExternal = true)
                }
            }
        }

        val legacyMountParents = listOf("/mnt/media_rw", "/mnt/usb_storage", "/mnt/usbhost")
        for (parentPath in legacyMountParents) {
            val parent = File(parentPath)
            if (parent.exists() && parent.isDirectory && parent.canRead()) {
                parent.listFiles()?.forEach { child ->
                    addRoot(child, isExternal = true)
                }
            }
        }

        return result
    }

    private fun findRomsRoot(storageRoot: File): File? {
        return findChildIgnoreCase(storageRoot, "ROMs")
            ?: findChildIgnoreCase(storageRoot, "retro-roms")
    }

    private fun findChildIgnoreCase(parent: File, targetName: String): File? {
        val direct = File(parent, targetName)
        if (direct.exists() && direct.isDirectory) return direct
        return parent.listFiles()?.firstOrNull {
            it.isDirectory && it.name.equals(targetName, ignoreCase = true)
        }
    }

    private fun findSystemDirs(romsRoot: File, system: GameSystem): List<File> {
        val children = romsRoot.listFiles() ?: return emptyList()
        return children.filter { dir ->
            dir.isDirectory && system.folderAliases.contains(dir.name.lowercase(Locale.ROOT))
        }
    }

    private fun scanSystemDir(
        sysDir: File,
        system: GameSystem,
        coversRoot: File?,
        isExternalUsb: Boolean,
        seenPaths: HashSet<String>,
        output: MutableList<GameEntry>
    ) {
        val allFiles = sysDir.listFiles()?.filter { it.isFile && !it.name.startsWith(".") } ?: return
        if (allFiles.isEmpty()) return

        // For PS1, skip raw .bin/.img files when .cue or .m3u descriptors exist in the same folder
        val hasPs1Descriptors = system == GameSystem.PS1 && allFiles.any {
            val ext = it.extension.lowercase(Locale.ROOT)
            ext == "cue" || ext == "m3u"
        }

        val systemCoversDir = coversRoot?.let { findChildIgnoreCase(it, system.folderName) }

        for (file in allFiles) {
            val ext = file.extension.lowercase(Locale.ROOT)
            if (!system.extensions.contains(ext)) continue

            if (hasPs1Descriptors && (ext == "bin" || ext == "img")) continue

            val baseName = file.nameWithoutExtension
            val lowerBase = baseName.lowercase(Locale.ROOT)
            if (BIOS_NAMES.contains(lowerBase)) continue

            val canonical = runCatching { file.canonicalPath }.getOrDefault(file.absolutePath)
            if (!seenPaths.add(canonical)) continue

            val cover = findCover(sysDir, systemCoversDir, baseName)
            output.add(
                GameEntry(
                    title = formatTitle(baseName, system),
                    romFile = file,
                    system = system,
                    coverFile = cover,
                    isExternalUsb = isExternalUsb,
                    fileSizeBytes = file.length()
                )
            )
        }
    }

    private fun findCover(romDir: File, systemCoversDir: File?, baseName: String): File? {
        if (systemCoversDir != null && systemCoversDir.isDirectory) {
            for (ext in COVER_EXTENSIONS) {
                val candidate = File(systemCoversDir, "$baseName.$ext")
                if (candidate.exists() && candidate.isFile) return candidate
            }
        }
        for (ext in COVER_EXTENSIONS) {
            val beside = File(romDir, "$baseName.$ext")
            if (beside.exists() && beside.isFile) return beside
        }
        return null
    }

    private fun formatTitle(baseName: String, system: GameSystem): String {
        val key = baseName.lowercase(Locale.ROOT)
        if (system == GameSystem.CAPCOM_CPS || system == GameSystem.NEOGEO || system == GameSystem.ARCADE) {
            ARCADE_TITLES[key]?.let { return it }
        }
        // Clean common ROM tags like (USA), [!] and underscores for crisp TV readability
        return baseName
            .replace(Regex("\\s*\\([^)]*\\)"), "")
            .replace(Regex("\\s*\\[[^\\]]*]"), "")
            .replace('_', ' ')
            .replace(Regex("\\s+"), " ")
            .trim()
            .ifEmpty { baseName }
    }
}
