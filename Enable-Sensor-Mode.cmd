@echo off
setlocal
title Call Guard - one-time sensor permission
set "CALLGUARD_ADB=%~dp0adb.exe"
if exist "%CALLGUARD_ADB%" goto adb_ready
set "CALLGUARD_ADB=%~dp0platform-tools\adb.exe"
if exist "%CALLGUARD_ADB%" goto adb_ready
where /q adb.exe
if errorlevel 1 goto missing_adb
set "CALLGUARD_ADB=adb.exe"

:adb_ready
echo Call Guard - Android 10 sensor mode setup
echo APK phone par installed honi chahiye.
echo Apna ek Android phone USB se connect karo aur debugging prompt allow karo.
echo.
"%CALLGUARD_ADB%" -d get-state
if errorlevel 1 goto connection_error
"%CALLGUARD_ADB%" -d shell pm path com.ayaz.callguard | findstr /b /c:"package:" >nul
if errorlevel 1 goto missing_app
echo.
echo Sirf Call Guard ko DUMP development permission di ja rahi hai.
"%CALLGUARD_ADB%" -d shell pm grant com.ayaz.callguard android.permission.DUMP
if errorlevel 1 goto grant_error
"%CALLGUARD_ADB%" -d shell dumpsys package com.ayaz.callguard | findstr /c:"android.permission.DUMP: granted=true" >nul
if errorlevel 1 goto verify_in_app
echo.
echo Permission grant verified. App dobara kholo aur permission status dekho.
echo Yeh script sensors pause nahi karti. App mein Pause sensors se test karo.
echo Test ke baad Restore all dabao.
goto done

:verify_in_app
echo.
echo Grant command finish hui, lekin PC par result verify nahi hua.
echo Call Guard khol kar PC permission status check karo. Success assume mat karo.
goto done

:missing_adb
echo Google SDK Platform Tools for Windows pehle download aur extract karo.
echo Is file ko adb.exe ke saath rakho, ya platform-tools folder iske paas rakho.
echo Official download: https://developer.android.com/tools/releases/platform-tools
goto done

:connection_error
echo.
echo Phone connect nahi hua. USB debugging ON karo aur phone ka prompt allow karo.
echo Sirf ek physical Android device connected rakho. Cable bhi check karo.
goto done

:missing_app
echo.
echo Call Guard APK pehle phone par install karo, phir yeh script dobara chalao.
goto done

:grant_error
echo.
echo Permission grant fail hui. Upar wala error note ya screenshot karo.
echo Is script ne sensor pause nahi kiya.
goto done

:done
echo.
pause
endlocal
