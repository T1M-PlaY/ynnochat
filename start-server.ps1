# Запуск Ynnochat из Windows: сервер в WSL2 + проброс порта для телефона.
#
# Обычный запуск (двойной щелчок по start-server.cmd):
#   - проверяет WSL2 и Node.js;
#   - при первом запуске ставит зависимости;
#   - запускает systemd-службу (или обычный процесс);
#   - настраивает проброс порта и firewall, если запущено от администратора.
#
# Параметры:
#   -Port 8080     порт сервера
#   -Lan           настроить доступ с телефона по локальной сети
#   -NoElevate     не запрашивать права администратора автоматически
#   -NoPause       не ждать Enter при ошибке
param(
    [int]$Port = 8080,
    [switch]$Lan,
    [switch]$NoElevate,
    [switch]$NoPause
)

$ErrorActionPreference = 'Stop'
try {
    [Console]::OutputEncoding = [System.Text.Encoding]::UTF8
    $OutputEncoding = [System.Text.Encoding]::UTF8
} catch { }

$root = Split-Path -Parent $MyInvocation.MyCommand.Path
$isAdmin = ([Security.Principal.WindowsPrincipal] [Security.Principal.WindowsIdentity]::GetCurrent()).IsInRole(
    [Security.Principal.WindowsBuiltInRole]::Administrator
)

function Stop-WithMessage([string]$Message) {
    Write-Host ""
    Write-Host $Message -ForegroundColor Red
    Write-Host ""
    if (-not $NoPause -and $Host.Name -eq 'ConsoleHost') {
        Read-Host "Нажмите Enter, чтобы закрыть окно"
    }
    exit 1
}

# Проброс порта требует администратора. Для обычного запуска из проводника
# поднимаем себя заново с UAC — это единственный запрос прав. После этого
# продолжаем в текущем окне, чтобы напечатать адрес для телефона: окно с
# повышенными правами закрывается сразу после настройки.
$lanConfigured = $false
if ($Lan -and -not $isAdmin -and -not $NoElevate) {
    Write-Host "Для доступа с телефона нужны права администратора (проброс порта)." -ForegroundColor Yellow
    $arguments = "-NoProfile -ExecutionPolicy Bypass -File `"$PSCommandPath`" -Port $Port -Lan -NoElevate"
    try {
        Start-Process -FilePath 'powershell.exe' -ArgumentList $arguments -Verb RunAs -Wait
        $proxy = (netsh interface portproxy show v4tov4 2>$null) -join "`n"
        $lanConfigured = $proxy -match "0\.0\.0\.0\s+$Port"
    } catch {
        Write-Host "Права не получены. Продолжаю без проброса порта." -ForegroundColor Yellow
    }
}

if (-not (Get-Command wsl.exe -ErrorAction SilentlyContinue)) {
    Stop-WithMessage @"
WSL2 не найден. Установите его один раз (нужны права администратора):

  wsl --install -d Ubuntu
  wsl --update

После перезагрузки откройте Ubuntu, создайте пользователя и запустите
start-server.cmd снова. Подробно: docs\WSL2.md
"@
}

# Проверяем, что WSL действительно отвечает, а не просто установлен.
$wslWorks = $false
try {
    wsl.exe -e true *> $null
    $wslWorks = ($LASTEXITCODE -eq 0)
} catch { }
if (-not $wslWorks) {
    Stop-WithMessage @"
WSL не запускается. Проверьте:

  wsl --status
  wsl -l -v

Если дистрибутива нет: wsl --install -d Ubuntu
Если WSL1: wsl --set-version Ubuntu 2
"@
}

# Путь к проекту внутри WSL. wslpath сам преобразует D:\Ynnochat в /mnt/d/Ynnochat.
$wslRoot = ''
try {
    $wslRoot = (wsl.exe -e wslpath -a "$root" 2>$null | Select-Object -First 1).Trim()
} catch { }
if ([string]::IsNullOrWhiteSpace($wslRoot)) {
    Stop-WithMessage "Не удалось определить путь проекта внутри WSL. Проверьте, что диск доступен: wsl -e ls /mnt/d"
}

Write-Host "Проект в WSL: $wslRoot" -ForegroundColor DarkGray

# Node.js и зависимости — только при первом запуске или после переноса папки.
$nodePath = ''
try {
    $nodePath = (wsl.exe -e bash -lc 'export PATH="$HOME/.local/bin:$PATH"; command -v node' 2>$null | Select-Object -First 1).Trim()
} catch { }
if ([string]::IsNullOrWhiteSpace($nodePath)) {
    Write-Host "Первый запуск: устанавливаю Node.js в WSL (это займёт минуту)…" -ForegroundColor Cyan
    wsl.exe -e bash "$wslRoot/server/scripts/install-node.sh"
    if ($LASTEXITCODE -ne 0) { Stop-WithMessage "Не удалось установить Node.js. Смотрите вывод выше." }
}

