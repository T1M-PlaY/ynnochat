# Проброс порта Ynnochat из WSL2 в Windows и правило firewall.
# Запускается из start-server.ps1 или вручную от имени администратора.
param(
    [int]$Port = 8080,
    [switch]$NoElevate
)

$ErrorActionPreference = 'Stop'
try {
    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    $OutputEncoding = [System.Text.Encoding]::UTF8
} catch { }

$isAdmin = ([Security.Principal.WindowsPrincipal] [Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
    [Security.Principal.WindowsBuiltInRole]::Administrator
)
if (-not $isAdmin -and -not $NoElevate) {
    Write-Host "Нужны права администратора — открываю окно с UAC…" -ForegroundColor Yellow
    $arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -Port $Port -NoElevate"
    Start-Process -FilePath 'powershell.exe' -ArgumentList $arguments -Verb RunAs
    exit 0
}
if (-not $isAdmin) {
    throw "Запустите этот скрипт от имени администратора."
}

$wslIp = ''
try {
    $wslIp = (wsl.exe -e hostname -I 2>$null).Trim().Split(" ")[0]
} catch { }
if ([string]::IsNullOrWhiteSpace($wslIp)) {
    throw "Не удалось определить IP WSL. Проверьте, что WSL2 запущен: wsl -e hostname -I"
}

Write-Host "WSL2: $wslIp" -ForegroundColor DarkGray

# Старое правило могло указывать на прежний IP WSL — заменяем его.
netsh interface portproxy delete v4tov4 listenport=$Port listenaddress=0.0.0.0 2>$null | Out-Null
netsh interface portproxy add v4tov4 listenport=$Port listenaddress=0.0.0.0 connectport=$Port connectaddress=$wslIp | Out-Null
if ($LASTEXITCODE -ne 0) {
    throw "netsh не смог создать проброс порта. Проверьте, что служба iphlpsvc запущена."
}

$ruleName = "Ynnochat $Port"
$rule = Get-NetFirewallRule -DisplayName $ruleName -ErrorAction SilentlyContinue
if (-not $rule) {
    New-NetFirewallRule -DisplayName $ruleName -Direction Inbound -Protocol TCP -LocalPort $Port `
        -Action Allow -Profile Any | Out-Null
    Write-Host "Правило firewall создано." -ForegroundColor Green
} else {
    Set-NetFirewallRule -DisplayName $ruleName -Enabled True -Action Allow | Out-Null
}

$ifIndex = (Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue |
    Sort-Object RouteMetric | Select-Object -First 1).InterfaceIndex
$lanIp = (Get-NetIPAddress -AddressFamily IPv4 -InterfaceIndex $ifIndex -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '169.254.*' } |
    Select-Object -First 1).IPAddress

Write-Host "Проброс порта настроен: Windows 0.0.0.0:$Port → WSL $wslIp`:$Port" -ForegroundColor Green
if ($lanIp) {
    Write-Host ""
    Write-Host "Адрес для телефона: http://${lanIp}:$Port" -ForegroundColor Cyan
    Write-Host "APK:                http://${lanIp}:$Port/download/Ynnochat.apk" -ForegroundColor Cyan
    Write-Host "Телефон должен быть в той же Wi-Fi сети." -ForegroundColor DarkGray
} else {
    Write-Host "LAN IP не найден. Проверьте Wi-Fi и ipconfig." -ForegroundColor Yellow
}
