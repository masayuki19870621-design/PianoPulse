# PianoPulse — Game Feel Review and Development Plan (2026-12-04)

Source snapshot: main @ 274c218a8315b2e89046e53c3d95250bb50c94ed (v2.16.1). This is a **code review and implementation roadmap**, not an on-device playtest.

## Product vision

A landscape 11-inch Android piano rhythm game where **the music feels played by the user's own fingers**. Atmospheric original art, low-latency natural keys, rhythmically convincing arrangement, and users' own audio/video remain core. Visual quality is not a substitute for gameplay.

## Verified source review

| Area | Relevant code | Confirmed implementation | Shortfall |
|---|---|---|---|
| Imported chart | `AudioPitchAnalyzer`, `AudioEventExtractor`, `ImportedChartBuilder` | pitch/onset strength, limited two-pitch detection, difficulty by gap/confidence/chord/HOLD | imported tempo only displayed, no bar/phrase model, no waveform-conditioned arrangement, no reachability constraint |
| Input/judgment | `Chart`, `MainActivity.PulseView`, `KeyboardViewport` | per-pointer presses/releases, 55/100/155 ms hit windows, HOLD/SLIDE judgment, 24/12 or two-row layout | no on-device audio-onset latency measurement or per-note finger travel planning |
| Piano audio | `PianoSoundBank`, `SampleLoadTracker`, `build_real_piano.py` | recorded 24 keys × 2 velocity layers, fallback sampler, initial volume balance | actual device tone and original media/music mix unverified |
| Visual | `StageRenderer`, `NoteSkin`, `ScenicBackdrop`, `StageHud` | responsive keys, low-glare visual effects, layered background | background motion driven mainly by elapsed time, not musical section |
| Outcomes | `Chart`, `ResultPresentation`, `MainActivity` | judgments, combo, S–D grade, self-best, replay | no persistent full-combo goal, phrase miss heatmap, A/B score delta, section practice |
| Songs | `Chart` | three bundled charts, one hardcoded synthetic arrangement | no authored, playable flagship original recording with manually directed dynamics |

### Root cause of poor replay feel

The pipeline detects a collection of note candidates and equates confidence/density with fun. It does not distinguish *musical salience* from mere detectability. A rhythmic phrase requires confident beats, tasteful omission, local rests, movement budgeting, and dynamics; blindly filling detected slots produces either sparse arbitrary pitches or physically awkward bursts.

Analyzer limitations must be surfaced rather than hidden: current FFT cannot reliably separate full mixes, identify chorus boundaries, reconstruct original piano voices, or know exact harmony. No algorithm should fabricate extra harmonic notes from uncertain detection.

## Prioritized delivery

### P0-A (implement now): musical, feasible imported arrangements

- Add a deterministic, conservative **pulse-confidence estimator** from stable note onsets; weak pulse => use original event times (never false quantization).
- Use analyzed waveform only as a **relative local-energy hint**, not an asserted chorus classifier.
- Preserve strong melodic onsets; drop doubtful offbeat spikes; prefer recognisable repeated rhythmic motifs without inventing notes.
- Make EASY deliberate single-note melody with rests and small reach; NORMAL moderately expressive with verified 2-note chords/HOLD; HARD denser but controlled, never a note flood.
- Apply same-hand sequential-leap budgets, brief timing gates, chord span/consistency limits, duplicate-key safety and HOLD overlap checks.
- Keep any manually edited chart unchanged: `PPEDIT2`/`PPEDIT3` serialization and SHA-keyed saved chart overrides stay exactly as before.
- Generate on the import worker where possible, no extra rendering-frame CPU cost. Use bounded O(n²) loops on at most 1400 detected events only for rare clip checks; improve if profiling shows overhead.
- Do not add speculative automatic SLIDEs until real finger-path and groove tests prove they are desirable.

### P0-B: audio/tactile feel (next)

