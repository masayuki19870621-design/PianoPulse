package jp.pianopulse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Deterministic, offline difficulty adaptation of estimated note events.
 * Does not pretend that music source separation is exact.
 */
final class ImportedChartBuilder {
    // 0..2 are legacy IDs. DO NOT renumber: saved user-edited charts
    // and best scores include these IDs in their storage keys.
    static final int EASY=0,NORMAL=1,HARD=2;
    static final int START=3,BEGINNER=4,ADVANCED=5;
    static final String[] NAMES={"EASY","NORMAL","HARD",
        "START","BEGINNER","ADVANCED"};
    static final int[] ORDER={START,BEGINNER,EASY,NORMAL,ADVANCED,HARD};
    private ImportedChartBuilder(){}

    static boolean valid(int difficulty){
        return difficulty>=0 && difficulty<NAMES.length;
    }

    /**
     * Two entry levels are strictly a subset of the legacy EASY melody.
     * This keeps familiar notes while removing the need for fast tapping;
     * no new pitch, timing, simultaneous chord or hold is invented.
     */
    private static List<Chart.Note> simplifyEasy(List<Chart.Note> easy,
                                                 int difficulty){
        final long spacing=difficulty==START?820:450;
        final int phraseLimit=difficulty==START?2:3;
        final long phraseLength=2000;
        ArrayList<Chart.Note> out=new ArrayList<>();
        long last=-100000,previousPhrase=Long.MIN_VALUE;
        int inPhrase=0;
        for(Chart.Note note:easy){
            long originalMs=note.at-Chart.LEAD;
            long phrase=originalMs/phraseLength;
            if(phrase!=previousPhrase){inPhrase=0;previousPhrase=phrase;}
            if(inPhrase>=phraseLimit || note.at-last<spacing)continue;
            out.add(new Chart.Note(note.key,note.at));
            last=note.at;inPhrase++;
        }
        return out;
    }

