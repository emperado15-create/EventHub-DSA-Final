@echo off
rem Starts EventHub. On the first run the demo data in "sample-data" is copied to "data".
cd /d "%~dp0"
if not exist out\eventhub\gui\EventHubApp.class (
  call build.bat
  if errorlevel 1 exit /b 1
)
if not exist data (
  if exist sample-data (
    echo First run: copying the demo data from sample-data to data ...
    xcopy /e /i /q sample-data data >nul
  )
)
java -cp out eventhub.gui.EventHubApp data
