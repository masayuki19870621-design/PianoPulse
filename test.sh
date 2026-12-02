#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac --release 8 -encoding UTF-8 -d "$OUT" app/src/main/java/jp/pianopulse/Chart.java tests/ChartTest.java
java -cp "$OUT" jp.pianopulse.ChartTest
