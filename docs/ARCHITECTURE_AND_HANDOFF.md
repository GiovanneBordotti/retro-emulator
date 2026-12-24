# Retro Emulator — Documentação Técnica Completa (Architecture & Review Handoff)

> **Autor / Idealizador:** Giovanne da Silva Bordotti  
> **Repositório:** `https://github.com/GiovanneBordotti/retro-emulator`  
> **Versão atual do APK:** `v1.0.4` (`versionCode = 5`, `158 KB` assinado em `releases/retro-emulator-launcher.apk`)  
> **Finalidade deste documento:** fornecer contexto técnico completo (hardware real auditado, decisões de arquitetura, mapa do código, histórico de testes em campo e pontos críticos) para revisão técnica por outro engenheiro ou assistente de IA (ex.: Claude).

---

## 1. Objetivo do Projeto

Transformar uma TV Box Android antiga de entrada (**Meoflix FLIXTER**, originalmente vendida como receptor de IPTV com launcher proprietário) em um **console retrô dedicado, ultra-leve e personalizado**, sem precisar flashear/formatar a memória eMMC (evitando risco de *brick*), com:

1. **Launcher Android nativo próprio ultra-leve** (consumo mínimo de RAM e compatível com Android 7.0 32-bit e GPU OpenGL ES 2.0).
2. **Motor de emulação via RetroArch 32-bit (`com.retroarch.ra32`)** com perfis pré-otimizados para o hardware real.
3. **Scripts de automação** para baixar o RetroArch 32-bit oficial, preparar pendrive USB `FAT32`, transferir APKs pela rede local HTTP (compatível com navegadores antigos sem TLS moderno) e fazer deploy opcional via ADB.

---

## 2. Hardware Alvo Auditado (Dados Reais do Aparelho)

Os dados abaixo foram coletados diretamente no aparelho físico (**Meoflix FLIXTER**, serial `MF1906615747M`, MAC OUI `60:23:A4` — *Sichuan AI-Link Technology*) usando `CPU Info` e logs de rede:

