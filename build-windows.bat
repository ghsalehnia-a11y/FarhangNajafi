@echo off
echo ============================================
echo   Farhang Najafi - Windows Desktop Builder
echo ============================================
echo.
where gradle >nul 2>nul
if %ERRORLEVEL% NEQ 0 (
    echo [ERROR] Gradle not found in PATH.
    echo Please open this folder in IntelliJ IDEA / Android Studio OR install Gradle 8.9 + JDK 17.
    pause
    exit /b 1
)

echo Building Windows EXE and MSI installers...
call gradle :composeApp:packageExe :composeApp:packageMsi
if %ERRORLEVEL% EQU 0 (
    echo.
    echo [SUCCESS] Windows installers generated at:
    echo   composeApp\build\compose\binaries\main\exe\
    echo   composeApp\build\compose\binaries\main\msi\
) else (
    echo [ERROR] Build failed. Ensure JDK 17+ and WiX Toolset 3.x are installed.
)
pause
