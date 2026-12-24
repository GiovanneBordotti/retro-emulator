# Retro Emulator — Meoflix FLIXTER Edition

Projeto open-source ultra-leve para transformar o **Meoflix FLIXTER** (Android 7.0, 32-bit `armeabi-v7a`, GPU Mali-450 OpenGL ES 2.0, 1 GB de RAM) em um console retrô dedicado, sem precisar formatar nem arriscar *brick* na TV Box.

## Hardware alvo (auditado)

| Recurso | Especificação real do Meoflix FLIXTER |
| :--- | :--- |
| **Sistema** | Android 7.0 (API 24) |
| **Arquitetura (ABI)** | `armeabi-v7a` (32-bit) |
| **GPU** | ARM Mali-450 (OpenGL ES 2.0) |
| **RAM real** | ~938 MB totais (~390 MB livres no Android) |
| **Armazenamento** | ~10,18 GB utilizáveis + 2 portas USB |

## Sistemas suportados sem gargalos (60 fps)

| Console / Sistema | Pasta de ROMs | Core RetroArch (32-bit) | Exemplos testados/alvos |
| :--- | :--- | :--- | :--- |
| **Capcom / CPS (1, 2 e 3)** | `ROMs/cps` | `fbneo_libretro_android.so` | Street Fighter II, Alpha 1/2/3, SF III 3rd Strike, Marvel vs. Capcom |
| **Neo Geo** | `ROMs/neogeo` | `fbneo_libretro_android.so` | Metal Slug 1, 2, X, 3, 4, 5 |
| **Arcade (Midway / MAME)** | `ROMs/arcade` | `mame2003_plus_libretro_android.so` | Mortal Kombat 1, 2, 3, UMK3 |
| **PlayStation 1** | `ROMs/ps1` | `pcsx_rearmed_libretro_android.so` | Mortal Kombat Trilogy, MK4 |
| **Super Nintendo** | `ROMs/snes` | `snes9x2010_libretro_android.so` | MK 1/2/3/UMK3, Super Mario World |
| **Mega Drive** | `ROMs/megadrive` | `genesis_plus_gx_libretro_android.so` | Sonic, Streets of Rage, MK |
| **Game Boy Advance** | `ROMs/gba` | `gpsp_libretro_android.so` | Metal Slug Advance, Metroid |
| **NES** | `ROMs/nes` | `fceumm_libretro_android.so` | Clássicos 8-bit |
| **Atari 2600** | `ROMs/atari2600` | `stella_libretro_android.so` | Enduro, River Raid, Pitfall!, Keystone Kapers |

> **Nota técnica:** Emuladores de PS2 (ex.: *Guitar Hero 1/2/3*, *Mortal Kombat Shaolin Monks*) e Wii exigem Android 64-bit (`arm64-v8a`), OpenGL ES 3.0+/Vulkan e mais RAM/CPU, portanto ficam fora do escopo deste aparelho.

---

## Estrutura do repositório

```text
retro-emulator/
├── launcher/                   # App Android nativo ultra-leve (Kotlin + Views XML, ~1-2 MB)
├── configs/
│   └── retroarch/
│       └── retroarch-meoflix-s905w.cfg   # Config otimizada p/ Mali-450 GL ES 2.0 + 1 GB RAM
└── scripts/
    ├── download-retroarch-32bit.ps1      # Baixa o RetroArch 32-bit oficial (ra32)
    ├── prepare-usb.ps1                   # Cria a estrutura ROMs/ e covers/ no pendrive USB
    ├── serve-apks.py                     # Servidor HTTP local p/ transferir APKs pela rede Wi-Fi
    └── deploy-adb.ps1                    # Deploy opcional via ADB (se depuração por rede estiver ativa)
```

---

## Como usar (passo a passo)

### 1. Obter os APKs
- **Retro Emulator Launcher (já compilado, `v1.0.4`):** disponível diretamente em [`releases/retro-emulator-launcher.apk`](releases/retro-emulator-launcher.apk) *(inclui perfil pré-configurado para controle PS2 USB `0079:0006` e botão de reparo automático de controles em `CONFIG`)* *(ou compile você mesmo com `cd launcher && .\gradlew.bat assembleRelease`)*.
- **RetroArch 32-bit oficial (`armeabi-v7a`, `175 MB`):** como ultrapassa o limite de 100 MB por arquivo do GitHub, baixe diretamente via script:
  ```powershell
  .\scripts\download-retroarch-32bit.ps1
  ```
  Ou pelo link oficial do Libretro Buildbot: `https://buildbot.libretro.com/stable/1.22.2/android/RetroArch_ra32.apk`

### 2. Preparar o pendrive USB com as pastas de ROMs
```powershell
.\scripts\prepare-usb.ps1 -DriveLetter D
```
Copie suas ROMs legais para cada pasta dentro de `D:\ROMs\` (e opcionalmente capas `.jpg`/`.png`/`.webp` com o mesmo nome do arquivo da ROM dentro de `D:\ROMs\covers\<sistema>\`).
- Para **Neo Geo** (`ROMs\neogeo\`), lembre-se de colocar o arquivo `neogeo.zip` na mesma pasta das ROMs.
- Para **PS1** (`ROMs\ps1\`), prefira formato `.chd` ou `.pbp` (ou `.cue` + `.bin`) para economizar espaço.

### 4. Enviar os APKs e a configuração para o Meoflix pela rede Wi-Fi
```powershell
python .\scripts\serve-apks.py
```
No navegador do Meoflix (`Win + B` no teclado USB), acesse `http://<IP-DO-SEU-PC>:8080` e baixe:
1. **RetroArch 32-bit (`RetroArch_ra32.apk`)**
2. **Retro Emulator Launcher (`retro-emulator-launcher.apk`)**
3. *(Opcional)* `retroarch-meoflix-s905w.cfg`

### 5. Instalar os cores no RetroArch (apenas 1 vez)
Abra o **RetroArch** → **Atualizador Online** → **Baixar Núcleo** e instale os cores desejados:
- `Arcade (FinalBurn Neo)`
- `Arcade (MAME 2003-Plus)`
- `Sony - PlayStation (PCSX ReARMed)`
- `Nintendo - SNES / SFC (Snes9x 2010)`
- `Sega - MS/GG/MD/CD (Genesis Plus GX)`
- `Nintendo - Game Boy Advance (gpSP)`
- `Nintendo - NES / Famicom (FCEUmm)`

### 6. Controles no Launcher e Dentro do Jogo
- **D-Pad / Setas:** navegar pelos jogos e consoles
- **L1 / R1** (ou `PageUp` / `PageDown`): alternar rapidamente entre os consoles
- **A / Enter:** abrir o jogo direto no RetroArch
- **Start / Botão `CONFIG`:** abrir a **Tela de Configurações** (Volume real de mídia, Brilho, Proporção de tela 4:3/16:9/Pixel Perfect, Filtro, FPS, Testador ao vivo do controle USB/Wireless e escolha dos atalhos no jogo)
- **Y / F5:** reescanear pendrive USB e armazenamento interno
- **X / Menu:** abrir o RetroArch diretamente (para baixar cores ou remapear botões)
- **Dentro do jogo — Menu Preliminar (Pausa / Save State / Load State / Botões):** **`Start + Select`** *(configurável na tela `CONFIG`)*
- **Dentro do jogo — Sair direto e voltar ao Launcher:** **`L1 + R1 + Start + Select`** *(configurável na tela `CONFIG`)*
