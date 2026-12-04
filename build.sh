#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
SDK=${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}
: "${SDK:?Set ANDROID_HOME to Android SDK (platform 35 and build tools 35.0.0)}"
TOOLS="$SDK/build-tools/35.0.0"
PLATFORM="$SDK/platforms/android-35/android.jar"
OUT="$PWD/build"
ASSET_OUT="$OUT/assets"
mkdir -p "$OUT/classes" "$OUT/dex" "$OUT/tools"
# Stage assets outside the source tree. A fallback APK must never inherit
# premium files copied by a previous local build.
rm -rf "$ASSET_OUT"
mkdir -p "$ASSET_OUT"
python3 tests/generate-tones.py "$ASSET_OUT"
# Pinned, CC0-licensed acoustic piano recordings. Build fails rather than
# silently shipping a poor synthetic-only release when a sample is unavailable.
python3 tools/build_real_piano.py "$ASSET_OUT"
# One original authored note score for gameplay and the rendered audio bed.
cp music/moonlake_score.tsv "$ASSET_OUT/moonlake_score.tsv"
python3 tools/render_flagship.py "$ASSET_OUT"
# Build the independent scenery bitmap once, not every animation frame.
javac --release 8 -encoding UTF-8 -d "$OUT/tools" \
  tools/GenerateScenery.java tools/GenerateNoteTextures.java tools/GenerateHudAccents.java
java -Djava.awt.headless=true -cp "$OUT/tools" GenerateScenery \
  "$ASSET_OUT/moonlake_v2.png"
java -Djava.awt.headless=true -cp "$OUT/tools" GenerateNoteTextures \
  "$ASSET_OUT"
java -Djava.awt.headless=true -cp "$OUT/tools" GenerateHudAccents \
  "$ASSET_OUT"
# Standard self-contained four-layer Moonlake pack for every APK build.
# User-supplied licensed assets override the reproducible generated originals.
mkdir -p "$ASSET_OUT/premium"
if [[ -d premium-art ]]; then
  for name in scene.png water.png fog.png foreground.png; do
    [[ -f "premium-art/$name" ]] || {
      echo "Premium artwork missing $name" >&2; exit 2;
    }
    cp "premium-art/$name" "$ASSET_OUT/premium/$name"
  done
  printf 'Source: supplied premium-art/ four-layer illustration\n' > "$OUT/art-source.txt"
else
  javac --release 8 -encoding UTF-8 -d "$OUT/tools" tools/GenerateBundledMoonlake.java
  java -Djava.awt.headless=true -cp "$OUT/tools" GenerateBundledMoonlake \
    "$ASSET_OUT" "$ASSET_OUT/premium"
  printf 'Source: original procedural Moonlake art, 1600x1000 four-layer edition\n' > "$OUT/art-source.txt"
fi
javac --release 8 -encoding UTF-8 -d "$OUT/tools" tools/ValidateBundledArt.java
java -Djava.awt.headless=true -cp "$OUT/tools" ValidateBundledArt "$ASSET_OUT/premium"
javac --release 8 -encoding UTF-8 -d "$OUT/tools" tools/GeneratedAssetTest.java
java -Djava.awt.headless=true -cp "$OUT/tools" GeneratedAssetTest "$ASSET_OUT"
"$TOOLS/aapt2" compile --dir app/src/main/res -o "$OUT/res.zip"
"$TOOLS/aapt2" link -I "$PLATFORM" --manifest app/src/main/AndroidManifest.xml \
  --version-code 42 --version-name 2.30.0 -A "$ASSET_OUT" -0 wav -0 m4a \
  -o "$OUT/unsigned.apk" "$OUT/res.zip"
# Verify APK contains all four independent bundled artwork PNGs.
python3 - "$OUT/unsigned.apk" <<'PY'
import sys
from zipfile import ZipFile

apk_path = sys.argv[1]
expected = {"assets/premium/" + name for name in
            ("scene.png", "water.png", "fog.png", "foreground.png")}
with ZipFile(apk_path) as apk:
    names = set(apk.namelist())
    packaged = {name for name in names if name.startswith("assets/premium/")
                and not name.endswith("/")}
    if packaged != expected:
        raise SystemExit("Bundled art missing or unexpected: " + str(sorted(packaged)))
    for required in ("assets/moonlake_v2.png", "assets/note_tap.png",
                     "assets/key_white.png", "assets/note0.wav",
                     "assets/moonlake_score.tsv", "assets/moonlake_bed.m4a"):
        if required not in names:
            raise SystemExit("Generated asset missing: " + required)
    for k in range(24):
        for layer in ("soft", "strong"):
            path = "assets/piano_%02d_%s.wav" % (k, layer)
            if path not in names:
                raise SystemExit("Recorded piano sample missing: " + path)
print("PASS: APK contains the expected fresh generated assets")
PY
javac --release 8 -encoding UTF-8 -cp "$PLATFORM" -d "$OUT/classes" app/src/main/java/jp/pianopulse/*.java
jar cf "$OUT/classes.jar" -C "$OUT/classes" .
"$TOOLS/d8" --lib "$PLATFORM" --min-api 23 --output "$OUT/dex" "$OUT/classes.jar"
(cd "$OUT/dex"; zip -q -j "$OUT/unsigned.apk" classes.dex)
"$TOOLS/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
KEY=${PIANOPULSE_KEYSTORE:-"$OUT/pianopulse-test.jks"}
if [[ -n "${PIANOPULSE_KEYSTORE:-}" ]]; then
  : "${PIANOPULSE_STOREPASS:?Signed release needs PIANOPULSE_STOREPASS}"
  : "${PIANOPULSE_KEYPASS:?Signed release needs PIANOPULSE_KEYPASS}"
fi
if [[ ! -f "$KEY" ]]; then
  if [[ -n "${PIANOPULSE_KEYSTORE:-}" ]]; then echo "Keystore does not exist" >&2; exit 2; fi
  keytool -genkeypair -keystore "$KEY" -alias pianopulse -storepass android -keypass android \
    -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=PianoPulse Test' >/dev/null 2>&1
fi
"$TOOLS/apksigner" sign --ks "$KEY" --ks-key-alias "${PIANOPULSE_KEY_ALIAS:-pianopulse}" \
  --ks-pass "pass:${PIANOPULSE_STOREPASS:-android}" --key-pass "pass:${PIANOPULSE_KEYPASS:-android}" \
  --out "$OUT/PianoPulse-v2.30.0.apk" "$OUT/aligned.apk"
"$TOOLS/apksigner" verify "$OUT/PianoPulse-v2.30.0.apk"

# Record the SIGNING FINGERPRINT in artifact output (never a private key).
"$TOOLS/apksigner" verify --print-certs "$OUT/PianoPulse-v2.30.0.apk" > "$OUT/signing-cert-details.txt"
if [[ -n "${PIANOPULSE_KEYSTORE:-}" ]]; then
  printf 'Mode: persistent signing keystore supplied through CI or local environment\n' > "$OUT/signing-info.txt"
else
  printf 'Mode: EPHEMERAL TEST SIGNATURE. Cannot safely overwrite prior differently signed APKs.\n' > "$OUT/signing-info.txt"
fi
grep -i 'Signer #1 certificate SHA-256 digest' "$OUT/signing-cert-details.txt" >> "$OUT/signing-info.txt"
