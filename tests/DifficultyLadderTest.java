package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

/** Six-level ladder with legacy IDs and saved edit compatibility. */
public final class DifficultyLadderTest {
    private static void ok(boolean condition,String detail){
        if(!condition)throw new AssertionError(detail);
    }
    private static boolean sameNote(Chart.Note candidate,Chart.Note original){
        return candidate.key==original.key&&candidate.at==original.at;
    }
    private static void subset(List<Chart.Note> sparse,List<Chart.Note> dense){
        for(Chart.Note note:sparse){
            boolean found=false;
            for(Chart.Note old:dense)if(sameNote(note,old)){found=true;break;}
            ok(found,"beginner chart must only remove real easy melody notes");
            ok(note.type==Chart.Note.TAP,"beginner uses one-finger taps");
        }
    }
    public static void main(String[] args){
        ok(ImportedChartBuilder.NAMES.length==6,"six options");
        int[] expected={ImportedChartBuilder.START,ImportedChartBuilder.BEGINNER,
            ImportedChartBuilder.EASY,ImportedChartBuilder.NORMAL,
            ImportedChartBuilder.ADVANCED,ImportedChartBuilder.HARD};
        for(int i=0;i<expected.length;i++){
            ok(ImportedChartBuilder.ORDER[i]==expected[i],"progression order");
            ok(ImportedChartBuilder.valid(expected[i]),"valid difficulty");
        }
        ok(ImportedChartBuilder.EASY==0 && ImportedChartBuilder.NORMAL==1
            && ImportedChartBuilder.HARD==2,"old editor and score IDs stable");
        ok(!ImportedChartBuilder.valid(-1) &&
            !ImportedChartBuilder.valid(6),"invalid IDs rejected");
        List<Chart.DetectedPitch> pitch=new ArrayList<>();
        for(int bar=0;bar<8;bar++){
            for(int step=0;step<4;step++){
                long at=200+bar*2000L+step*500L;
                pitch.add(new Chart.DetectedPitch(
                    60+(step*2+bar)%12,at,step==0?670:170,.95));
            }
        }
        long duration=16500;
        int previous=-1;
        ArrayList<List<Chart.Note>> stages=new ArrayList<>();
        for(int level:expected){
            List<Chart.Note> chart=ImportedChartBuilder.build(
                pitch,duration,level,24);
            ok(!chart.isEmpty(),"not empty: "+ImportedChartBuilder.NAMES[level]);
            ok(chart.size()>=previous,"ascending note density: "+
                ImportedChartBuilder.NAMES[level]);
            previous=chart.size();
            stages.add(chart);
            long last=-1;
            for(Chart.Note note:chart){
                ok(note.at>=last && note.at<Chart.LEAD+duration,
                    "timestamp bounded & sorted");
                last=note.at;
            }
        }
        ok(stages.get(0).size()<stages.get(1).size()
            && stages.get(1).size()<stages.get(2).size(),
            "beginner steps must feel noticeably less dense");
        subset(stages.get(0),stages.get(2));
        subset(stages.get(1),stages.get(2));
        int[] sparseMin={820,450};
        for(int i=0;i<2;i++)for(int n=1;n<stages.get(i).size();n++)
            ok(stages.get(i).get(n).at-stages.get(i).get(n-1).at>=sparseMin[i],
                "strict beginner tapping interval");
        EditableChart beginner=EditableChart.generated(pitch,duration,
            ImportedChartBuilder.BEGINNER,24);
        ok(EditableChart.decode(beginner.encode(),duration,24).encode()
            .equals(beginner.encode()),"new levels persist in PPEDIT3");
        EditableChart normal=EditableChart.generated(pitch,duration,
            ImportedChartBuilder.NORMAL,24);
        ok(EditableChart.decode(normal.encode(),duration,24).encode()
            .equals(normal.encode()),"legacy edited chart remains readable");
        System.out.println("DIFFICULTY_LEVELS "+
            stages.get(0).size()+" / "+stages.get(1).size()+" / "+
            stages.get(2).size()+" / "+stages.get(3).size()+" / "+
            stages.get(4).size()+" / "+stages.get(5).size());
        System.out.println("PASS: six step levels, easy subsets, legacy IDs and editor serialization");
    }
}
