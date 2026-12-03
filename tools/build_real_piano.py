#!/usr/bin/env python3
"""Create C4-B5 stereo 44.1-kHz piano sounds from real CC0 upright recordings.

Original recordings: Meta Open Sound / Meta Piano (CC0 1.0).
https://github.com/facebookincubator/Meta-open-sound/tree/main/systems/instruments/meta-piano

All 48 source OGG files have independently pinned upstream SHA-256 digests.
An unavailable or changed source is an error, not a silent low-quality release.
"""
from __future__ import annotations

import argparse
import array
import hashlib
import math
import pathlib
import re
import shutil
import subprocess
import sys
import tempfile
import time
import urllib.request
import wave

BASE = (
    "https://raw.githubusercontent.com/facebookincubator/Meta-open-sound/"
    "main/systems/instruments/meta-piano/"
)
NOTES = ("C", "Cs", "D", "Ds", "E", "F", "Fs", "G", "Gs", "A", "As", "B")
CHECKSUMS = pathlib.Path(__file__).with_name("piano_source_sha256.txt")
DURATION = 2.10
RATE = 44100


def expected_paths() -> list[tuple[int, str, str]]:
    return [
        (key, "soft" if vel == 2 else "strong",
         "ogg/INSPiano_Vel%02d_%s%d_01.ogg" %
         (vel, NOTES[key % 12], 4 + key // 12))
        for key in range(24)
        for vel in (2, 4)
    ]


def load_checksums() -> dict[str, str]:
    checksums = {}
    for line in CHECKSUMS.read_text(encoding="utf-8").splitlines():
        if not line.strip() or line.startswith("#"):
            continue
        match = re.fullmatch(r"([0-9a-f]{64})\s+(ogg/[A-Za-z0-9_.-]+)", line)
        if not match or match.group(2) in checksums:
            raise ValueError("Invalid or duplicate checksum: " + line)
        checksums[match.group(2)] = match.group(1)
    expected = {name for _, _, name in expected_paths()}
    if set(checksums) != expected:
        raise ValueError("Missing or unexpected recorded keys: " +
                         str(sorted(expected ^ set(checksums))))
    return checksums


def download_checked(path: str, checksum: str) -> bytes:
    for attempt in range(3):
        try:
            req = urllib.request.Request(BASE + path, headers={
                "User-Agent": "PianoPulse-audio-build/2.13"
            })
            with urllib.request.urlopen(req, timeout=40) as response:
                data = response.read(2_500_000)
            if hashlib.sha256(data).hexdigest() != checksum:
                raise ValueError("SHA-256 mismatch: " + path)
            if len(data) < 5000:
                raise ValueError("Unexpectedly small sample: " + path)
            return data
        except (OSError, TimeoutError) as exc:
            if attempt == 2:
                raise RuntimeError("Unable to download " + path) from exc
            time.sleep(1 + attempt)
    raise AssertionError("Unreachable")


def convert(ffmpeg: str, source: pathlib.Path, dest: pathlib.Path,
            key: int, layer: str) -> None:
    subprocess.run(
        [
            ffmpeg, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
            "-i", str(source), "-af",
            "atrim=end=2.10,asetpts=PTS-STARTPTS,"
            "afade=t=out:st=1.70:d=0.40,volume=0.78",
            "-ar", str(RATE), "-ac", "2", "-c:a", "pcm_s16le", str(dest)
        ],
        check=True,
        timeout=50,
    )
    with wave.open(str(dest), "rb") as w:
        if (w.getframerate() != RATE or w.getnchannels() != 2
                or w.getsampwidth() != 2 or w.getcomptype() != "NONE"):
            raise ValueError("Unrecognized generated WAV: " + str(dest))
        length = w.getnframes() / RATE
        if not 2.02 <= length <= DURATION + 0.02:
            raise ValueError("Unexpected sample length: " + str(dest) +
                             " " + str(length))
    # Original C4-B5 recordings differ substantially in loudness. Level
    # each completed piano recording to a safe attack peak while keeping
    # the acoustic waveform intact. Soft and strong retain separate ranges.
    with wave.open(str(dest), "rb") as w:
        params = w.getparams()
        frames = w.readframes(w.getnframes())
    pcm = array.array("h")
    pcm.frombytes(frames)
    if sys.byteorder != "little":
        pcm.byteswap()
    peak = max(map(abs, pcm), default=0)
    if peak < 150:
        raise ValueError("Silent or damaged piano recording: " + str(dest))
    target = 12500 if "_soft" in dest.name else 23500
    scale = min(4.0, target / peak)
    leveled = array.array("h", (max(-32768,min(32767,round(v*scale))) for v in pcm))
    if sys.byteorder != "little":
        leveled.byteswap()
    with wave.open(str(dest), "wb") as w:
        w.setparams(params)
        w.writeframes(leveled.tobytes())
    balance_attack(ffmpeg, dest, key, layer)


def balance_attack(ffmpeg: str, dest: pathlib.Path, key: int, layer: str) -> None:
    """Equalize real perceived attacks, not just sample maxima.

    SoundPool has a per-stream gain cap, so when one recorded key sounds much
    quieter, turning up playback volume does not solve it. Adjust the rendered
    WAV offline, with a look-ahead limiter to preserve a clean attack.
    """
    with wave.open(str(dest), "rb") as w:
        frames = w.readframes(w.getnframes())
    pcm = array.array("h")
    pcm.frombytes(frames)
    if sys.byteorder != "little":
        pcm.byteswap()
    # Stereo samples, first 40-350ms: avoid silence before attack and the
    # variable decay after a piano note. This is closer to audibility than peak.
    start, stop = int(RATE * .04) * 2, int(RATE * .35) * 2
    attack = pcm[start:stop]
    rms = math.sqrt(sum(v * v for v in attack) / max(1, len(attack))) / 32768.0
    if rms < .003:
        raise ValueError("Silent piano attack: " + str(dest))
    target = .195 if layer == "strong" else .095
    gain = max(.78, min(1.50, target / rms))
    # The lowest C is often the least audible on small tablet speakers,
    # even when its raw PCM peak is high. Emphasize its useful harmonics.
    if key == 0:
        gain = max(gain, 1.35 if layer == "strong" else 1.50)
    effects = ["volume=%.4f" % gain]
    if key == 0:
        effects += ["equalizer=f=785:t=q:w=0.95:g=3.5",
                    "equalizer=f=1570:t=q:w=1.0:g=2.0"]
    elif key <= 2:
        effects += ["equalizer=f=840:t=q:w=1.0:g=1.0"]
    effects += ["alimiter=limit=0.94:level=0:latency=1"]
    updated = dest.with_name(dest.stem + ".levelled.wav")
    try:
        subprocess.run([
            ffmpeg, "-nostdin", "-hide_banner", "-loglevel", "error", "-y",
            "-i", str(dest), "-af", ",".join(effects),
            "-ar", str(RATE), "-ac", "2", "-c:a", "pcm_s16le",
            str(updated)
        ], check=True, timeout=45)
        with wave.open(str(updated), "rb") as w:
            if w.getframerate() != RATE or w.getnchannels() != 2:
                raise ValueError("Invalid normalized format: " + str(dest))
            new_frames = w.readframes(w.getnframes())
            duration = w.getnframes() / RATE
        if not 2.02 <= duration <= DURATION + .02:
            raise ValueError("Invalid normalized duration: " + str(dest))
        samples = array.array("h")
        samples.frombytes(new_frames)
        if sys.byteorder != "little":
            samples.byteswap()
        max_peak = max(map(abs, samples), default=0)
        if max_peak > 31100 or max_peak < 800:
            raise ValueError("Clipping/very quiet output: " + str(dest) +
                             " peak=" + str(max_peak))
        updated.replace(dest)
        print("Audio balance %02d/%s: attack RMS %.3f; gain x%.2f" %
              (key, layer, rms, gain), flush=True)
    finally:
        if updated.exists():
            updated.unlink()


def main() -> None:
    parser = argparse.ArgumentParser()
    parser.add_argument("output", nargs="?", help="Android build assets folder")
    parser.add_argument("--check-only", action="store_true",
                        help="Verify mapping and pinned SHA-256 manifest offline")
    args = parser.parse_args()
    sums = load_checksums()
    if args.check_only:
        print("PASS: 24 keys x 2 dynamic layers, pinned CC0 checksums")
        return
    if not args.output:
        parser.error("Specify the Android assets destination")
    ffmpeg = shutil.which("ffmpeg")
    if not ffmpeg:
        raise SystemExit("ffmpeg is required for recorded piano WAV conversion")
    out = pathlib.Path(args.output)
    out.mkdir(parents=True, exist_ok=True)
    with tempfile.TemporaryDirectory(prefix="pianopulse-piano-") as folder:
        original = pathlib.Path(folder) / "source.ogg"
        for index, (key, layer, path) in enumerate(expected_paths(), 1):
            original.write_bytes(download_checked(path, sums[path]))
            target = out / ("piano_%02d_%s.wav" % (key, layer))
            convert(ffmpeg, original, target, key, layer)
            print("Recorded piano %d/48: %s (%d bytes)" %
                  (index, target.name, target.stat().st_size), flush=True)
    print("PASS: 48 pitch-accurate recorded stereo piano samples")


if __name__ == "__main__":
    main()
