@echo off
set "JAVA_HOME=D:\Ynnochat\tools\jdk\jdk-17.0.21.1+2"
set "ANDROID_HOME=D:\Ynnochat\tools\android-sdk"
set "ANDROID_SDK_ROOT=D:\Ynnochat\tools\android-sdk"
set "GRADLE_USER_HOME=D:\Ynnochat\.gradle"
call "D:\Ynnochat\tools\gradle\gradle-8.9\bin\gradle.bat" -p "D:\Ynnochat\android" :app:assembleRelease --no-daemon --console=plain > "D:\Ynnochat\build-release.log" 2>&1
echo EXIT=%ERRORLEVEL%>> "D:\Ynnochat\build-release.log"
