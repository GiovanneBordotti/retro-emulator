param(
    [string]$Version = ""
)

$ErrorActionPreference = "Stop"
$RepoRoot = Split-Path -Parent $PSScriptRoot
$DistDir = Join-Path $RepoRoot "dist"
New-Item -ItemType Directory -Force -Path $DistDir | Out-Null

if ([string]::IsNullOrWhiteSpace($Version)) {
    Write-Host "Consultando ultima versao estavel do RetroArch no Libretro Buildbot..." -ForegroundColor Cyan
    $indexHtml = (Invoke-WebRequest -Uri "https://buildbot.libretro.com/stable/" -UseBasicParsing).Content
    $matches = [regex]::Matches($indexHtml, 'href="(?:/stable/)?([0-9]+\.[0-9]+(?:\.[0-9]+)?)/"')
    $versions = $matches | ForEach-Object { $_.Groups[1].Value } | Sort-Object -Unique {
        $parts = $_.Split('.')
        [version]::new(
            [int]$parts[0],
            [int]$parts[1],
            $(if ($parts.Length -ge 3) { [int]$parts[2] } else { 0 })
        )
    }
    if (-not $versions -or $versions.Count -eq 0) {
        throw "Nao foi possivel identificar a versao estavel automaticamente. Informe manualmente com -Version (ex: -Version 1.19.1)."
    }
    $Version = $versions[-1]
}

$DownloadUrl = "https://buildbot.libretro.com/stable/$Version/android/RetroArch_ra32.apk"
$OutputFile = Join-Path $DistDir "RetroArch_ra32.apk"

Write-Host "Baixando RetroArch $Version (32-bit armeabi-v7a)..." -ForegroundColor Cyan
Write-Host "URL: $DownloadUrl"
curl.exe -fSL $DownloadUrl -o $OutputFile

if (-not (Test-Path $OutputFile)) {
    throw "Falha ao baixar RetroArch_ra32.apk."
}

$sizeMb = [math]::Round((Get-Item $OutputFile).Length / 1MB, 1)
Write-Host "Download concluido: $OutputFile ($sizeMb MB)" -ForegroundColor Green
Write-Host "Agora rode 'python .\scripts\serve-apks.py' para transferir para o Meoflix pela rede." -ForegroundColor Yellow
