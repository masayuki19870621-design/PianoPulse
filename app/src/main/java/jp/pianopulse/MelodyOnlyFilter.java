package jp.pianopulse;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/**
 * Select ONE melodic note per onset from the estimated voice, without
 * converting bass/accompaniment into mandatory playable keys.
 *
 * Not source separation: it filters note-event estimates, not PCM audio.
 */
final class MelodyOnlyFilter {
    private MelodyOnlyFilter(){}
    static List<Chart.DetectedPitch> only(List<Chart.DetectedPitch> detected){
        ArrayList<Chart.DetectedPitch> notes=new ArrayList<>();
        if(detected==null)return notes;
        for(Chart.DetectedPitch p:detected){
            if(p!=null && !p.accompaniment && p.midi>=48 && p.midi<=95
                && p.atMs>=0 && p.confidence>=.68)notes.add(p);
        }
        Collections.sort(notes,new Comparator<Chart.DetectedPitch>(){
            @Override public int compare(Chart.DetectedPitch a,Chart.DetectedPitch b){
                int at=Long.compare(a.atMs,b.atMs);
                return at!=0?at:Integer.compare(b.midi,a.midi);
            }
        });
        if(notes.isEmpty())return notes;

        // Estimate the active right-hand register from the whole track.
        // A fixed C5 gate would reject tunes whose melody is below C5.
        ArrayList<Integer> upper=new ArrayList<>();
        for(Chart.DetectedPitch p:notes)
            if(p.midi>=65 && p.midi<=88 && p.confidence>=.55)
                upper.add(p.midi);
        Collections.sort(upper);
        boolean upperVoice=upper.size()>=Math.max(5,notes.size()/4);
        int floor=upperVoice?Math.max(62,
            Math.min(70,upper.get(upper.size()/2)-7)):55;
        ArrayList<Chart.DetectedPitch> result=new ArrayList<>();
        for(int i=0;i<notes.size();){
            int j=i+1;
            long start=notes.get(i).atMs;
            while(j<notes.size()&&notes.get(j).atMs-start<=100)j++;
            Chart.DetectedPitch chosen=null;
            double best=-1e10;
            for(int k=i;k<j;k++){
                Chart.DetectedPitch p=notes.get(k);
                if(upperVoice && p.midi<floor)continue;
                // Onset directly under a much stronger upper note is
                // typically the chord's left hand, not a distinct lead.
                boolean lowerChord=false;
                if(upperVoice && p.midi<=floor+1)
                    for(Chart.DetectedPitch higher:notes){
                        if(higher==p)continue;
                        if(Math.abs(higher.atMs-p.atMs)<=510 &&
                           higher.midi>=p.midi+7 && higher.confidence>=.77){
                            lowerChord=true;break;
                        }
                    }
                if(lowerChord)continue;
                // Faint C6-like octave ghosts often appear immediately
                // after a real C5 attack in the FFT piano recording.
                boolean echo=false;
                if(p.confidence<.92)
                    for(int q=result.size()-1;q>=0;q--){
                        Chart.DetectedPitch prev=result.get(q);
                        if(p.atMs-prev.atMs>300)break;
                        if(p.midi-prev.midi==12){echo=true;break;}
                    }
                if(echo)continue;
                double value=p.confidence;
                value+=.02*Math.max(0,Math.min(12,p.midi-floor));
                value+=.045*Math.min(1,p.durationMs/600.0);
                if(!result.isEmpty()){
                    Chart.DetectedPitch prev=result.get(result.size()-1);
                    long interval=p.atMs-prev.atMs;
                    if(interval<1000){
                        int leap=Math.abs(p.midi-prev.midi);
                        value-=.035*Math.max(0,leap-5);
                        if(leap<=5)value+=.07;
                    }
                }
                if(value>best){best=value;chosen=p;}
            }
            // The melody need not sound at every accompaniment attack.
            if(chosen!=null && (result.isEmpty() ||
                chosen.atMs-result.get(result.size()-1).atMs>=130))
                result.add(chosen);
            i=j;
        }
        return result;
    }
}
