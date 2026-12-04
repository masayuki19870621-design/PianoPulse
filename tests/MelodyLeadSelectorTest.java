package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

/** Synthetic fixture only; real mixed-song accuracy needs measured validation. */
public final class MelodyLeadSelectorTest {
    private static void yes(boolean value,String reason){
        if(!value)throw new AssertionError(reason);
    }
    private static Chart.DetectedPitch p(int midi,long at,int dur,double confidence){
        return new Chart.DetectedPitch(midi,at,dur,confidence);
    }
    private static boolean contains(List<Chart.Note> notes,int key,long at){
        for(Chart.Note n:notes)if(n.key==key && n.at==Chart.LEAD+at)return true;
        return false;
    }
    public static void main(String[] args){
        ArrayList<Chart.DetectedPitch> chord=new ArrayList<>();
        // The old MIDI sort always picked 48 (bass) in EASY, even when
        // 72 is an independent, credible top-line melodic note.
        chord.add(p(48,200,900,.93));
        chord.add(p(72,200,580,.86));
        chord.add(p(74,720,190,.91));
        chord.add(p(76,1240,190,.95));
        List<Chart.DetectedPitch> ordered=MelodyLeadSelector.order(chord);
        yes(ordered.get(0).midi==72,"lead must outrank simultaneous bass");
        yes(ordered.get(0).atMs==200 &&
            ordered.get(1).midi==48,"no pitch or onset fabrication");
        List<Chart.Note> easy=ImportedChartBuilder.build(chord,2400,0,24);
        List<Chart.Note> normal=ImportedChartBuilder.build(chord,2400,1,24);
        yes(contains(easy,12,200),"EASY plays main melody rather than bass");
        yes(!contains(easy,0,200),"EASY must not substitute bass");
        yes(contains(normal,12,200),"NORMAL keeps melody");
        yes(contains(normal,0,200),"NORMAL retains valid independent chord");
        // Higher but weak harmonic evidence is not promoted to lead.
        List<Chart.DetectedPitch> overtone=new ArrayList<>();
        overtone.add(p(60,100,510,.96));
        overtone.add(p(76,100,190,.42));
        yes(MelodyLeadSelector.order(overtone).get(0).midi==60,
            "do not reward a low-confidence high tone");
        // A single brief uncertain leap between well-supported neighbors
        // must not create an awkward false melodic jump.
        List<Chart.DetectedPitch> flicker=new ArrayList<>();
        flicker.add(p(60,100,160,.93));
        flicker.add(p(62,600,160,.92));
        flicker.add(p(79,950,130,.60));
        flicker.add(p(64,1300,170,.94));
        List<Chart.DetectedPitch> sequence=MelodyLeadSelector.order(flicker);
        yes(MelodyLeadSelector.isIsolatedSpike(sequence,2),"isolated octave error");
        List<Chart.Note> cleaner=ImportedChartBuilder.build(flicker,1900,1,24);
        List<Chart.Note> dense=ImportedChartBuilder.build(flicker,1900,2,24);
        yes(!contains(cleaner,19,950),"NORMAL rejects uncertain isolated leap");
        yes(contains(dense,19,950),"HARD retains edit-ready detected pitch");
        // Strong leaps and legitimate repeated melody notes remain intact.
        flicker.set(2,p(79,950,340,.95));
        sequence=MelodyLeadSelector.order(flicker);
        yes(!MelodyLeadSelector.isIsolatedSpike(sequence,2),
            "strong sustained leap must be preserved");
        List<Chart.DetectedPitch> repeats=new ArrayList<>();
        repeats.add(p(60,100,170,.92));
        repeats.add(p(60,580,170,.93));
        repeats.add(p(62,1060,180,.91));
        List<Chart.Note> repeated=ImportedChartBuilder.build(repeats,1600,0,24);
        yes(contains(repeated,0,100) && contains(repeated,0,580),
            "two real same-key onsets must both survive");
        System.out.println("PASS: melody-first chord ordering, conservative noise removal, rhythmic repeats");
    }
}