- Instrument input MotionEvent timestamp -> SoundPool.play request, audio onset via external capture or audio loopback (not frame timing alone).
- Tune audible piano vs imported media gain, record on speaker and headphones; protect against clipping and late fallback sound loading.
- Guarantee per-pointer note response and avoid duplicate hit effects from the same touch.
- Introduce subtle sustained quality feedback for perfect TAP/HOLD completion rather than brightness explosions.

### P1: 24-key ergonomics

- Test 12 compact, 24 compact, and 24 stacked on actual 11-inch device.
- Match reach envelopes to hand size and screen corners; add non-invasive upcoming-key landing guides; avoid covering the notes.
- Validate true black-key tap geometry and gesture conflicts; no phantom presses on invisible virtual gaps.

### P1: original flagship song

- Compose **one original, fully authorized piano performance** with intro -> refrain -> climax -> release, first as a reusable score/MIDI skeleton.
- Arrange by hand at EASY/NORMAL/HARD; export a high-quality recording from a real piano/sample library with documented rights.
- Track exact intended audio note-on times and compare them against auto-generated imports, but do **not** call a synthesizer scratch track a production master.
- Prioritize this fixture over adding dozens of songs. Do not imitate DEEMO II recordings/assets.

### P2: musical scene, practice, goals

- Use light smoothed RMS and authored sections for ambient background intensity (no affecting note readability, with quality gate).
- Per-song FC/AP status, misses by phrase, personal-best delta, restart from bar/phrase with clear time-seek behavior.
- No monetization or unrelated progression systems.

## Regression and playtest protocol

**Automated** (baseline vs candidate for same fixtures in 12/24):
1. No fabricated notes: all generated keys/times must derive from credible detected pitches, within media duration.
2. Original unsnapped timings preserved when pulse evidence is weak; tiny quantization only when rhythm evidence strong.
3. No duplicate same-key onset under 80ms, no impossible immediate long leaps for EASY/NORMAL, bounded chord size and span.
4. Intro/outro quieter regions not densely filled; strong melody and rests retained; original performance clip errors do not corrupt waveform input.
5. 12/24 editor roundtrip, saved chart override, import, scored HOLD/SLIDE and old built-in charts retain behavior.
6. CI Java unit tests, SDK 35 build, manifest/asset verification, optional Android emulator screenshot smoke (not physical playability validation).

**11-inch real-device** (pending user test):
- Same song, same headphones/volume and table position; 3 attempts on both versions, EASY and NORMAL, 12 and 24 keys.
- Compare taps/key, jumps > 8 semitones under 250ms, accidental touches/overlaps, Perfect/Great/Good/Miss rates, FPS and p95 frame time, inferred touch-to-sound delay, original-vs-piano level.
- Subjective 1–5: piano performance feeling, readable chart, tactility, tasteful scene response, willingness to replay. Seek >=4/5 for piano feel and willingness to voluntarily retry; **these are goals, not measured facts**.
- Preserve clips/screenshots and file hash to reproduce misses. Escalate any regression before adding features.

## Milestone G2 — authored flagship proof-of-concept

- Implemented source of truth: `music/moonlake_score.tsv` (16 bars, original D-minor melody, 88 BPM).
- Implemented Android chart parser: `FlagshipSong.java`, with level-adapted EASY/NORMAL/HARD arrangements. Soundtrack renderer reads exactly the same file.
- Implemented musical playback: `MainActivity` plays the small AAC backing through `MediaPlayer`, using the audio position as the gameplay clock; the user plays the lead on the piano keys.
- Implemented restrained authored scene dynamics using pre-existing layered moonlake art; no new copyrighted images.
- A custom musical rendering tool mixes legally licensed acoustic-piano samples and emits a stereo AAC **prototype accompaniment**, not a completed professionally mastered recording.
- Not done: fine recording sessions, master mix, real tablet feeling/latency/fps tests, authored sections practice/loop, results heatmap and FC goals.
- All legacy imports (ID 3) and built-in tracks (ID 0-2) remain unchanged. New demo ID 4 does not alter existing score keys.

## Milestone G3 — gesture feel and replay motivation (v2.19.0)

