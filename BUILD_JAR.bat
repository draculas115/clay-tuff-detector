@echo off
title Build Clay & Tuff Detector JAR (Minecraft 1.21.11)
cd /d "%~dp0"

echo [1/3] Kiem tra Java 21...
java -version
if %errorlevel% neq 0 (
    echo [LOI] Khong tim thay Java! Vui long cai dat JDK 21 truoc.
    pause
    exit /b 1
)

where gradle >nul 2>nul
if %errorlevel% neq 0 (
    echo [2/3] Dang tai Gradle 8.11.1 de build file .jar...
    if not exist ".gradle-bin\gradle-8.11.1\bin\gradle.bat" (
        mkdir ".gradle-bin" 2>nul
        powershell -Command "Invoke-WebRequest -Uri 'https://services.gradle.org/distributions/gradle-8.11.1-bin.zip' -OutFile '.gradle-bin\gradle.zip'"
        powershell -Command "Expand-Archive -Path '.gradle-bin\gradle.zip' -DestinationPath '.gradle-bin' -Force"
    )
    set "GRADLE_CMD=.gradle-bin\gradle-8.11.1\bin\gradle.bat"
) else (
    echo [2/3] Su dung Gradle co san tren may...
    set "GRADLE_CMD=gradle"
)

echo [3/3] Dang bien dich va dong goi file .jar...
call "%GRADLE_CMD%" build

if %errorlevel% equ 0 (
    echo.
    echo ========================================================
    echo THANH CONG! File .jar nam tai:
    echo %~dp0build\libs\clay-tuff-detector-1.0.0.jar
    echo ========================================================
) else (
    echo.
    echo [LOI] Qua trinh build that bai. Kiem tra ket noi mang va JDK 21.
)
pause
