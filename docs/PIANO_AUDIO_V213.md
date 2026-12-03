# PianoPulse v2.13 — Acoustic Piano Audio Upgrade

## Why this changes the sound

The old program generated only 12 mono WAVs at 22,050 Hz, each lasting about
480 milliseconds. The higher octave was created by playback-rate transposition.
It sounded thin and cut off quickly.

The new bank provides 24 native-pitch stereo recordings for C4 through B5,
each in two velocity layers (soft and strong). Notes are up to 2.7 seconds with
a gentle tail fade; key presses and chords play with natural recorded harmonics.
The game continues to use Android SoundPool and does not require a network
connection at runtime.

## Asset provenance and copyright

- Library: Meta Open Sound / Meta Piano
- Project: https://github.com/facebookincubator/Meta-open-sound
- Source: https://github.com/facebookincubator/Meta-open-sound/tree/main/systems/instruments/meta-piano
- License: Creative Commons CC0 1.0 Universal, published by the source project.
- Files: 24 chromatic notes C4-B5, velocities Vel02 and Vel04, .ogg.
- A complete per-file checksum manifest is at `tools/piano_source_sha256.txt`.
- The app produces modified PCM WAV excerpts at build time:
  44,100 Hz, 16-bit stereo, 2.70-second maximum, soft fade after 2.35 seconds,
  and 78% input level for headroom.
- No copyrighted commercial game recordings or unlicensed SoundFonts are used.
- These are **upright** piano recordings, not a concert-grand sample library.

## Building

Run `python3 tools/build_real_piano.py --check-only` to verify mapping and
the pinned 48 checksums without networking. A full APK build runs
`python3 tools/build_real_piano.py "$ASSET_OUT"`, with ffmpeg on PATH and
network access to raw.githubusercontent.com. Any mismatched SHA-256 is fatal.
No best-effort synthetic-only APK is silently published.

The legacy 12 synthesized notes remain bundled as a safety fallback until
recorded SoundPool samples finish loading. No change to saved charts or timing.

## Test checklist for the 11-inch Android tablet

1. Tap C4, G4, C5 and B5 slowly: clean attacks, different natural timbres.
2. Tap fast sixteenth notes: note tails overlap instead of being cut on contact.
3. Play chords with both hands: up to 24 simultaneous SoundPool voices.
4. Import an MP4: confirm the recording does not mask the original audio.
5. Pause or exit: active voices should stop; no sustained stuck audio.
6. Test with speaker and wired headphones before tuning device output delay.

Remaining limitations: this is a sample player without full key-off/hold
pedal modeling, multi-round-robin note variation, acoustic sympathetic
resonance, or user-adjustable reverb.
