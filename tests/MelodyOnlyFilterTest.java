package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

/** Note-event isolation and legacy saved-chart compatibility. */
public final class MelodyOnlyFilterTest {
    static void ok(boolean value,String reason){if(!value)throw new AssertionError(reason);}
    static Chart.DetectedPitch note(int midi,long at,double confidence){
        return new Chart.DetectedPitch(midi,at,230,confidence);
    }
    public static void main(String[] args){
        List<Chart.DetectedPitch> notes=new ArrayList<>();
        int[] melody={72,74,76,74,72,69,67,69,72,74};
        for(int i=0;i<melody.length;i++){
            long t=200+i*450L;
            notes.add(note(melody[i],t,.85));
            // Many loud low notes and some independent upper right-hand line.
            notes.add(note(52+(i%3),t,.96));
            notes.add(new Chart.DetectedPitch(59,t,650,.92,true));
        }
        List<Chart.DetectedPitch> picked=MelodyOnlyFilter.only(notes);
        ok(picked.size()==melody.length,"exactly one note per melodic onset");
        for(int i=0;i<melody.length;i++){
            ok(picked.get(i).midi==melody[i],
                "right-hand melody preferred over louder low accompaniment");
            ok(!picked.get(i).accompaniment,"accompaniment excluded entirely");
        }
        List<Chart.Note> original=ImportedChartBuilder.build(notes,5200,
            ImportedChartBuilder.HARD,24,null,false);
        List<Chart.Note> solo=ImportedChartBuilder.build(notes,5200,
            ImportedChartBuilder.HARD,24,null,true);
        ok(solo.size()>0&&solo.size()<original.size(),
            "HARD main melody mode must also remove accompaniment");
        EditableChart editable=EditableChart.generated(notes,5200,
            ImportedChartBuilder.EASY,24,null,true);
        ok(editable.count()>0,"melody-only editor is playable");
        ok(EditableChart.decode(editable.encode(),5200,24).encode()
            .equals(editable.encode()),"no new storage format required");
        List<Chart.DetectedPitch> bassOnly=new ArrayList<>();
        bassOnly.add(note(53,120,.9));
        bassOnly.add(note(55,580,.91));
        bassOnly.add(note(57,1020,.90));
        ok(MelodyOnlyFilter.only(bassOnly).size()==3,
            "low-register melodies still supported in isolation");
        List<Chart.DetectedPitch> withGhost=new ArrayList<>(notes);
        withGhost.add(note(84,222,.55)); // weak octave echo on melody C5
        withGhost.add(note(78,444,.48)); // weak non-musical transient
        List<Chart.DetectedPitch> cleaned=MelodyOnlyFilter.only(withGhost);
        ok(cleaned.size()==melody.length,
            "weak octave ghosts and non-melodic transients are suppressed");
        System.out.println("PASS: melody-only notes, bass removed, weak artifacts, saved chart roundtrip");
    }
}
