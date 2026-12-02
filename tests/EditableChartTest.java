package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

public final class EditableChartTest {
    static void check(boolean ok,String label){
        if(!ok)throw new AssertionError(label);
    }
    static boolean rejects(Runnable r){
        try{r.run();return false;}
        catch(IllegalArgumentException expected){return true;}
    }
    public static void main(String[] args){
        List<Chart.DetectedPitch> signal=new ArrayList<>();
        signal.add(new Chart.DetectedPitch(60,200,900,.9));
        signal.add(new Chart.DetectedPitch(64,200,700,.8));
        signal.add(new Chart.DetectedPitch(62,1400,250,.8));
        signal.add(new Chart.DetectedPitch(67,2100,200,.9));
        EditableChart c=EditableChart.generated(signal,3200,ImportedChartBuilder.NORMAL);
        check(c.count()>=3,"generated notes");
        check(c.get(0).atMs==200,"timestamps contain no lead in");
        check(c.get(0).type==Chart.Note.HOLD,"generated hold preserved");
        check(c.get(0).lengthMs>=600,"hold length");
        String persisted=c.encode();
        EditableChart restored=EditableChart.decode(persisted,3200);
        check(restored.count()==c.count(),"round trip count");
        check(restored.encode().equals(persisted),"round trip exact");
        check(rejects(()->EditableChart.decode(persisted,3500)),"different file length");
        check(rejects(()->EditableChart.decode("not piano",3200)),"invalid header");
        check(rejects(()->EditableChart.decode("PPEDIT2\n3200\nx,12,0,0,0",3200)),
            "invalid numeric value");
        EditableChart.Event revised=new EditableChart.Event(3,450,
            Chart.Note.SLIDE,550,7);
        c.replace(0,revised);
        boolean found=false;
        for(EditableChart.Event n:c.snapshot())
            if(n.key==3 && n.atMs==450 && n.type==Chart.Note.SLIDE &&
                n.targetKey==7 && n.lengthMs==550)found=true;
        check(found,"editing pitch, time, length and slide target");
        int before=c.count();
        c.add(new EditableChart.Event(10,2900,Chart.Note.TAP,0,10));
        check(c.count()==before+1,"add note");
        check(c.get(c.count()-1).key==10,"sorted inserted");
        c.delete(c.count()-1);
        check(c.count()==before,"delete note");
        check(rejects(()->c.add(new EditableChart.Event(14,800,0,0,0))),
            "invalid key rejected");
        check(rejects(()->c.add(new EditableChart.Event(0,3299,0,0,0))),
            "outside song rejected");
        check(rejects(()->c.add(new EditableChart.Event(4,3000,1,500,4))),
            "duration outside song rejected");
        check(rejects(()->c.add(new EditableChart.Event(1,900,2,500,1))),
            "slide same target rejected");
        check(rejects(()->c.add(new EditableChart.Event(3,460,0,0,3))),
            "unplayable duplicate rejected");
        Chart playable=new Chart(c);
        check(playable.notes.size()==c.count(),"edited chart playback");
        Chart.Note slide=null;
        for(Chart.Note note:playable.notes)
            if(note.key==3 && note.at==Chart.LEAD+450)slide=note;
        check(slide!=null && slide.type==Chart.Note.SLIDE &&
            slide.until==Chart.LEAD+1000 && slide.targetKey==7,
            "edited slide carried into playable chart");
        check(playable.press(9,3,Chart.LEAD+450)==5,"edited slide starts");
        playable.move(9,7,Chart.LEAD+800);
        playable.advance(Chart.LEAD+1000);
        check(slide.verdict==1,"edited slide scores");
        Chart secondPlay=new Chart(c);
        for(Chart.Note n:secondPlay.notes)check(n.verdict==0,"new play has clean states");
        // Never allow the editor to generate an unplayable empty chart.
        while(c.count()>1)c.delete(0);
        check(rejects(()->c.delete(0)),"cannot delete last note");
        System.out.println("PASS: editor add/update/delete, persistence, validation and playable chart");
    }
}
