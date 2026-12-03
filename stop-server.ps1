# Остановка сервера Ynnochat в WSL2.
param([switch]$NoPause)

$ErrorActionPreference = 'Stop'
try {
    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    $OutputEncoding = [System.Text.Encoding]::UTF8
} catch { }

$root = Split-Path -Parent $MyInvocation.MyCommand.Path

function Stop-WithMessage([string]$Message) {
    Write-Host $Message -ForegroundColor Red
    if (-not $NoPause -and $Host.Name -eq 'ConsoleHost') { Read-Host "Нажмите Enter, чтобы закрыть окно" }
    exit 1
}

if (-not (Get-Command wsl.exe -ErrorAction SilentlyContinue)) {
    Stop-WithMessage "WSL2 не найден."
}

$wslRoot = ''
try {
    $wslRoot = (wsl.exe -e wslpath -a "$root" 2>$null | Select-Object -First 1).Trim()
} catch { }
if ([string]::IsNullOrWhiteSpace($wslRoot)) {
    Stop-WithMessage "Не удалось определить путь проекта внутри WSL."
}

$hasService = $false
try {
    $units = (wsl.exe -e systemctl list-unit-files ynnochat.service 2>$null) -join "`n"
    $hasService = $units -match 'ynnochat\.service'
} catch { }

if ($hasService) {
    wsl.exe -u root -e systemctl stop ynnochat 2>$null | Out-Null
    Write-Host "Служба ynnochat остановлена." -ForegroundColor Green
} else {
    wsl.exe -e bash "$wslRoot/server/scripts/stop.sh"
}
