package jp.pianopulse;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Conservative FFT-frame postprocessing. A frame can expose up to two pitch
 * candidates; the second is only emitted for stable, high-confidence onsets.
 * This is NOT polyphonic source separation or precise transcription.
 */
final class AudioEventExtractor {
    static final class Frame {
        final long ms;
        final int midi,secondMidi;
        final double rms,flux,strength,secondStrength;
        Frame(long ms,int midi,int secondMidi,double rms,double flux,
              double strength,double secondStrength){
            this.ms=ms;this.midi=midi;this.secondMidi=secondMidi;
            this.rms=rms;this.flux=flux;this.strength=strength;
            this.secondStrength=secondStrength;
        }
    }
    private AudioEventExtractor(){}
    private static double conf(double strength) {
        return Math.min(1,Math.max(0,(strength-.12)/.65));
    }
    private static long sustain(List<Frame> frames,int start,int midi,double minRms){
        Frame first=frames.get(start);
        long last=first.ms+140;
        int gaps=0;
        for(int i=start+1;i<frames.size();i++){
            Frame f=frames.get(i);
            if(f.ms-first.ms>2200)break;
            boolean found=(f.midi==midi || f.secondMidi==midi)
                    && f.rms>=minRms*.75;
            if(found){last=Math.max(last,f.ms);gaps=0;}
            else if(++gaps>=2)break;
            if(i>start+2 && f.flux>.44 && f.midi==midi)break;
        }
        return Math.max(120,Math.min(2100,last-first.ms));
    }
    static List<Chart.DetectedPitch> extract(List<Frame> frames){
        if(frames==null || frames.size()<3)
            throw new IllegalArgumentException("解析できる音声がありません。");
        // An isolated drum hit or clipping spike must not mask a quiet
        // piano melody for the rest of the song. Use a robust loudness
        // percentile rather than one extreme RMS frame.
        double[] loudness=new double[frames.size()];
        for(int i=0;i<frames.size();i++)loudness[i]=Math.max(0,frames.get(i).rms);
        Arrays.sort(loudness);
        double reference=loudness[Math.min(loudness.length-1,
            (int)Math.floor((loudness.length-1)*.90))];
        final double gate=Math.max(.0025,reference*.065);
        ArrayList<Chart.DetectedPitch> notes=new ArrayList<>();
        long lastAt=-10000;
        int lastMidi=-1;
        for(int i=1;i<frames.size()-1 && notes.size()<1400;i++){
            Frame f=frames.get(i),before=frames.get(i-1),after=frames.get(i+1);
            if(f.rms<gate)continue;
            boolean attack=(f.flux>=.17 && f.flux>=before.flux && f.flux>=after.flux)
                || (f.rms>before.rms*1.65 && f.rms>gate*1.5);
            boolean pitchChange=f.midi>=0 && f.midi!=before.midi &&
                f.midi==after.midi && f.strength>.45 && f.rms>gate*1.4;
            if(!attack && !pitchChange)continue;
            if(f.ms-lastAt<145)continue;
            Frame candidate=f;
            if(after.midi>=0 && (candidate.midi<0 ||
                (after.midi==f.midi && after.strength>f.strength*1.05)))
                candidate=after;
            if(candidate.midi<0 || candidate.strength<.25)continue;
            // Reject one-frame pitch spikes (drums and FFT overtone leakage).
            // A real sustained onset normally appears for at least two hops.
            boolean stable=candidate.midi>=0 &&
                (candidate.midi==before.midi || candidate.midi==after.midi);
            // If the following frame has a cleaner fundamental, compare that
            // chosen candidate to the next frame, not an unrelated after-note.
            if(!stable && candidate==after && i+2<frames.size())
                stable=candidate.midi==frames.get(i+2).midi;
            if(!stable)continue;
            // A loud unpitched percussion hit can temporarily reveal a
            // misleading harmonic candidate. Require a clear attack-to-tone
            // transition rather than a single isolated loudness spike.
            if(f.rms>reference*3.5 && before.midi<0 && after.midi<0)
                continue;
            // A weak transient can falsely look like a different note. Demand
            // continuity if there is no strong onset.
            if(!attack && candidate.midi==lastMidi && f.ms-lastAt<260)continue;
            double confidence=conf(candidate.strength);
            if(confidence<.2)continue;
            long at=Math.max(0,f.ms);
            long length=sustain(frames,i,candidate.midi,gate);
            notes.add(new Chart.DetectedPitch(candidate.midi,at,length,confidence));
            lastAt=at;lastMidi=candidate.midi;
            // Optional second note: require an independent, stable fundamental.
            // The FFT may still confuse harmonics with actual chord tones.
            if(candidate.secondMidi>=0 && candidate.secondMidi!=candidate.midi &&
                candidate.secondStrength>=candidate.strength*.72 &&
                after.secondMidi==candidate.secondMidi && confidence>=.55){
                double secondConfidence=Math.min(.83,conf(candidate.secondStrength)*.8);
                if(secondConfidence>=.3){
                    long secondLength=sustain(frames,i,candidate.secondMidi,gate);
                    notes.add(new Chart.DetectedPitch(candidate.secondMidi,
                        at,secondLength,secondConfidence));
                }
            }
        }
        if(notes.size()<3)throw new IllegalArgumentException(
            "音階を十分に検出できませんでした。旋律のはっきりした曲をお試しください。");
        return notes;
    }
}