$hasModules = $false
try {
    $answer = (wsl.exe -e bash -lc "test -d '$wslRoot/server/node_modules' && echo yes || echo no" 2>$null | Select-Object -First 1).Trim()
    $hasModules = ($answer -eq 'yes')
} catch { }
if (-not $hasModules) {
    Write-Host "Устанавливаю зависимости сервера…" -ForegroundColor Cyan
    wsl.exe -e bash "$wslRoot/server/scripts/setup.sh"
    if ($LASTEXITCODE -ne 0) { Stop-WithMessage "Не удалось установить зависимости сервера." }
}

# systemd в WSL включается через /etc/wsl.conf. Если его нет — используем start.sh.
$hasSystemd = $false
try {
    $state = (wsl.exe -e bash -lc 'systemctl is-system-running 2>/dev/null || true' 2>$null | Select-Object -First 1).Trim()
    $hasSystemd = ($state -in @('running', 'degraded', 'starting'))
} catch { }

$hasService = $false
if ($hasSystemd) {
    try {
        $units = (wsl.exe -e systemctl list-unit-files ynnochat.service 2>$null) -join "`n"
        $hasService = $units -match 'ynnochat\.service'
    } catch { }
}

Write-Host "Запускаю сервер…" -ForegroundColor Green
if ($hasService) {
    wsl.exe -u root -e systemctl start ynnochat 2>$null | Out-Null
} else {
    wsl.exe -e bash "$wslRoot/server/scripts/start.sh"
}
if ($LASTEXITCODE -ne 0) {
    Write-Host "Служба не запустилась, пробую обычный процесс…" -ForegroundColor Yellow
    wsl.exe -e bash "$wslRoot/server/scripts/start.sh"
}

$healthy = $false
for ($i = 0; $i -lt 40; $i++) {
    try {
        $health = Invoke-RestMethod -Uri "http://127.0.0.1:$Port/api/v1/health" -TimeoutSec 2
        if ($health.ok) { $healthy = $true; break }
    } catch { }
    Start-Sleep -Milliseconds 500
}

if (-not $healthy) {
    Write-Host ""
    Write-Host "Сервер не ответил на порту $Port. Последние строки лога:" -ForegroundColor Red
    if ($hasService) {
        wsl.exe -u root -e journalctl -u ynnochat -n 30 --no-pager
    } else {
        wsl.exe -e bash -lc "tail -n 30 '$wslRoot/server/logs/server.log' 2>/dev/null || true"
    }
    Stop-WithMessage "Проверьте ошибку выше. Частые причины: занятый порт, нет Node.js, сломан systemd."
}

Write-Host "Сервер отвечает: http://127.0.0.1:$Port (версия $($health.version))" -ForegroundColor Green

if ($Lan) {
    if ($isAdmin) {
        $lanScript = Join-Path $root 'setup-lan.ps1'
        if (Test-Path $lanScript) {
            try {
                & $lanScript -Port $Port -NoElevate
            } catch {
                Write-Host "Не удалось настроить проброс порта: $($_.Exception.Message)" -ForegroundColor Yellow
            }
        } else {
            Write-Host "setup-lan.ps1 не найден — пропускаю проброс порта." -ForegroundColor Yellow
        }
    } elseif (-not $lanConfigured) {
        Write-Host ""
        Write-Host "Проброс порта не настроен (нет прав администратора)." -ForegroundColor Yellow
        Write-Host "Запустите один раз от имени администратора:" -ForegroundColor Yellow
        Write-Host "  powershell -ExecutionPolicy Bypass -File `"$root\setup-lan.ps1`" -Port $Port" -ForegroundColor White
    }
}

$wslIp = ''
try {
    $wslIp = (wsl.exe -e hostname -I 2>$null).Trim().Split(" ")[0]
} catch { }

$ifIndex = (Get-NetRoute -DestinationPrefix '0.0.0.0/0' -ErrorAction SilentlyContinue |
    Sort-Object RouteMetric | Select-Object -First 1).InterfaceIndex
$lanIp = (Get-NetIPAddress -AddressFamily IPv4 -InterfaceIndex $ifIndex -ErrorAction SilentlyContinue |
    Where-Object { $_.IPAddress -notlike '169.254.*' } |
    Select-Object -First 1).IPAddress

$apk = Join-Path $root 'android\app\build\outputs\apk\release\app-release.apk'
Write-Host ""
Write-Host "Локально:  http://127.0.0.1:$Port" -ForegroundColor White
if ($lanIp) {
    Write-Host "С телефона: http://${lanIp}:$Port" -ForegroundColor Cyan
    if (Test-Path $apk) {
        Write-Host "APK:        http://${lanIp}:$Port/download/Ynnochat.apk" -ForegroundColor Cyan
    }
} else {
    Write-Host "LAN IP не найден. Проверьте подключение к Wi-Fi." -ForegroundColor Yellow
}
if ($wslIp) { Write-Host "WSL IP:     $wslIp" -ForegroundColor DarkGray }
if (-not (Test-Path $apk)) {
    Write-Host ""
    Write-Host "APK ещё не собран. Соберите его командой build-apk.cmd." -ForegroundColor Yellow
}
Write-Host ""
Write-Host "Остановить: stop-server.ps1" -ForegroundColor DarkGray
