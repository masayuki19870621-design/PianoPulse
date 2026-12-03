package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

public final class TwoOctaveTest {
    static void check(boolean ok,String message){if(!ok)throw new AssertionError(message);}
    static boolean rejects(Runnable r){
        try{r.run();return false;}catch(IllegalArgumentException expected){return true;}
    }
    public static void main(String[] args){
        check(PianoKeys.whiteCount(12)==7 && PianoKeys.whiteCount(24)==14,"white key counts");
        check(PianoKeys.midiToKey(60,24)==0,"C4");
        check(PianoKeys.midiToKey(71,24)==11,"B4");
        check(PianoKeys.midiToKey(72,24)==12,"C5");
        check(PianoKeys.midiToKey(83,24)==23,"B5");
        check(PianoKeys.midiToKey(48,24)==0,"transpose bass to C4");
        check(PianoKeys.midiToKey(95,24)==23,"transpose treble to B5");
        check(PianoKeys.midiToKey(72,12)==0,"legacy octave folding");
        check(rejects(()->PianoKeys.validate(18)),"reject invalid key count");
        for(int keys:new int[]{12,24}){
            for(int key=0;key<keys;key++){
                float center=PianoKeys.center(key,5,420,keys);
                int touched=PianoKeys.keyAt(center-5,420,
                    PianoKeys.isBlack(key)?.25f:.83f,keys);
                check(touched==key,"touch/draw center match "+keys+" key "+key+" got "+touched);
                check(TimelineMath.yToKey(TimelineMath.keyToY(key,90,500,keys),
                    90,500,keys)==key,"editor pitch row "+keys+" key "+key);
            }
        }
        List<Chart.DetectedPitch> events=new ArrayList<>();
        events.add(new Chart.DetectedPitch(60,200,180,.9));
        events.add(new Chart.DetectedPitch(72,200,180,.9));
        events.add(new Chart.DetectedPitch(76,950,800,.85));
        events.add(new Chart.DetectedPitch(64,1800,130,.9));
        EditableChart legacy=EditableChart.generated(events,3400,
            ImportedChartBuilder.NORMAL,12);
        EditableChart wide=EditableChart.generated(events,3400,
            ImportedChartBuilder.NORMAL,24);
        check(legacy.keyCount()==12 && wide.keyCount()==24,"keyboard mode preserved");
        check(wide.count()>legacy.count(),"octave notes no longer collapsed");
        check(wide.get(0).key==0 && wide.get(1).key==12,"lower and upper C independent");
        EditableChart saved=EditableChart.decode(wide.encode(),3400,24);
        check(saved.count()==wide.count() && saved.keyCount()==24,"PPEDIT3 roundtrip");
        check(saved.encode().equals(wide.encode()),"24-key persistence exact");
        check(rejects(()->EditableChart.decode(wide.encode(),3400)),"12-key reader rejects 24");
        check(rejects(()->EditableChart.decode(legacy.encode(),3400,24)),"24-key reader rejects old chart");
        check(EditableChart.decode(legacy.encode(),3400).keyCount()==12,
            "old PPEDIT2 remains compatible");
        Chart playable=new Chart(saved);
        check(playable.keyCount==24,"playable 24-note chart");
        check(playable.press(3,0,Chart.LEAD+200)==1,"first octave C pressed");
        check(playable.press(4,12,Chart.LEAD+200)==1,"second octave C independent chord");
        check(playable.perfect==2,"both octave C notes score");
        check(rejects(()->saved.add(new EditableChart.Event(24,2700,0,0,24))),
            "out-of-range key rejected");
        System.out.println("PASS: 24-key layout, 2-octave pitches, chord, edit format and legacy compatibility");
    }
}
