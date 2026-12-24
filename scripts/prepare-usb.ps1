param(
    [Parameter(Mandatory = $true)]
    [ValidatePattern("^[A-Za-z]$")]
    [string]$DriveLetter
)

$ErrorActionPreference = "Stop"
$DriveRoot = "${DriveLetter}:\"

if (-not (Test-Path $DriveRoot)) {
    throw "Unidade $DriveRoot nao encontrada. Conecte o pendrive USB e verifique a letra da unidade."
}

$RepoRoot = Split-Path -Parent $PSScriptRoot
$RomsRoot = Join-Path $DriveRoot "ROMs"
$Systems = @("cps", "neogeo", "arcade", "ps1", "snes", "megadrive", "gba", "nes", "atari2600")

Write-Host "Preparando estrutura de pastas em $RomsRoot ..." -ForegroundColor Cyan

foreach ($sys in $Systems) {
    New-Item -ItemType Directory -Force -Path (Join-Path $RomsRoot $sys) | Out-Null
    New-Item -ItemType Directory -Force -Path (Join-Path $RomsRoot "covers\$sys") | Out-Null
}

$ConfigDestDir = Join-Path $RomsRoot "config"
New-Item -ItemType Directory -Force -Path $ConfigDestDir | Out-Null

$CfgSource = Join-Path $RepoRoot "configs\retroarch\retroarch-meoflix-s905w.cfg"
if (Test-Path $CfgSource) {
    Copy-Item -Force $CfgSource (Join-Path $ConfigDestDir "retroarch-meoflix-s905w.cfg")
    Write-Host "Configuracao otimizada copiada para $ConfigDestDir" -ForegroundColor Green
}

$LocalCovers = Join-Path $RepoRoot "ROMs\covers"
if (Test-Path $LocalCovers) {
    Copy-Item -Recurse -Force (Join-Path $LocalCovers "*") (Join-Path $RomsRoot "covers")
    $coverCount = (Get-ChildItem (Join-Path $RomsRoot "covers") -Recurse -File).Count
    Write-Host "Capas copiadas para o pendrive: $coverCount arquivos" -ForegroundColor Green
}

$ReadmeText = @"
ESTRUTURA DE ROMS — RETRO EMULATOR (MEOFLIX FLIXTER)
====================================================

Coloque seus jogos nas pastas correspondentes:
- ROMs\cps        -> Street Fighter II, Alpha 1/2/3, SF III 3rd Strike, Marvel vs Capcom (.zip)
- ROMs\neogeo     -> Metal Slug 1, 2, X, 3, 4, 5 (.zip) + arquivo BIOS neogeo.zip
- ROMs\arcade     -> Mortal Kombat 1, 2, 3, UMK3 e arcades MAME 2003-Plus (.zip)
- ROMs\ps1        -> Mortal Kombat Trilogy, MK4 e classicos PS1 (.chd, .pbp ou .cue+.bin)
- ROMs\snes       -> Super Nintendo (.sfc, .smc, .zip)
- ROMs\megadrive  -> Mega Drive (.md, .bin, .gen, .zip)
- ROMs\gba        -> Game Boy Advance (.gba, .zip)
- ROMs\nes        -> Nintendinho (.nes, .zip)
- ROMs\atari2600  -> Atari 2600: Enduro, River Raid, Pitfall! (.a26, .bin, .zip)

CAPAS OPCIONAIS:
- Coloque imagens .jpg, .png ou .webp com o MESMO nome do arquivo da ROM dentro de:
  ROMs\covers\<sistema>\
  Exemplo: ROMs\neogeo\mslug3.zip  ->  ROMs\covers\neogeo\mslug3.jpg
"@

Set-Content -Path (Join-Path $RomsRoot "LEIA-ME.txt") -Value $ReadmeText -Encoding UTF8

Write-Host "Pendrive pronto! Pastas criadas em $RomsRoot" -ForegroundColor Green
