@echo off
title Build LiarsBarMC v2.1.0 (Purpur 1.21.11)
echo ======================================================
echo   Building LiarsBarMC v2.1.0 + Resource Pack + Tests
echo ======================================================
echo.

where java >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Java / JDK 21 belum terpasang di PATH!
    echo Silakan instal Eclipse Temurin JDK 21 lalu coba lagi.
    pause
    exit /b 1
)

where gradle >nul 2>nul
if errorlevel 1 (
    echo [ERROR] Gradle belum terpasang di PATH!
    echo Alternatif cepat tanpa instal Gradle:
    echo Upload folder ini ke GitHub, lalu buka tab Actions untuk download file .jar otomatis.
    pause
    exit /b 1
)

gradle test build packResourcePack --no-daemon
if errorlevel 1 (
    echo.
    echo [GAGAL] Build gagal. Periksa log error di atas.
    pause
    exit /b 1
)

echo.
echo ======================================================
echo   SUKSES! File siap pakai:
echo   - Plugin JAR   : build\libs\LiarsBarMC-2.1.0.jar
echo   - ResourcePack : build\distributions\LiarsBarPack-2.1.0.zip
echo ======================================================
pause