    static List<Chart.Note> build(List<Chart.DetectedPitch> detected,long duration,int difficulty) {
        return build(detected,duration,difficulty,12);
    }
    /** Legacy callers preserve their original 12/24-key signature. */
    static List<Chart.Note> build(List<Chart.DetectedPitch> detected,long duration,int difficulty,int keys) {
        return build(detected,duration,difficulty,keys,null);
    }
    /** Legacy generation (including its prior edited-chart ID semantics). */
    static List<Chart.Note> build(List<Chart.DetectedPitch> detected,long duration,
                                  int difficulty,int keys,float[] waveform) {
        return build(detected,duration,difficulty,keys,waveform,false);
    }
    /** Waveform is a loudness hint; melodyOnly is an explicit user option. */
    static List<Chart.Note> build(List<Chart.DetectedPitch> detected,long duration,
                                  int difficulty,int keys,float[] waveform,
                                  boolean melodyOnly) {
        PianoKeys.validate(keys);
        if(!valid(difficulty))throw new IllegalArgumentException("invalid difficulty");
        if(detected==null || duration<=0)throw new IllegalArgumentException("no detections");
        List<Chart.DetectedPitch> material=melodyOnly?
            MelodyOnlyFilter.only(detected):detected;
        if(difficulty==START || difficulty==BEGINNER)
            return simplifyEasy(build(material,duration,EASY,keys,waveform,false),difficulty);
        // At a simultaneous onset, MIDI ascending is NOT melody ordering:
        // EASY used to choose the bass note and discard the actual lead.
        ArrayList<Chart.DetectedPitch> events=MelodyLeadSelector.order(material);
        final long minGap=difficulty==EASY?350:difficulty==NORMAL?175:
            difficulty==ADVANCED?140:110;
        final double threshold=difficulty==EASY?.40:difficulty==NORMAL?.25:
            difficulty==ADVANCED?.235:.20;
        final int maxChord=difficulty==EASY?1:difficulty==HARD?3:2;
        final long beat=estimatePulse(events);
        final boolean pulseReliable=beat>0;
        final long phraseMs=pulseReliable?beat*4:2100;
        final long anchor=pulseReliable?firstReliableOnset(events):0;
        ArrayList<Chart.Note> out=new ArrayList<>();
        long lastGroup=-10000L;
        int groupCount=0,lastLeadKey=-1,phraseId=-1,phraseNotes=0;
        int lastLeadMidi=-1;
        for(int eventIndex=0;eventIndex<events.size();eventIndex++) {
            Chart.DetectedPitch event=events.get(eventIndex);
            if(event.midi<0 || event.atMs<0 || event.atMs>=duration
                || event.confidence<threshold)continue;
            // Lead-only in the four gentler modes. Accompaniment is an
            // optional separate voice for advanced/hard, never a melody.
            if(event.accompaniment && difficulty!=ADVANCED &&
               difficulty!=HARD)continue;
            // A short, uncertain octave/fifth flicker between two solid
            // melodic notes is usually a spurious FFT overtone. HARD still
            // offers it for users who want to edit a denser chart.
            if(difficulty!=HARD && MelodyLeadSelector.isIsolatedSpike(events,eventIndex))
                continue;
            float local=localEnergy(waveform,event.atMs,duration);
            if(local<.20f && event.confidence<threshold+.10)continue;
            if(local<.35f && event.confidence<threshold+.045)continue;
            // Avoid dense invented-feeling passages in genuinely quiet
            // sections: retain only clear, melodic onsets, not FFT debris.
            if(local<.28f && event.confidence<(difficulty==HARD?.62:.69))
                continue;
            int key=PianoKeys.midiToKey(event.midi,keys);
            long measured=event.atMs;
            if(pulseReliable){
                long half=beat/2;
                long aligned=anchor+Math.round((measured-anchor)/(double)half)*half;
                if(Math.abs(measured-aligned)<=26)measured=Math.max(0,aligned);
            }
            long at=Chart.LEAD+measured;
            if(out.size()>=1500)break;
            int section=(int)(measured/phraseMs);
            if(section!=phraseId){phraseId=section;phraseNotes=0;}
            int maxPerPhrase=difficulty==EASY?5:difficulty==NORMAL?9:
                difficulty==ADVANCED?11:13;
            // Give quieter phrases more breathing room, without inventing
            // any notes or shifting the timing of measured onsets.
            int phraseLimit=local<.40f?Math.max(2,maxPerPhrase-2):maxPerPhrase;
            if(phraseNotes>=phraseLimit)continue;
            boolean newGroup=at-lastGroup>=minGap;
            if(newGroup) {
                // A short-time, far-away note is uncomfortable on a tablet.
                int step=lastLeadKey<0?0:Math.abs(key-lastLeadKey);
                long travel=at-lastGroup;
                int reach=difficulty==EASY?7:difficulty==NORMAL?10:
                    difficulty==ADVANCED?12:15;
                if(travel<260 && step>reach && event.confidence<.98)continue;
                if(difficulty==EASY && travel<430 && step>11)continue;
                if(difficulty==NORMAL && travel<360 && step>16)continue;
                // The same pitch class can fold across octaves on a 12-key
                // display. Suppress physically implausible leaps in 24-key
                // mode, but never transpose a note to fabricate a bridge.
                if(keys==24 && lastLeadMidi>=0 && travel<330 &&
                    Math.abs(event.midi-lastLeadMidi)>17 &&
                    event.confidence<.90)continue;
            } else if(difficulty==EASY || groupCount>=maxChord
                    || at-lastGroup>55) {
                continue;
            } else {
                // Conservative multi-finger chords: high confidence and
                // limited horizontal span. Do not turn FFT overtone noise
                // into difficult accidental chords.
                if(event.confidence<(difficulty==NORMAL?.67:
                    difficulty==ADVANCED?.63:.59))continue;
                int lo=key,hi=key;
                for(int j=out.size()-1;j>=0;j--){
                    Chart.Note previous=out.get(j);
                    if(previous.at<lastGroup)break;
                    lo=Math.min(lo,previous.key);hi=Math.max(hi,previous.key);
                }
                int maxSpan=difficulty==NORMAL?(keys==24?14:9):
                    difficulty==ADVANCED?(keys==24?15:10):
                    (keys==24?17:11);
                if(hi-lo>maxSpan)continue;
            }
            boolean sameKey=false;
            for(int i=out.size()-1;i>=0;i--){
                Chart.Note previous=out.get(i);
                if(previous.at<at-minGap)break;
                if(previous.key==key){sameKey=true;break;}
            }
            if(sameKey)continue;
            // A HOLD should not cover a later independently detected note
            // on the same physical key, including octave-folding on 12 keys.
            long maxEnd=Math.min(Chart.LEAD+duration,at+Math.max(80,event.durationMs));
            long heldDuration=maxEnd-at;
            boolean hold=difficulty!=EASY && event.confidence>=.48 &&
                heldDuration>=(difficulty==HARD?430:
                    difficulty==ADVANCED?520:600);
            if(hold){
                // Avoid a HOLD colliding with the next event of the same pitch.
                for(Chart.DetectedPitch later:events) {
                    if(later.atMs<=event.atMs)continue;
                    if(later.midi>=0 && later.confidence>=threshold &&
                       PianoKeys.midiToKey(later.midi,keys)==key){
                        maxEnd=Math.min(maxEnd,Chart.LEAD+later.atMs-120);
                        break;
                    }
                }
                if(maxEnd-at<(difficulty==HARD?430:
                    difficulty==ADVANCED?520:600))hold=false;
            }
            out.add(hold?new Chart.Note(key,at,Chart.Note.HOLD,maxEnd,key):
                new Chart.Note(key,at));
            // Only an actually emitted note may advance melodic context:
            // a suppressed duplicate must not steal the next onset slot.
            if(newGroup){
                lastGroup=at;
                lastLeadKey=key;
                lastLeadMidi=event.midi;
                groupCount=0;
            }
            groupCount++;phraseNotes++;
        }
        return out;
    }

