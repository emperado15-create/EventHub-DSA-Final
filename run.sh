#!/usr/bin/env bash
# Starts EventHub. On the first run the demo data in sample-data/ is copied to data/.
cd "$(dirname "$0")"
[ -f out/eventhub/gui/EventHubApp.class ] || ./build.sh || exit 1
if [ ! -d data ] && [ -d sample-data ]; then
  echo "First run: copying the demo data from sample-data to data ..."
  cp -r sample-data data
fi
java -cp out eventhub.gui.EventHubApp data
