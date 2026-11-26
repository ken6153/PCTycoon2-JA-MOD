@echo off
setlocal
set "J="
for %%X in (java.exe) do if not "%%~$PATH:X"=="" call :try "%%~$PATH:X"
if not defined J if defined JAVA_HOME call :try "%JAVA_HOME%\bin\java.exe"
if not defined J for /d %%D in ("%ProgramFiles%\Java\*" "%ProgramFiles%\Eclipse Adoptium\*" "%ProgramFiles%\AdoptOpenJDK\*" "%ProgramFiles%\Microsoft\*" "%ProgramFiles%\Zulu\*" "%ProgramFiles%\Amazon Corretto\*" "%ProgramFiles%\BellSoft\*" "%ProgramFiles%\Semeru\*" "%LOCALAPPDATA%\Programs\Eclipse Adoptium\*" "%USERPROFILE%\.jdks\*" "%USERPROFILE%\.gradle\jdks\*") do if not defined J call :try "%%~D\bin\java.exe"
if not defined J (
  echo JDK 11+ not found.
  pause
  exit /b 1
)
"%J%" "%~dp0PcJa.java" uninstall "%~dp0." %*
echo.
pause
exit /b

:try
if not exist "%~1" exit /b
if not exist "%~dp1javac.exe" exit /b
"%~1" -version > "%TEMP%\pc_ja_jv.txt" 2>&1
find "version ""1." "%TEMP%\pc_ja_jv.txt" >nul && exit /b
set "J=%~1"
exit /b
