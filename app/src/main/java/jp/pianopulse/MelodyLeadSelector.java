package jp.pianopulse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Prefer a plausible melodic line when one audio onset has multiple pitches.
 *
 * This does not separate vocals or transcribe harmony. The exact original
 * detected pitches and timestamps are preserved for every surviving event.
 */
final class MelodyLeadSelector {
    private MelodyLeadSelector(){}

    static ArrayList<Chart.DetectedPitch> order(List<Chart.DetectedPitch> input){
        ArrayList<Chart.DetectedPitch> events=new ArrayList<>();
        for(Chart.DetectedPitch event:input)
            if(event!=null)events.add(event);
        Collections.sort(events,new Comparator<Chart.DetectedPitch>(){
            @Override public int compare(Chart.DetectedPitch a,Chart.DetectedPitch b){
                int t=Long.compare(a.atMs,b.atMs);
                return t!=0?t:Integer.compare(a.midi,b.midi);
            }
        });
        ArrayList<Chart.DetectedPitch> result=new ArrayList<>(events.size());
        int previousMidi=-1;
        long previousAt=-10000L;
        for(int start=0;start<events.size();){
            int end=start+1;
            long at=events.get(start).atMs;
            while(end<events.size() && events.get(end).atMs==at)end++;
            double maxConfidence=0;
            for(int k=start;k<end;k++)
                maxConfidence=Math.max(maxConfidence,events.get(k).confidence);
            // Disqualify very weak upper harmonics; a brighter register by
            // itself does not prove that the upper tone is the melody.
            double floor=Math.max(.30,maxConfidence-.24);
            int low=127;
            for(int k=start;k<end;k++)if(events.get(k).confidence>=floor)
                low=Math.min(low,events.get(k).midi);
            if(low==127)low=events.get(start).midi;
            int lead=start;
            double best=-Double.MAX_VALUE;
            for(int k=start;k<end;k++){
                Chart.DetectedPitch note=events.get(k);
                if(note.confidence<floor)continue;
                int above=Math.max(0,Math.min(12,note.midi-low));
                double strength=note.confidence;
                double melodyRegister=.035*above;
                double sustain=.045*Math.max(0,Math.min(1,note.durationMs/800.0));
                double continuity=0;
                if(previousMidi>=0 && at>=previousAt && at-previousAt<800){
                    int step=Math.abs(note.midi-previousMidi);
                    // Penalize huge instant jumps, not legitimate intervals.
                    continuity=-.017*Math.max(0,Math.min(10,step-5));
                }
                double score=strength+melodyRegister+sustain+continuity;
                if(score>best){best=score;lead=k;}
            }
            result.add(events.get(lead));
            previousMidi=events.get(lead).midi;
            previousAt=at;
            for(int k=start;k<end;k++)if(k!=lead)result.add(events.get(k));
            start=end;
        }
        return result;
    }

    /**
     * Remove only isolated, weak, short-lived pitch excursions bracketed
     * by two strong, nearby notes in the same musical contour.
     */
    static boolean isIsolatedSpike(List<Chart.DetectedPitch> sorted,int index){
        Chart.DetectedPitch suspect=sorted.get(index);
        if(suspect.confidence>=.72 || suspect.durationMs>260)return false;
        if(index==0 || index==sorted.size()-1)return false;
        if(sorted.get(index-1).atMs==suspect.atMs ||
           sorted.get(index+1).atMs==suspect.atMs)return false;
        int before=index-1;
        while(before>0 && sorted.get(before-1).atMs==sorted.get(before).atMs)
            before--;
        Chart.DetectedPitch previous=sorted.get(before);
        Chart.DetectedPitch next=sorted.get(index+1);
        long left=suspect.atMs-previous.atMs;
        long right=next.atMs-suspect.atMs;
        if(left<150 || right<150 || left>700 || right>700)return false;
        if(previous.confidence<.78 || next.confidence<.78)return false;
        if(Math.abs(previous.midi-next.midi)>5)return false;
        return Math.abs(suspect.midi-previous.midi)>=12 &&
               Math.abs(suspect.midi-next.midi)>=12;
    }
}
