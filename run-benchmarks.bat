@echo off
rem Runs all benchmarks (about 10-15 minutes). Results are written to the "benchmark-results" folder.
rem Close other programs first; results depend on the computer.
cd /d "%~dp0"
call build.bat
if errorlevel 1 exit /b 1
java -Xmx2g -cp out eventhub.benchmark.BenchmarkRunner all
pause
