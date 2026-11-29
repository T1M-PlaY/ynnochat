# Запуск Ynnochat из Windows: служба в WSL2 + проброс порта для телефона.
$ErrorActionPreference = 'Stop'
try {
    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    $OutputEncoding = [System.Text.Encoding]::UTF8
} catch { }

$port = 8080
$root = Split-Path -Parent $MyInvocation.MyCommand.Path

Write-Host "Запускаю сервер в WSL…" -ForegroundColor Green

$hasService = $false
try {
    $units = (wsl -e systemctl list-unit-files ynnochat.service 2>$null) -join "`n"
    $hasService = $units -match 'ynnochat\.service'
} catch { }

if ($hasService) {
    wsl -u root -e systemctl start ynnochat 2>$null | Out-Null
} else {
    wsl -e bash /mnt/d/Ynnochat/server/scripts/start.sh
}

$healthy = $false
for ($i = 0; $i -lt 30; $i++) {
    try {
        $health = Invoke-RestMethod -Uri "http://127.0.0.1:$port/api/v1/health" -TimeoutSec 2
        if ($health.ok) { $healthy = $true; break }
    } catch { }
    Start-Sleep -Milliseconds 500
}
if (-not $healthy) {
    Write-Host "Сервер не ответил. Логи: wsl -u root journalctl -u ynnochat -n 50" -ForegroundColor Red
    exit 1
}
Write-Host "Сервер отвечает на порту $port." -ForegroundColor Green

$wslIp = (wsl -e hostname -I).Trim().Split(" ")[0]
if (-not $wslIp) { throw "Не удалось определить IP WSL" }

$isAdmin = ([Security.Principal.WindowsPrincipal] [Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
if ($isAdmin) {
    netsh interface portproxy delete v4tov4 listenport=$port listenaddress=0.0.0.0 2>$null | Out-Null
    netsh interface portproxy add v4tov4 listenport=$port listenaddress=0.0.0.0 connectport=$port connectaddress=$wslIp | Out-Null
    if (-not (Get-NetFirewallRule -DisplayName "Ynnochat $port" -ErrorAction SilentlyContinue)) {
        New-NetFirewallRule -DisplayName "Ynnochat $port" -Direction Inbound -Protocol TCP -LocalPort $port -Action Allow -Profile Any | Out-Null
    }
    Write-Host "Проброс порта настроен (WSL $wslIp)." -ForegroundColor Green
} else {
    Write-Host ""
    Write-Host "Для доступа с телефона запустите один раз от администратора:" -ForegroundColor Yellow
    Write-Host "  powershell -ExecutionPolicy Bypass -File `"$root\tools\setup-lan.ps1`"" -ForegroundColor Yellow
}

$ifIndex = (Get-NetRoute -DestinationPrefix '0.0.0.0/0' | Sort-Object RouteMetric | Select-Object -First 1).InterfaceIndex
$lanIp = (Get-NetIPAddress -AddressFamily IPv4 -InterfaceIndex $ifIndex -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '169.254.*' } |
    Select-Object -First 1).IPAddress
if ($lanIp) {
    Write-Host ""
    Write-Host "Адрес сервера для приложения:" -ForegroundColor Cyan
    Write-Host "  http://${lanIp}:$port" -ForegroundColor White
    Write-Host "Скачать APK: http://${lanIp}:$port/download/Ynnochat.apk" -ForegroundColor White
}
