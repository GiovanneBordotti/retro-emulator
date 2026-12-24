package com.retroemulator.launcher.model

enum class GameSystem(
    val id: String,
    val folderName: String,
    val folderAliases: Set<String>,
    val shortLabel: String,
    val displayName: String,
    val coreFile: String,
    val coreDisplayName: String,
    val extensions: Set<String>,
    val badgeColor: Int
) {
    CAPCOM_CPS(
        id = "cps",
        folderName = "cps",
        folderAliases = setOf("cps", "cps1", "cps2", "cps3", "capcom"),
        shortLabel = "CAPCOM",
        displayName = "Capcom / CPS",
        coreFile = "fbneo_libretro_android.so",
        coreDisplayName = "FinalBurn Neo",
        extensions = setOf("zip", "7z"),
        badgeColor = 0xFF22C55E.toInt()
    ),
    NEOGEO(
        id = "neogeo",
        folderName = "neogeo",
        folderAliases = setOf("neogeo", "fba", "fbneo"),
        shortLabel = "NEOGEO",
        displayName = "Neo Geo",
        coreFile = "fbneo_libretro_android.so",
        coreDisplayName = "FinalBurn Neo",
        extensions = setOf("zip", "7z"),
        badgeColor = 0xFFF59E0B.toInt()
    ),
    ARCADE(
        id = "arcade",
        folderName = "arcade",
        folderAliases = setOf("arcade", "mame", "mame2003"),
        shortLabel = "ARCADE",
        displayName = "Arcade / MAME",
        coreFile = "mame2003_plus_libretro_android.so",
        coreDisplayName = "MAME 2003-Plus",
        extensions = setOf("zip", "7z"),
        badgeColor = 0xFFEF4444.toInt()
    ),
    PS1(
        id = "ps1",
        folderName = "ps1",
        folderAliases = setOf("ps1", "psx", "playstation"),
        shortLabel = "PS1",
        displayName = "PlayStation 1",
        coreFile = "pcsx_rearmed_libretro_android.so",
        coreDisplayName = "PCSX ReARMed",
        extensions = setOf("chd", "pbp", "cue", "m3u", "iso", "img", "bin"),
        badgeColor = 0xFF38BDF8.toInt()
    ),
    SNES(
        id = "snes",
        folderName = "snes",
        folderAliases = setOf("snes", "sfc"),
        shortLabel = "SNES",
        displayName = "Super Nintendo",
        coreFile = "snes9x2010_libretro_android.so",
        coreDisplayName = "Snes9x 2010",
        extensions = setOf("sfc", "smc", "zip"),
        badgeColor = 0xFFA78BFA.toInt()
    ),
    MEGADRIVE(
        id = "megadrive",
        folderName = "megadrive",
        folderAliases = setOf("megadrive", "genesis", "md"),
        shortLabel = "MEGA",
        displayName = "Mega Drive",
        coreFile = "genesis_plus_gx_libretro_android.so",
        coreDisplayName = "Genesis Plus GX",
        extensions = setOf("md", "bin", "gen", "smd", "zip"),
        badgeColor = 0xFF34D399.toInt()
    ),
    GBA(
        id = "gba",
        folderName = "gba",
        folderAliases = setOf("gba"),
        shortLabel = "GBA",
        displayName = "Game Boy Advance",
        coreFile = "gpsp_libretro_android.so",
        coreDisplayName = "gpSP",
        extensions = setOf("gba", "zip"),
        badgeColor = 0xFF818CF8.toInt()
    ),
    NES(
        id = "nes",
        folderName = "nes",
        folderAliases = setOf("nes", "famicom"),
        shortLabel = "NES",
        displayName = "NES",
        coreFile = "fceumm_libretro_android.so",
        coreDisplayName = "FCEUmm",
        extensions = setOf("nes", "unf", "zip"),
        badgeColor = 0xFFFB7185.toInt()
    ),
    ATARI2600(
        id = "atari2600",
        folderName = "atari2600",
        folderAliases = setOf("atari2600", "atari", "a2600", "2600"),
        shortLabel = "ATARI",
        displayName = "Atari 2600",
        coreFile = "stella_libretro_android.so",
        coreDisplayName = "Stella",
        extensions = setOf("a26", "bin", "zip"),
        badgeColor = 0xFFF97316.toInt()
    )
}
