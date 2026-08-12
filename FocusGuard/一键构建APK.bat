@echo off
chcp 65001 >nul
echo ============================================================
echo   专注卫士 (FocusGuard) 一键构建脚本
echo ============================================================
echo.

:: 检查 JDK
where java >nul 2>&1
if %errorlevel% neq 0 (
    echo [!] 未找到 Java/JDK，正在下载安装...
    echo     请稍候，这可能需要几分钟...
    echo.
    
    :: 使用 winget 安装 JDK 17
    winget install --id Microsoft.OpenJDK.17 --silent --accept-package-agreements --accept-source-agreements
    if %errorlevel% neq 0 (
        echo [!] winget 安装失败，尝试直接下载...
        powershell -Command "Invoke-WebRequest -Uri 'https://aka.ms/download-jdk/microsoft-jdk-17.0.9-windows-x64.msi' -OutFile '%TEMP%\jdk17.msi'"
        msiexec /i "%TEMP%\jdk17.msi" /quiet /norestart
    )
    
    :: 刷新环境变量
    for /f "tokens=2*" %%i in ('reg query "HKLM\SOFTWARE\Microsoft\Windows\CurrentVersion\App Paths\java.exe" /v "" 2^>nul') do set JAVA_EXE=%%j
    if not defined JAVA_EXE (
        for /f "delims=" %%i in ('dir /b /s "%ProgramFiles%\Microsoft" 2^>nul ^| findstr "java.exe"') do set JAVA_EXE=%%i
    )
    
    echo.
    echo [*] 请重新打开此脚本（JDK 安装完成后需要重启命令提示符）
    pause
    exit /b
)

echo [✓] 找到 Java:
java -version 2>&1 | head -1
echo.

:: 检查 Android SDK
set SDK_PATH=%LOCALAPPDATA%\Android\Sdk
if not exist "%SDK_PATH%" (
    echo [*] 未找到 Android SDK，正在下载命令行工具...
    echo     这需要约 500MB 下载量，请确保网络通畅
    echo.
    
    powershell -Command "Invoke-WebRequest -Uri 'https://dl.google.com/android/repository/commandlinetools-win-10406996_latest.zip' -OutFile '%TEMP%\cmdtools.zip'"
    
    mkdir "%SDK_PATH%\cmdline-tools" 2>nul
    powershell -Command "Expand-Archive -Path '%TEMP%\cmdtools.zip' -DestinationPath '%SDK_PATH%\cmdline-tools\'"
    rename "%SDK_PATH%\cmdline-tools\cmdline-tools" "latest" 2>nul
    
    echo.
    echo [*] 安装 Android 平台工具...
    "%SDK_PATH%\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="%SDK_PATH%" "platform-tools" "platforms;android-34" "build-tools;34.0.0" --licenses < "%~dp0accept_licenses.txt" 2>nul
    
    :: 自动接受所有 license
    echo y | "%SDK_PATH%\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="%SDK_PATH%" --licenses
    echo y | "%SDK_PATH%\cmdline-tools\latest\bin\sdkmanager.bat" --sdk_root="%SDK_PATH%" "platform-tools" "platforms;android-34" "build-tools;34.0.0"
)

echo [✓] Android SDK 路径: %SDK_PATH%
echo.

:: 设置 ANDROID_HOME
set ANDROID_HOME=%SDK_PATH%
set ANDROID_SDK_ROOT=%SDK_PATH%

:: 开始构建
echo [*] 开始构建 APK...
echo     (第一次构建需要下载 Gradle，约 200MB，请耐心等待)
echo.

call gradlew.bat assembleDebug --no-daemon 2>&1

if %errorlevel% equ 0 (
    echo.
    echo ============================================================
    echo   ✅ 构建成功！
    echo.
    echo   APK 位置：
    echo   %~dp0app\build\outputs\apk\debug\app-debug.apk
    echo.
    echo   将此文件传输到手机安装即可
    echo ============================================================
    
    :: 打开 APK 所在文件夹
    explorer /select,"%~dp0app\build\outputs\apk\debug\app-debug.apk"
) else (
    echo.
    echo ============================================================
    echo   ❌ 构建失败，请查看上方错误信息
    echo ============================================================
)

pause
