@echo off
rem Builds and runs all tests. Results are written to the "test-results" folder.
cd /d "%~dp0"
call build.bat
if errorlevel 1 exit /b 1
java -cp out eventhub.test.AllTests
set R1=%errorlevel%
java -cp out eventhub.test.GuiTestsMain
set R2=%errorlevel%
echo.
echo Unit/service/algorithm/persistence exit code: %R1%   GUI exit code: %R2%   (0 = all passed)
pause
