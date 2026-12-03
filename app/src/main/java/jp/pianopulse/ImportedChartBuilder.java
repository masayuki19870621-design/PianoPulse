package jp.pianopulse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Deterministic, offline difficulty adaptation of estimated note events.
 * Does not pretend that music source separation is exact.
 */
final class ImportedChartBuilder {
    static final int EASY=0,NORMAL=1,HARD=2;
    static final String[] NAMES={"EASY","NORMAL","HARD"};
    private ImportedChartBuilder(){}

    static List<Chart.Note> build(List<Chart.DetectedPitch> detected,long duration,int difficulty) {
        return build(detected,duration,difficulty,12);
    }
    static List<Chart.Note> build(List<Chart.DetectedPitch> detected,long duration,int difficulty,int keys) {
        PianoKeys.validate(keys);
        if(difficulty<EASY || difficulty>HARD)throw new IllegalArgumentException("invalid difficulty");
        if(detected==null)throw new IllegalArgumentException("no detections");
        ArrayList<Chart.DetectedPitch> events=new ArrayList<>(detected);
        Collections.sort(events,new Comparator<Chart.DetectedPitch>(){
            @Override public int compare(Chart.DetectedPitch a,Chart.DetectedPitch b){
                int d=Long.compare(a.atMs,b.atMs);
                return d!=0?d:Integer.compare(a.midi,b.midi);
            }
        });
        final long minGap=difficulty==EASY?350:difficulty==NORMAL?175:105;
        final double threshold=difficulty==EASY?.38:difficulty==NORMAL?.25:.18;
        final int maxChord=difficulty==EASY?1:difficulty==NORMAL?2:3;
        ArrayList<Chart.Note> out=new ArrayList<>();
        long lastGroup=-10000L;
        int groupCount=0;
        for(Chart.DetectedPitch event:events) {
            if(event.midi<0 || event.atMs<0 || event.atMs>=duration+200
                || event.confidence<threshold)continue;
            int key=PianoKeys.midiToKey(event.midi,keys);
            long at=Chart.LEAD+event.atMs;
            if(out.size()>=1500)break;
            if(at-lastGroup>=minGap) {
                lastGroup=at;
                groupCount=0;
            } else if(difficulty==EASY || groupCount>=maxChord
                    || at-lastGroup>55) {
                continue;
            }
            boolean sameKey=false;
            for(int i=out.size()-1;i>=0;i--){
                Chart.Note previous=out.get(i);
                if(previous.at<at-minGap)break;
                if(previous.key==key){sameKey=true;break;}
            }
            if(sameKey)continue;
            long maxEnd=Math.min(Chart.LEAD+duration,at+Math.max(80,event.durationMs));
            long heldDuration=maxEnd-at;
            boolean hold=difficulty!=EASY && event.confidence>=.48 &&
                heldDuration>=(difficulty==HARD?430:600);
            if(hold){
                // Avoid a HOLD colliding with the next event of the same pitch.
                for(Chart.DetectedPitch later:events) {
                    if(later.atMs<=event.atMs)continue;
                    if(PianoKeys.midiToKey(later.midi,keys)==key){
                        maxEnd=Math.min(maxEnd,Chart.LEAD+later.atMs-120);
                        break;
                    }
                }
                if(maxEnd-at<(difficulty==HARD?430:600))hold=false;
            }
            out.add(hold?new Chart.Note(key,at,Chart.Note.HOLD,maxEnd,key):
                new Chart.Note(key,at));
            groupCount++;
        }
        return out;
    }
}
