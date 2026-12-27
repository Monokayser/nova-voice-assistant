@echo off
setlocal EnableExtensions
title Install Nova
set "HERE=%~dp0"
set "LOG=%HERE%install-result.txt"
set "OUT=%TEMP%\nova-install-out.txt"
set "ADB=adb.exe"
if exist "%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe" set "ADB=%LOCALAPPDATA%\Android\Sdk\platform-tools\adb.exe"
if exist "%ANDROID_HOME%\platform-tools\adb.exe" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
set "SDK="
rem A copy of the source code names its own Android SDK here.
if exist "%HERE%local.properties" for /f "usebackq tokens=1,* delims==" %%a in ("%HERE%local.properties") do (
  if "%%a"=="sdk.dir" set "SDK=%%b"
)
if defined SDK set "SDK=%SDK:\:=:%"
if defined SDK set "SDK=%SDK:/=\%"
if defined SDK set "SDK=%SDK:\\=\%"
if defined SDK if exist "%SDK%\platform-tools\adb.exe" set "ADB=%SDK%\platform-tools\adb.exe"
if exist "%HERE%platform-tools\adb.exe" set "ADB=%HERE%platform-tools\adb.exe"
if defined NOVA_ADB set "ADB=%NOVA_ADB%"

echo.
echo   Nova, installed from this computer
echo.
set "FULL="
set "STANDARD="
rem The newest of each, by date.
for /f "delims=" %%f in ('dir /b /od "%HERE%Nova-*.apk" 2^>nul') do (
  echo %%f| findstr /i /c:"-full.apk" >nul && set "FULL=%%f" || set "STANDARD=%%f"
)
if not defined FULL (
  echo   Nova-...-full.apk is missing. Keep it in the same folder as this file.
  goto end
)
call "%ADB%" version >nul 2>&1
if errorlevel 1 (
  echo   This needs Google's "platform-tools" ^(adb^), which is not on this computer.
  echo   Get it from https://developer.android.com/tools/releases/platform-tools
  goto end
)

echo   On the phone:
echo     1. Settings ^> About phone: tap "Build number" seven times.
echo     2. Settings ^> Developer options: turn on "USB debugging".
echo        Xiaomi, Redmi and Poco: also turn on "Install via USB".
echo        Samsung: if it will not turn on, see Auto Blocker in the installation guide.
echo     3. Connect the phone to this computer with a USB cable.
echo     4. Tap "Allow" when the phone asks about USB debugging.
echo.
if not "%~1"=="/now" pause

set "FOUND="
set "WAITING="
rem Started on its own first, so that it does not keep hold of the file written next.
call "%ADB%" start-server >nul 2>&1
call "%ADB%" devices > "%OUT%" 2>&1
for /f "usebackq skip=1 tokens=1,2" %%a in ("%OUT%") do (
  if "%%b"=="device" set "FOUND=1"
  if "%%b"=="unauthorized" set "WAITING=1"
)
if defined FOUND goto install
if defined WAITING (
  echo   The phone is connected but has not said yes. Unlock it, tap "Allow", then run this again.
) else (
  echo   No phone found. Check the cable and "USB debugging", then run this again.
)
goto end

:install
echo   Installing. Keep the phone unlocked, and tap "Install" if it asks.
echo.
> "%LOG%" echo Nova install result
for %%p in (ro.product.manufacturer ro.product.model ro.build.version.release ro.product.cpu.abilist) do (
  >> "%LOG%" echo %%p:
  call "%ADB%" shell getprop %%p >> "%LOG%" 2>&1
)
>> "%LOG%" echo Nova already on the phone:
call "%ADB%" shell "dumpsys package app.nova.assistant | grep versionName" >> "%LOG%" 2>&1

call :try "%FULL%"
if defined DONE goto done
if defined STANDARD (
  echo   The phone refused the full version. Trying the standard one.
  echo.
  call :try "%STANDARD%"
)
if defined DONE goto done

echo   The phone refused Nova. It said:
echo.
type "%OUT%"
echo.
findstr /c:"UPDATE_INCOMPATIBLE" "%OUT%" >nul && echo   A different Nova is already there. Uninstall it on the phone, then run this again. Its notes will be lost.
findstr /c:"INSUFFICIENT_STORAGE" "%OUT%" >nul && echo   The phone is full. Free about 300 MB, then run this again.
findstr /c:"USER_RESTRICTED" "%OUT%" >nul && echo   The phone did not get a yes. Turn on "Install via USB" in Developer options, then tap "Install" when it asks.
findstr /c:"VERIFICATION_FAILURE" "%OUT%" >nul && echo   A safety check on the phone, such as Play Protect, stopped it.
findstr /c:"NO_MATCHING_ABIS" "%OUT%" >nul && echo   This phone has a processor Nova is not made for.
findstr /c:"OLDER_SDK" "%OUT%" >nul && echo   This phone is older than Android 8, which Nova needs.
echo.
echo   The details are saved in install-result.txt, next to this file.
goto end

:done
echo   Done. Open Nova on your phone.
goto end

rem Installs one file. Judged by the word Success, because some phones report no error code.
:try
set "DONE="
>> "%LOG%" echo %~1:
call "%ADB%" install -r "%HERE%%~1" > "%OUT%" 2>&1
type "%OUT%" >> "%LOG%"
findstr /b /c:"Success" "%OUT%" >nul && set "DONE=1"
exit /b 0

:end
if exist "%OUT%" del "%OUT%"
echo.
if not "%~1"=="/now" pause
