@echo off
cd /d "%~dp0"
where py >nul 2>&1
if %errorlevel%==0 (
  py -3 "%~dp0scripts\pack_bundle.py"
) else (
  python "%~dp0scripts\pack_bundle.py"
)
echo.
pause
