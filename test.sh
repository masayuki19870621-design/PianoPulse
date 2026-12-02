#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
OUT="$(mktemp -d)"
trap 'rm -rf "$OUT"' EXIT
javac --release 8 -encoding UTF-8 -d "$OUT" \
  app/src/main/java/jp/pianopulse/Chart.java \
  app/src/main/java/jp/pianopulse/StageSettings.java \
  tests/ChartTest.java tests/StageSettingsTest.java tests/GestureTest.java
java -cp "$OUT" jp.pianopulse.ChartTest
java -cp "$OUT" jp.pianopulse.StageSettingsTest
java -cp "$OUT" jp.pianopulse.GestureTest
