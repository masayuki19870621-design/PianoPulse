#!/usr/bin/env python3
"""Render the original authored Moonlake arrangement using real recorded piano.

This is a *work-in-progress backing track*, not a finished mastered live piano
performance. The user plays the lead notes; the track supports, not masks,
the keyboard. Score source: music/moonlake_score.tsv.
Licensed sound recording provenance: docs/PIANO_AUDIO_V213.md (Meta CC0).
Only Python stdlib + ffmpeg are required for deterministic offline rendering.
"""
from __future__ import annotations
import argparse
import array
import math
from pathlib import Path
import subprocess
import sys
import wave

BPM=88
TICKS_PER_BAR=16
BARS=16
RATE=44100
DURATION_MS=round(BARS*TICKS_PER_BAR*60000/(BPM*4))
TAIL_MS=2200

def load_score(path: Path):
    events=[]
    for line_num,line in enumerate(path.read_text(encoding="utf-8").splitlines(),1):
        if not line or line.startswith("#"):continue
        fields=line.split("\t")
        if len(fields)!=6:
            raise ValueError("Invalid original score at line %d" % line_num)
        p,bar,tick,key,length,velocity=fields
        e=(p,int(bar),int(tick),int(key),int(length),int(velocity))
        if p not in ("M","B","X") or not 0<=e[1]<BARS or not 0<=e[2]<16 \
                or not 0<=e[3]<24 or not 1<=e[4]<=16 or not 1<=e[5]<=100:
            raise ValueError("Invalid authored event: %s" % repr(e))
        events.append(e)
    if len(events)<70:
        raise ValueError("Too few original composition events")
    return events

def load_pcm(path: Path):
    with wave.open(str(path),"rb") as r:
        if(r.getnchannels(),r.getsampwidth(),r.getframerate())!=(2,2,RATE):
            raise ValueError("Wrong recorded piano format: %s" % path)
        data=array.array("h")
        data.frombytes(r.readframes(r.getnframes()))
        if sys.byteorder!="little":data.byteswap()
    return data

def main():
    parser=argparse.ArgumentParser()
    parser.add_argument("asset_dir",type=Path)
    parser.add_argument("--check-only",action="store_true")
    args=parser.parse_args()
    score=Path(__file__).resolve().parents[1]/"music/moonlake_score.tsv"
    events=load_score(score)
    melodic=sum(p=="M" for p,*_ in events)
    backing=sum(p=="B" for p,*_ in events)
    print("Original Moonlake composition: %d melody notes, %d backing notes"
          % (melodic,backing),flush=True)
    if args.check_only:return

    assets=args.asset_dir
    frames=round((DURATION_MS+TAIL_MS)*RATE/1000)
    left=array.array("f",[0])*frames
    right=array.array("f",[0])*frames
    cache={}
    for part,bar,tick,key,length,velocity in events:
        if part=="X":continue
        # The score is played by the user's hands. The actual melody exists
        # as a faint timing/timbre reference, not a dominant prerecorded lead.
        section=bar//4
        audible=("soft" if velocity<64 else "strong")
        sample_id=(key,audible)
        if sample_id not in cache:
            cache[sample_id]=load_pcm(
                assets/("piano_%02d_%s.wav" % (key,audible)))
        samples=cache[sample_id]
        at_ms=round((bar*TICKS_PER_BAR+tick)*60000/(BPM*4))
        duration_ms=round(length*60000/(BPM*4))
        start=round(at_ms*RATE/1000)
        max_frames=min(len(samples)//2,frames-start,
                       round((duration_ms+530)*RATE/1000))
        if max_frames<=0:continue
        # Hand-arranged dynamics across intro/theme/rise/climax/outro.
        phrase_gain=[.52,.75,.91,1.08][min(3,bar//4)]
        if bar>=14:phrase_gain=.42
        gain=(velocity/100.0)*phrase_gain*(.10 if part=="M" else .34)
        # Moderate stereo spread; keep bass warm and melody centered.
        spread=.92 if part=="B" and (key%2)==0 else 1.08
        inv=2 if part=="M" else 0
        fade_len=min(round(.23*RATE),max(1,max_frames//4))
        for n in range(max_frames):
            fade=min(1.0, n/(.018*RATE+1))
            if n>=max_frames-fade_len:
                fade*=max(0.,(max_frames-n)/fade_len)
            l=samples[n*2]/32768.0
            r=samples[n*2+1]/32768.0
            idx=start+n
            left[idx]+=l*gain*fade*spread
            right[idx]+=r*gain*fade*(2-spread)
    # Soft early reflections only, no washed-out synthetic pad or sharp
    # effects. This is an accompaniment draft, not a final mix/master.
    for delta_ms,feedback in ((83,.10),(177,.055)):
        shift=round(delta_ms*RATE/1000)
        for i in range(shift,frames):
            left[i]+=right[i-shift]*feedback
            right[i]+=left[i-shift]*feedback
    peak=max(max((abs(v) for v in left),default=0.0),
             max((abs(v) for v in right),default=0.0))
    if peak<.01:raise RuntimeError("Accompaniment unexpectedly silent")
    gain=min(1.0,.83/peak)
    wav=assets/"moonlake_bed.wav"
    with wave.open(str(wav),"wb") as output:
        output.setnchannels(2)
        output.setsampwidth(2)
        output.setframerate(RATE)
        chunk=array.array("h")
        for i in range(frames):
            chunk.append(int(max(-32768,min(32767,left[i]*gain*32767))))
            chunk.append(int(max(-32768,min(32767,right[i]*gain*32767))))
        if sys.byteorder!="little":chunk.byteswap()
        output.writeframes(chunk.tobytes())
    target=assets/"moonlake_bed.m4a"
    subprocess.run(["ffmpeg","-nostdin","-hide_banner","-loglevel","error",
         "-y","-i",str(wav),"-c:a","aac","-b:a","160k","-ar",str(RATE),
         "-ac","2",str(target)],check=True)
    wav.unlink()
    if target.stat().st_size<100_000:
        raise ValueError("Original arrangement rendered too small")
    print("Moonlake accompaniment: %s, %d ms, %d bytes, mix gain %.3f"
          %(target.name,DURATION_MS,target.stat().st_size,gain),flush=True)

if __name__=="__main__":
    main()
