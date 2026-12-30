@echo off
rem Compiles EventHub into the "out" folder. Needs a JDK (javac), Java 17 or newer.
cd /d "%~dp0"
where javac >nul 2>nul
if errorlevel 1 (
  echo ERROR: javac was not found. Install a JDK 17 or newer and make sure its "bin" folder is on your PATH.
  exit /b 1
)
if exist out rmdir /s /q out
mkdir out
javac -encoding UTF-8 -d out -sourcepath src src\eventhub\gui\EventHubApp.java src\eventhub\test\AllTests.java src\eventhub\test\GuiTestsMain.java src\eventhub\test\ScreenshotTool.java src\eventhub\benchmark\BenchmarkRunner.java src\eventhub\service\SampleData.java
if errorlevel 1 (
  echo Build FAILED.
  exit /b 1
)
echo Build OK
