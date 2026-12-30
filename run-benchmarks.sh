#!/usr/bin/env bash
# Runs all benchmarks (about 10-15 minutes). Results: benchmark-results/*.csv
cd "$(dirname "$0")"
./build.sh || exit 1
java -Xmx2g -cp out eventhub.benchmark.BenchmarkRunner all