| Característica | Valor real verificado | Impacto arquitetural |
| :--- | :--- | :--- |
| **Modelo / Build** | `FLIXTER` (Meoflix, lote provável 06/2019) | Android padrão escondido atrás de launcher IPTV; `Win + B` no teclado USB abre o navegador. |
| **Sistema Operacional** | **Android 7.0 (API 24)** | Exige `minSdk = 24`. Chrome 76 embutido falha em vários sites HTTPS modernos. |
| **Arquitetura (ABI)** | **`armeabi-v7a` (apenas 32-bit)** | **Bloqueia** emuladores 64-bit (`NetherSX2`, `AetherSX2`, `Dolphin`, `Clone Hero` Android). Obrigatório usar `RetroArch_ra32.apk`. |
| **GPU / API Gráfica** | **ARM Mali-450 — OpenGL ES 2.0 apenas** | **Sem OpenGL ES 3.x e sem Vulkan.** RetroArch **precisa** usar `video_driver = "gl"` sem shaders. |
| **RAM real** | **938,61 MB total (~390 MB livres)** | Frontends pesados (Flutter, React Native, Compose pesado, ES-DE/LaunchBox com temas pesados) causam *OOM* ou travamento. |
| **Armazenamento** | **10,18 GB utilizáveis (~4,66–5,5 GB livres)** | Jogos pesados (ex.: PS1) devem ficar em pendrive USB (`FAT32`). |
| **Portas físicas** | **2× USB-A**, 1× HDMI, 1× Micro-USB energia, 1× Micro-USB secundária | Permite pendrive USB + controle USB/wireless simultaneamente sem hub OTG. |
| **Acesso / Sideload** | Instalação de APK **liberada** (via pendrive ou HTTP LAN); porta ADB `5555` fechada por padrão | Deploy mais prático via pendrive `FAT32` (`E:\APKs\`) ou servidor HTTP local (`scripts/serve-apks.py`). |

---

## 3. Matriz de Viabilidade de Emulação (Teto Real do Hardware)

| Plataforma / Franquia | Core RetroArch (`armeabi-v7a`) | Viabilidade no Meoflix FLIXTER | Observações |
| :--- | :--- | :--- | :--- |
| **Capcom CPS-1 / CPS-2 / CPS-3** *(Street Fighter II, Alpha 1–3, SF III 3rd Strike, Marvel vs. Capcom, Cadillacs & Dinosaurs)* | `fbneo_libretro_android.so` (**FinalBurn Neo**) | **Alta (60 fps)** | CPS-3 exige FBNeo (não roda em MAME 2003-Plus). Romset `Non-Merged`, `.zip` fechado. |
| **Neo Geo** *(Metal Slug 1, 2, X, 3, 4, 5, KOF '98/2002)* | `fbneo_libretro_android.so` (**FinalBurn Neo**) | **Alta (60 fps)** | Requer `neogeo.zip` compatível com FBNeo em `ROMs/neogeo/`. |
| **Arcade Midway / MAME** *(Mortal Kombat 1, 2, 3, UMK3)* | `mame2003_plus_libretro_android.so` (**MAME 2003-Plus**) | **Alta (60 fps)** | Exige romset **MAME 0.78 / MAME 2003-Plus** (`Non-Merged`). |
| **PlayStation 1** *(Mortal Kombat Trilogy, MK4, Street Fighter EX2 Plus)* | `pcsx_rearmed_libretro_android.so` (**PCSX ReARMed**) | **Alta (60 fps)** | Preferir `.chd` (USA/NTSC 60 Hz). Suporta `.cue` + `.bin`. |
| **SNES / Mega Drive / GBA / NES / Atari 2600** | `snes9x2010`, `genesis_plus_gx`, `gpsp`, `fceumm`, `stella` | **Alta (60 fps)** | Todos otimizados para ARMv7 32-bit. |
| **N64 / Dreamcast / PSP 3D** | — | **Limitada / gargalos** | 390 MB de RAM livres + Mali-450 GL ES 2.0 limitam 3D pesado. |
| **PS2 / GameCube / Wii / Clone Hero** *(Guitar Hero 1, 2, 3, MK PS2)* | — | **Inviável** | 4 travas físicas: Android 32-bit, GPU só GL ES 2.0, 1 GB RAM e CPU Cortex-A53. |

---

## 4. Arquitetura do Sistema

```mermaid
flowchart LR
    USB["Pendrive USB (FAT32)\n/ROMs/{cps,neogeo,arcade,ps1,...}\n/ROMs/covers/<sys>/"] --> Scanner["RomScanner.kt\nDescoberta /storage/* e /mnt/*\nFiltro BIOS + Títulos amigáveis"]
    Scanner --> Main["MainActivity.kt\nUI TV Nativa (XML + ListView)\nNavegação D-Pad / Gamepad / Mouse"]
    Main --> Covers["CoverLoader.kt\nLruCache máx. 6 MB (RGB_565)\nLimpo em onStop()"]
    Main --> Settings["SettingsActivity.kt\nVolume, Brilho, Proporção,\nCombos e Testador de Controle"]
    Settings --> CfgMerge["LauncherSettings.kt\nMescla segura no retroarch.cfg oficial"]
    Main --> Launch["RetroArchLauncher.kt\nIntent RetroActivityFuture"]
    CfgMerge --> RACfg["/storage/emulated/0/Android/data/\ncom.retroarch.ra32/files/retroarch.cfg"]
    Launch --> RA["RetroArch 32-bit v1.22.2\n(com.retroarch.ra32)\nGL ES 2.0 + OpenSL"]
    RACfg --> RA
```

### Decisões Técnicas Chave (Por que fizemos assim)
1. **Android nativo puro (Kotlin + `Activity` + `ListView` + XML Views — sem Jetpack Compose, sem Material Components, sem Flutter/React Native):**
   - Dependência única: `androidx.core:core-ktx:1.13.1`.
   - Com R8 (`isMinifyEnabled = true`, `isShrinkResources = true`), o APK completo assinado com ícones e pixel art tem **apenas 151 KB (`155.086 bytes`)** e consome ~15–25 MB de RAM.
2. **Gestão agressiva de memória para 390 MB livres:**
   - `CoverLoader.kt` limita o `LruCache` a **6 MB**, reduz imagens para no máximo `480×480` (`inSampleSize`) e decodifica em **`Bitmap.Config.RGB_565`** (metade da RAM de `ARGB_8888`).
   - Ao sair para o RetroArch (`onStop()` e `onTrimMemory()`), `coverLoader.clearMemory()` limpa 100% do cache imediatamente.
3. **Mesclagem segura no `retroarch.cfg` oficial (corrigido em `v1.0.1` / `v1.0.2`):**
   - Em vez de passar um arquivo `.cfg` avulso (o que apaga `libretro_directory`, `assets_directory`, `joypad_autoconfig_dir` e trava o RetroArch em tela preta), `LauncherSettings.syncRetroArchConfig()` lê o `retroarch.cfg` real de `/storage/emulated/0/Android/data/com.retroarch.ra32/files/retroarch.cfg`, atualiza apenas as chaves gerenciadas e preserva todo o restante.
4. **Personalização embarcada sem overhead:**
   - Escudo do Palmeiras em pixel art (`drawable-nodpi/ic_palmeiras_pixel.png`, grade 36×36 escalada 4× nearest-neighbor).
   - Avatar 16-bit em pixel art do criador (`drawable-nodpi/ic_creator_avatar.png` e `mipmap-xhdpi/ic_launcher.png`, 144×144 PNG).
   - Assinatura `"Criação de Giovanne da Silva Bordotti"` no rodapé.

---

## 5. Estrutura de Arquivos do Repositório

```text
retro-emulator/
├── README.md                                  # Guia de instalação e uso rápido
├── .gitignore                                 # Ignora builds/ROMs/dist; permite !releases/*.apk
├── docs/
│   └── ARCHITECTURE_AND_HANDOFF.md            # Esta documentação técnica completa
├── releases/
│   └── retro-emulator-launcher.apk            # APK release compilado e assinado (v1.0.2, 151 KB)
├── configs/
│   └── retroarch/
│       └── retroarch-meoflix-s905w.cfg        # Perfil de referência (Mali-450 GL ES 2.0 + 1 GB RAM)
├── scripts/
│   ├── download-retroarch-32bit.ps1           # Baixa RetroArch_ra32.apk oficial do Libretro Buildbot
│   ├── prepare-usb.ps1                        # Cria ROMs/{cps,neogeo,arcade,ps1,snes,megadrive,gba,nes} + covers + config
│   ├── serve-apks.py                          # Servidor HTTP local (sem HTTPS, compatível com Chrome 76)
│   └── deploy-adb.ps1                         # Deploy opcional via ADB sobre Wi-Fi/USB
└── launcher/                                  # Projeto Android (Gradle 8.7, AGP 8.5.0, Kotlin 1.9.0, JDK 17)
    ├── build.gradle.kts
    ├── settings.gradle.kts
    ├── gradle.properties
    └── app/
        ├── build.gradle.kts                   # compileSdk 35, minSdk 24, targetSdk 35, R8 ativo
        ├── proguard-rules.pro
        └── src/main/
            ├── AndroidManifest.xml            # LAUNCHER + LEANBACK_LAUNCHER + HOME + queries RetroArch
            ├── java/com/retroemulator/launcher/
            │   ├── MainActivity.kt            # Tela principal, abas, telemetria, USB receiver, atalhos controle
            │   ├── SettingsActivity.kt        # Volume, Brilho, Proporção, Filtro, FPS, Combos, Testador de Controle
            │   ├── model/
            │   │   ├── GameSystem.kt          # 8 sistemas + aliases de pasta + cores 32-bit exatos + extensões
            │   │   └── GameEntry.kt           # Modelo de ROM descoberta
            │   ├── scanner/
            │   │   └── RomScanner.kt          # Scanner multi-volume (interno + USB), filtro BIOS/PS1, nomes amigáveis
            │   ├── launcher/
            │   │   └── RetroArchLauncher.kt   # Detecção ra32 + validação base cfg + Intent RetroActivityFuture
            │   ├── settings/
            │   │   └── LauncherSettings.kt    # SharedPreferences + merge seguro no retroarch.cfg oficial
            │   └── ui/
            │       ├── GameAdapter.kt         # BaseAdapter com ViewHolder (baixo GC)
            │       └── CoverLoader.kt         # Cache LRU 6 MB em RGB_565
            └── res/
                ├── drawable/                  # Seletores XML leves (foco TV de alto contraste)
                ├── drawable-nodpi/            # ic_palmeiras_pixel.png, ic_creator_avatar.png
                ├── drawable-xhdpi/            # tv_banner.png
                ├── mipmap-xhdpi/              # ic_launcher.png
                ├── layout/                    # activity_main.xml, activity_settings.xml, item_system.xml, item_game.xml
                └── values/                    # colors.xml, strings.xml, themes.xml
```

---

## 6. Detalhes Críticos de Integração (RetroArch 32-bit)

### Pacote & Versão Validada
- **APK oficial:** `RetroArch_ra32.apk` v`1.22.2_GIT` (`175,3 MB`, não versionado no commit Git por exceder o limite de 100 MB do GitHub; baixável via `scripts/download-retroarch-32bit.ps1`).
- **Metadados (`aapt2`):** `package='com.retroarch.ra32'`, `sdkVersion='16'`, `targetSdkVersion='28'`, `native-code='armeabi-v7a' 'x86'`.

### Intent disparada por `RetroArchLauncher.kt` (`v1.0.2`)
- **Component:** `com.retroarch.ra32 / com.retroarch.browser.retroactivity.RetroActivityFuture`
- **Flags:** `FLAG_ACTIVITY_NEW_TASK | FLAG_ACTIVITY_CLEAR_TOP | FLAG_ACTIVITY_CLEAR_TASK`
- **Extras:**
  - `ROM`: caminho absoluto da ROM (ex.: `/storage/XXXX-XXXX/ROMs/cps/dino.zip`)
  - `LIBRETRO`: `/data/data/com.retroarch.ra32/cores/<core>_libretro_android.so`
  - `CONFIGFILE`: `/storage/emulated/0/Android/data/com.retroarch.ra32/files/retroarch.cfg`
  - `DATADIR`: `/data/data/com.retroarch.ra32`
  - `APK`: `applicationInfo.sourceDir`
  - `SDCARD`: `/storage/emulated/0`
  - `EXTERNAL`: `/storage/emulated/0/Android/data/com.retroarch.ra32/files`
  - `IME`: teclado padrão do sistema
  - `REFRESH`: `"60"`

### Chaves gerenciadas por `LauncherSettings.kt` no `retroarch.cfg`
```ini
video_driver = "gl"
video_threaded = "false"
video_shader_enable = "false"
video_hard_sync = "false"
video_smooth = "false"                  # configurável em CONFIG
video_scale_integer = "false"           # configurável via Pixel Perfect
aspect_ratio_index = "0"                # 0=4:3, 1=16:9, 22=Core Auto
audio_driver = "opensl"
audio_latency = "64"
rewind_enable = "false"
run_ahead_enabled = "false"
input_overlay_enable = "false"
input_overlay_hide_in_menu = "true"
input_autodetect_enable = "true"
input_menu_toggle_gamepad_combo = "4"   # padrão: Start + Select (Menu Preliminar / Pausa)
input_quit_gamepad_combo = "3"          # padrão: L1 + R1 + Start + Select (Sair ao Launcher)
quit_press_twice = "false"
fps_show = "false"                      # configurável em CONFIG
```

---

## 7. Histórico de Testes Reais no Meoflix FLIXTER (Estado Atual)

1. **Instalação via pendrive USB `FAT32` (`E:\APKs\`):** funcionou perfeitamente (muito melhor do que baixar 175 MB no Chrome 76 da TV Box).
2. **ROM de teste validada:** `dino.zip` (*Cadillacs and Dinosaurs*, parent set CPS-1 de 4,1 MB com 28 arquivos completos) colocado em `ROMs/cps/dino.zip` — reconhecido corretamente pelo `RomScanner`.
3. **Problema #1 encontrado na `v1.0.0` (travamento ao abrir o jogo pelo Launcher):**
   - **Causa identificada:** `v1.0.0` apontava `CONFIGFILE` para um arquivo isolado (`RetroEmulator/retroarch-runtime.cfg`) sem diretórios internos do RetroArch + `video_threaded = "true"` na Mali-450 + ausência de `CLEAR_TOP | CLEAR_TASK`.
   - **Correção aplicada em `v1.0.1` / `v1.0.2`:** merge seguro direto no `retroarch.cfg` oficial, `video_threaded = "false"`, validação prévia da existência do `retroarch.cfg`, e flags `CLEAR_TOP | CLEAR_TASK`. **Pendente de re-teste em campo no Meoflix com a `v1.0.2`.**
4. **Problema #2 encontrado em campo (controle wireless não conectou):**
   - **Hipóteses em aberto:** (a) controle 2.4 GHz preso em modo XInput sem driver `xpad` no kernel Android 7.0 (precisa alternar para DirectInput/Android), ou (b) controle Bluetooth em uma Meoflix Flixter sem chip Bluetooth físico. **Pendente de teste com controle USB com fio na tela `CONFIG`.**

---

## 8. Pontos Específicos Sugeridos para Revisão Técnica (Claude / Code Review)

Ao analisar este repositório, vale focar especialmente nestes 6 pontos:

1. **Confiabilidade da abertura do RetroArch 1.22.2 no Android 7.0 (`RetroArchLauncher.kt` + `LauncherSettings.kt`):**
   - Verificar se existe algum caso em que o RetroArch 1.22.2 em Android 7.0 armazene `retroarch.cfg` em `/storage/emulated/0/RetroArch/config/retroarch.cfg` ou outro caminho diferente de `/storage/emulated/0/Android/data/com.retroarch.ra32/files/retroarch.cfg`.
   - Avaliar se passar `CONFIGFILE` + `LIBRETRO` quando o core ainda não foi baixado deve ser validado de alguma outra forma (lembrando que `/data/data/com.retroarch.ra32/cores/` não é legível pelo nosso app por sandbox do Android — `File.exists()` retornaria `false` mesmo se o core existir!).
   - Verificar se `FLAG_ACTIVITY_CLEAR_TASK` tem efeitos colaterais ou se `Intent` + `RetroActivityFuture` funciona melhor com outro conjunto de flags em Android 7.0.
2. **Acesso do RetroArch a ROMs em pendrive USB no Android 7.0:**
   - Confirmar se `RomScanner.kt` pode retornar caminhos em `/mnt/media_rw/...` (onde apps normais podem não ter permissão de leitura) em vez de `/storage/<UUID>/...` — verificar a ordem de prioridade em `discoverStorageRoots()`.
3. **Suporte a Controles (Gamepad USB / 2.4 GHz / Bluetooth / Teclado) em `MainActivity.kt` e `SettingsActivity.kt`:**
   - Verificar tratamento de eixos analógicos (`onGenericMotionEvent` — `AXIS_HAT_X` / `AXIS_HAT_Y` para controles cujo D-Pad envia eventos `MotionEvent` em vez de `KeyEvent`!!).
   - **Possível melhoria importante:** controles genéricos USB/wireless frequentemente reportam o D-Pad como `AXIS_HAT_X`/`AXIS_HAT_Y` em `MotionEvent` além de `KEYCODE_DPAD_*`, e o botão `A` às vezes vem como `KEYCODE_BUTTON_1` / `KEYCODE_BUTTON_2` em controles DirectInput baratos.
4. **Performance e RAM na Mali-450 (390 MB livres):**
   - Revisar `CoverLoader.kt`, `GameAdapter.kt` e `MainActivity.kt` quanto a vazamentos de memória, rotação/recriação de Activity e uso de threads.
5. **Alternativa de SO Dedicado (EmuELEC / Lakka via Pendrive USB):**
   - Avaliar se vale manter uma trilha paralela para boot em **EmuELEC** caso o bootloader do Meoflix Flixter (Amlogic S905W) esteja desbloqueado, para liberar ~750 MB de RAM e melhorar compatibilidade de controles 2.4 GHz (driver `xpad` completo no Linux!).
6. **Segurança e Manutenibilidade dos Scripts (`scripts/`):**
   - Revisar `serve-apks.py`, `prepare-usb.ps1`, `download-retroarch-32bit.ps1` e `deploy-adb.ps1` para eventuais edge cases no Windows PowerShell 5.1.
