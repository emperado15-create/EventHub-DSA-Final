#!/usr/bin/env bash
# Compiles EventHub into ./out. Needs a JDK (javac), Java 17 or newer.
set -e
cd "$(dirname "$0")"
JAVAC=${JAVAC:-javac}
rm -rf out && mkdir out
$JAVAC -encoding UTF-8 -d out -sourcepath src \
  src/eventhub/gui/EventHubApp.java src/eventhub/test/AllTests.java src/eventhub/test/GuiTestsMain.java \
  src/eventhub/test/ScreenshotTool.java src/eventhub/benchmark/BenchmarkRunner.java src/eventhub/service/SampleData.java
echo "Build OK"
