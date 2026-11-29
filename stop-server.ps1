# Остановка сервера Ynnochat в WSL.
$ErrorActionPreference = 'Stop'
try {
    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    $OutputEncoding = [System.Text.Encoding]::UTF8
} catch { }

$hasService = $false
try {
    $units = (wsl -e systemctl list-unit-files ynnochat.service 2>$null) -join "`n"
    $hasService = $units -match 'ynnochat\.service'
} catch { }

if ($hasService) {
    wsl -u root -e systemctl stop ynnochat
    Write-Host "Служба ynnochat остановлена." -ForegroundColor Green
} else {
    wsl -e bash /mnt/d/Ynnochat/server/scripts/stop.sh
}
