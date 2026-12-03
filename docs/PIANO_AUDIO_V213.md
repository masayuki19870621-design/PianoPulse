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
  44,100 Hz, 16-bit stereo, 2.10-second maximum, soft fade after 1.70 seconds,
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

## v2.15 fallback and field diagnostics

A dedicated low-memory backup SoundPool preloads the legacy short notes before
loading the 48 stereo recordings into a separate pool. Every keyboard tap
attempts the recorded note first. If the recorded sample is not decoded or
SoundPool returns stream ID 0, playback automatically uses the already-loaded
backup sample. Diagnostic Toasts and Android logcat tag `PianoPulseAudio`
show the number of loaded premium/backup samples if both engines fail.
Per-note PCM peaks are normalized within safe limits (soft and strong
separately) to prevent exceptionally quiet notes. On low-memory devices the
recordings are 2.1 seconds instead of 2.7 to limit decoded RAM.

Android hardware audio output, media-volume state, and end-user device
compatibility still require real-device validation.

## v2.16 loudness and C4 regression safeguards

The per-note PCM peak limiter alone did not yield consistent audible levels
for the 24 different piano recordings. After the original peak safety pass,
the new deterministic offline render measures the 40–350ms attack RMS and
scales each piano/velocity sample within a bounded 0.78–1.50 range. The
lowest C4 is given an extra boost and 785/1570Hz harmonic presence for small
tablet loudspeakers. All processed samples are constrained to a peak of
about -0.54dBFS by the ffmpeg lookahead limiter. The recorded character and
note pitches remain intact. Playback still uses unchanged SoundPool paths.

The SampleLoadTracker makes asynchronous SoundPool decoder completion race-free
even when the first (C4 strong) callback happens before load() assigns its ID.
On-device comparison should check C4/C#4/E4 in both quiet and strong taps,
plus an entire two-octave chromatic run and simultaneous chords.

## v2.16.1 targeted tuning

Reduce the lowest C4 special boost to x1.03 for strong and x1.16 for
soft, with subtle 785Hz (+1.5dB) and 1570Hz (+0.5dB) partial presence.
Offline comparison of generated WAVs showed that the earlier stronger EQ
would have made C4 markedly louder than C#4. This adjustment keeps the
low-note support while reducing adjacent-key jumps.
