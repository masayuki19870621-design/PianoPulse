package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

/** Pure JVM spectra: the actual supplied song is NOT embedded in any fixture. */
public final class PianoMelodyExtractorTest {
    private static void check(boolean ok,String reason){
        if(!ok)throw new AssertionError(reason);
    }
    private static int count(List<Chart.DetectedPitch> list,int midi){
        int total=0;
        for(Chart.DetectedPitch p:list)if(p.midi==midi)total++;
        return total;
    }
    public static void main(String[] args){
        List<PianoMelodyExtractor.Frame> frames=new ArrayList<>();
        // A loud bass chord and independent, quieter top melody.
        int[] melody={72,74,76,77,79,77,76,74,72,74,76,79};
        for(int i=0;i<300;i++){
            long at=i*46L;
            float[] profile=new float[PianoMelodyExtractor.COUNT];
            for(int k=0;k<melody.length;k++){
                long start=160+k*1000L;
                long bassAge=at-(start-220);
                if(bassAge>=0 && bassAge<1350){
                    profile[57-PianoMelodyExtractor.LOW]+=
                        (float)(9*Math.exp(-bassAge/950.0));
                    profile[64-PianoMelodyExtractor.LOW]+=
                        (float)(3*Math.exp(-bassAge/880.0));
                }
                long topAge=at-start;
                if(topAge>=0 && topAge<690){
                    profile[melody[k]-PianoMelodyExtractor.LOW]+=
                        (float)(3*Math.exp(-topAge/490.0));
                }
            }
            frames.add(new PianoMelodyExtractor.Frame(at,profile));
        }
        List<Chart.DetectedPitch> picked=PianoMelodyExtractor.extract(frames);
        check(picked.size()>=8,"detect distinct melody onsets");
        check(count(picked,72)>0 && count(picked,76)>0 &&
            count(picked,79)>0,"top voice survives stronger bass");
        check(count(picked,57)<picked.size()/3,
            "bass cannot dominate melody chart");
        check(PianoMelodyExtractor.usable(picked,new ArrayList<Chart.DetectedPitch>()),
            "independent attacks activate new analyzer");
        List<Chart.DetectedPitch> legacy=new ArrayList<>();
        legacy.add(new Chart.DetectedPitch(57,173,500,.94));
        legacy.add(new Chart.DetectedPitch(64,180,500,.87));
        List<Chart.DetectedPitch> mix=PianoMelodyExtractor.withOptionalChords(
            picked,legacy);
        for(Chart.DetectedPitch p:mix){
            boolean wasLead=false;
            for(Chart.DetectedPitch lead:picked)
                if(p==lead){wasLead=true;break;}
            if(!wasLead)
                check(p.accompaniment,"only newly appended notes are accompaniment");
        }
        List<Chart.Note> easy=ImportedChartBuilder.build(mix,14000,
            ImportedChartBuilder.EASY,24);
        List<Chart.Note> hard=ImportedChartBuilder.build(mix,14000,
            ImportedChartBuilder.HARD,24);
        check(!easy.isEmpty() && hard.size()>=easy.size(),
            "playable melody-first charts in existing difficulty ladder");
        check(!PianoMelodyExtractor.usable(
            new ArrayList<Chart.DetectedPitch>(),legacy),
            "fallback is required when melody evidence is insufficient");
        System.out.println("Piano melody attacks="+picked.size());
        System.out.println("PASS: independent high-line attacks, bass suppression, fallback");
    }
}
