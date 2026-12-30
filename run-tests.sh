#!/usr/bin/env bash
cd "$(dirname "$0")"
./build.sh || exit 1
java -cp out eventhub.test.AllTests; r1=$?
java -cp out eventhub.test.GuiTestsMain; r2=$?
echo; echo "Unit/service/algorithm/persistence exit code: $r1   GUI exit code: $r2   (0 = all passed)"
[ $r1 -eq 0 ] && [ $r2 -eq 0 ]
