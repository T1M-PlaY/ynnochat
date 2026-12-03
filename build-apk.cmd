@echo off
setlocal
set "ROOT=%~dp0"
set "JAVA_HOME=%ROOT%tools\jdk\jdk-17.0.21.1+2"
set "ANDROID_HOME=%ROOT%tools\android-sdk"
set "ANDROID_SDK_ROOT=%ROOT%tools\android-sdk"
set "GRADLE_USER_HOME=%ROOT%.gradle"
set "LOG=%ROOT%build-release.log"
call "%ROOT%tools\gradle\gradle-8.9\bin\gradle.bat" -p "%ROOT%android" :app:assembleRelease --no-daemon --console=plain > "%LOG%" 2>&1
set "RC=%ERRORLEVEL%"
>>"%LOG%" echo EXIT=%RC%
if not "%RC%"=="0" (
    echo.
    echo Сборка не удалась. Подробности: %LOG%
    exit /b %RC%
)
echo.
echo Готово: android\app\build\outputs\apk\release\app-release.apk
endlocal