    /** Only a consistent onset pulse authorizes any tiny timing correction. */
    private static long estimatePulse(List<Chart.DetectedPitch> events){
        ArrayList<Long> gaps=new ArrayList<>();
        ArrayList<Long> starts=new ArrayList<>();
        long last=-10000;
        for(Chart.DetectedPitch event:events){
            if(event==null||event.confidence<.62||event.atMs-last<95)continue;
            if(last>=0){
                long delta=event.atMs-last;
                if(delta>=230&&delta<=900)gaps.add(delta);
            }
            last=event.atMs;
            starts.add(last);
        }
        if(gaps.size()<6||starts.size()<8)return -1;
        Collections.sort(gaps);
        long median=gaps.get(gaps.size()/2);
        long candidate=median<355?median*2:median;
        if(candidate<360||candidate>900)return -1;
        long zero=starts.get(0);int onGrid=0;
        for(long at:starts){
            double phase=(at-zero)/(candidate*.5);
            if(Math.abs(phase-Math.rint(phase))*candidate*.5<=46)onGrid++;
        }
        return onGrid>=Math.ceil(starts.size()*.70)?candidate:-1;
    }
    private static long firstReliableOnset(List<Chart.DetectedPitch> events){
        for(Chart.DetectedPitch event:events)
            if(event!=null&&event.confidence>=.62)return event.atMs;
        return 0;
    }
    private static float localEnergy(float[] envelope,long at,long duration){
        if(envelope==null||envelope.length<8||duration<=0)return .65f;
        int pos=(int)Math.min(envelope.length-1,
            Math.max(0,at*(long)envelope.length/duration));
        int radius=(int)Math.max(2,Math.min(55,350L*envelope.length/duration));
        float peak=0;
        for(int i=Math.max(0,pos-radius);i<=Math.min(envelope.length-1,pos+radius);i++)
            if(Float.isFinite(envelope[i]))peak=Math.max(peak,envelope[i]);
        return Math.min(1,Math.max(0,peak));
    }
}