- **Done:** Slide motions only sound once at a real target; routine finger crossings no longer trigger stray piano notes in gameplay. Free play is unaffected.
- **Done:** The score engine exposes the type of the last actually graded TAP/HOLD/SLIDE, allowing truthful, restrained gesture-completion feedback.
- **Done:** A paused-song dialog provides independent persistent piano/sample and soundtrack faders without changing the metronome or chart clock.
- **Done:** Persist full combo and all-perfect achievements per song/difficulty/keyboard and show personal-best deltas. These statuses are awarded only for completed judged charts.
- **Automated QA:** gesture lifecycle, target arrival, separate volume gain curves, achievement edge cases, UI label semantics, old chart/import test suite, Android APK build.
- **Not done:** Human finger-pressure detection, physically measuring SoundPool sample onset delay, on-device audio balance at target volume, loopable section practice, completing/recording an original concert-grade song.

## Shipping and traceability

Each functional change has a specific Git commit, unit-test assertion, and CI run. APK passing CI means package integrity, not fun. Signing is still ephemeral for CI unless a persistent keystore secret is configured; backing up app preferences/edited charts before uninstall is required. Media is not included in preferences backup.

## Status

- Code audit and plan: documented.
- P0-A: chart arrangement code and JVM regression tests implemented for v2.17.0. Playtest evidence pending.
- P0-B/P1/P2, polished original song, physical tablet audio/graphics playtest: **not yet implemented or validated**.

## G4 — v2.20.0 (authored chart polish and fair section rehearsal)

- **Changed:** EASY note selection was fixed density. It now breathes in intro/outro and uses more of the already-authored melody in the climax; HARD replaces two adjacent-note pairs with physically short slides (no generated pitches or doubled destination notes).
- **Fixed:** `Chart.cancelAll()` previously scored actively pressed HOLD/SLIDE notes as MISS on pause. `checkpointForPause()` rewinds before the active gesture, resets the affected judgments, and `MediaPlayer.seekTo` realigns the soundtrack on resume.
- **Added:** `PracticeRange` validates arbitrary starting bar (1–16) and duration (1–4 bars), filters authored chart to only that range, and reports the worst missed bar from regular sessions. Practice may loop; its result and attempts are never written into regular best/FC/AP.
- **Added:** last-attempt score comparison in result, persistent miss-bar hint for each flagship difficulty/key count, quiet 5-PERFECT streak underline.
- **Test evidence:** JVM tests cover authored notes, slide duration/count and reachability, both 12/24 keys, no MISS on pausing active gestures, isolated practice charts/miss histograms, prior vs best score text, all other legacy suites.
- **Pending:** Real 11-inch speaker/headphone touch-to-audio delay, dynamic range balancing, true musical pleasure rating, on-device sectional seek timing, adjustable speed with time stretching, non-flagship practice.

## G5 / v2.21.0 — Slower, pitch-preserving section rehearsal

- Existing v2.20.0 already supports bar-scoped practice and looping; this release adds explicit 70/85/100% rate buttons, stored in SharedPreferences, to the original flagship's practice picker.
- The recorded backing is stretched by native MediaPlayer PlaybackParams after start() (not when merely prepared), with pitch set to 1.0. Chart note timestamps are deliberately unchanged, and music and judgment use the media's source-position clock.
- New PlaybackTimeline.inputTime(..., rate) scales delayed MotionEvent uptime by the source-time fraction; calibrated hardware offsets receive the same conversion. Previous four-argument API is fully preserved for imported video and ordinary songs.
- Audio-seek/resume and each practice loop reapply the chosen rate; when unsupported, the rate is rolled back to 100% and the user is told.
- Rehearsal is still separate from regular score and FC/AP records.
- Real-world checks: 11-inch tablet speakers/headphones at 70%, 85%, 100%; pitch staying constant, audible artifacts and tactile note-to-sound sync; interrupted HOLD during pause, repeated section boundary, and CPU/FPS impact. These are not verified by JVM or APK CI.
