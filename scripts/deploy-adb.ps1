param(
    [Parameter(Mandatory = $true)]
    [string]$DeviceIp,
    [int]$Port = 5555
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot

$Adb = Get-Command adb -ErrorAction SilentlyContinue | Select-Object -ExpandProperty Source
if (-not $Adb) {
    $SdkAdb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
    if (Test-Path $SdkAdb) { $Adb = $SdkAdb }
}
if (-not $Adb) {
    throw "ADB nao encontrado. Instale Android SDK platform-tools."
}

$Target = "${DeviceIp}:${Port}"
Write-Host "Conectando via ADB em $Target ..." -ForegroundColor Cyan
& $Adb connect $Target

Write-Host "`n--- Hardware do dispositivo ---" -ForegroundColor Cyan
& $Adb -s $Target shell "getprop ro.product.model; getprop ro.build.version.release; getprop ro.product.cpu.abilist; cat /proc/meminfo | head -n 3"

$RaApk = Join-Path $RepoRoot "dist\RetroArch_ra32.apk"
if (Test-Path $RaApk) {
    Write-Host "`nInstalando RetroArch 32-bit..." -ForegroundColor Cyan
    & $Adb -s $Target install -r $RaApk
}

$LauncherApk = Join-Path $RepoRoot "launcher\app\build\outputs\apk\release\app-release.apk"
if (-not (Test-Path $LauncherApk)) {
    $LauncherApk = Join-Path $RepoRoot "launcher\app\build\outputs\apk\debug\app-debug.apk"
}
if (Test-Path $LauncherApk) {
    Write-Host "`nInstalando Retro Emulator Launcher..." -ForegroundColor Cyan
    & $Adb -s $Target install -r $LauncherApk
}

$CfgPath = Join-Path $RepoRoot "configs\retroarch\retroarch-meoflix-s905w.cfg"
if (Test-Path $CfgPath) {
    Write-Host "`nEnviando retroarch-meoflix-s905w.cfg..." -ForegroundColor Cyan
    & $Adb -s $Target shell "mkdir -p /storage/emulated/0/Android/data/com.retroarch.ra32/files"
    & $Adb -s $Target push $CfgPath "/storage/emulated/0/Android/data/com.retroarch.ra32/files/retroarch-meoflix-s905w.cfg"
}

Write-Host "`nDeploy concluido!" -ForegroundColor Green
