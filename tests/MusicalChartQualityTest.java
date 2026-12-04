package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

/** Synthetic fixture QA only: real player enjoyment requires a tablet playtest. */
public final class MusicalChartQualityTest {
    private static void ok(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    private static List<Chart.DetectedPitch> melody(){
        ArrayList<Chart.DetectedPitch> result=new ArrayList<>();
        for(int bar=0;bar<6;bar++)for(int beat=0;beat<4;beat++){
            long at=200+bar*2000L+beat*500L;
            int midi=new int[]{60,62,64,67}[beat]+(bar>=4?12:0);
            result.add(new Chart.DetectedPitch(midi,at,beat==0?700:170,.95));
            if(bar>=4&&beat==0)
                result.add(new Chart.DetectedPitch(76,at,170,.81));
            // Noisy off-beat extra; confidence is not enough for a note.
            result.add(new Chart.DetectedPitch(83,at+145,100,.19));
        }
        return result;
    }
    private static int rapidLeaps(List<Chart.Note> notes,int maxSemitones){
        int n=0;
        for(int i=1;i<notes.size();i++){
            Chart.Note a=notes.get(i-1),b=notes.get(i);
            if(b.at>a.at&&b.at-a.at<260&&Math.abs(b.key-a.key)>maxSemitones)n++;
        }
        return n;
    }
    private static int[][] summary(List<Chart.Note> notes){
        int[][] s=new int[1][2];
        for(int i=0;i<notes.size();i++){
            if(notes.get(i).type==Chart.Note.HOLD)s[0][0]++;
            if(i>0&&notes.get(i).at==notes.get(i-1).at)s[0][1]++;
        }
        return s;
    }
    public static void main(String[] args){
        List<Chart.DetectedPitch> source=melody();
        float[] energy=new float[1200];
        for(int i=0;i<energy.length;i++)energy[i]=i<800?.43f:.9f;
        List<Chart.Note> easy=ImportedChartBuilder.build(source,12500,0,24,energy);
        List<Chart.Note> normal=ImportedChartBuilder.build(source,12500,1,24,energy);
        List<Chart.Note> hard=ImportedChartBuilder.build(source,12500,2,24,energy);
        ok(!easy.isEmpty()&&easy.size()<=normal.size()&&normal.size()<=hard.size(),
            "Sensible EASY / NORMAL / HARD density");
        ok(rapidLeaps(easy,7)==0&&rapidLeaps(normal,10)==0,
            "No instantaneous extreme jumps");
        for(Chart.Note n:easy)ok(n.type==Chart.Note.TAP,"EASY is single tap");
        int[][] stats=summary(normal);
        ok(stats[0][0]>=1&&stats[0][1]>=1,"NORMAL still sustains and chords");
        for(List<Chart.Note> chart:new List[]{easy,normal,hard}){
            long previous=-1;
            for(int i=0;i<chart.size();i++){
                Chart.Note n=chart.get(i);
                ok(n.at>=previous&&n.at>=Chart.LEAD&&n.at<Chart.LEAD+12500,
                    "Media note ordering and bounds");
                previous=n.at;
                ok((n.at-Chart.LEAD)%500!=345,"No fake offbeat noise");
                for(int j=0;j<i;j++)if(n.key==chart.get(j).key
                    &&Math.abs(n.at-chart.get(j).at)<80)
                    throw new AssertionError("Overlapping duplicate key");
            }
        }
        EditableChart saved=EditableChart.generated(source,12500,1,24,energy);
        ok(EditableChart.decode(saved.encode(),12500,24).encode()
            .equals(saved.encode()),"PPEDIT3 saved chart compatibility");
        ok(EditableChart.generated(source,12500,1,12,energy).keyCount()==12,
            "Legacy 12 key support");
        List<Chart.DetectedPitch> rubato=new ArrayList<>();
        for(long at:new long[]{147,537,1109,1832,2717})
            rubato.add(new Chart.DetectedPitch(60,at,160,.9));
        List<Chart.Note> loose=ImportedChartBuilder.build(rubato,3300,1,12);
        ok(loose.get(0).at==Chart.LEAD+147&&loose.get(1).at==Chart.LEAD+537,
            "Unreliable grid must not alter original note times");
        // A quiet segment must not become harder than the same detected
        // phrase in a loud segment. No synthetic note is added.
        List<Chart.DetectedPitch> dense=new ArrayList<>();
        for(int i=0;i<14;i++)dense.add(new Chart.DetectedPitch(
            60+i%5,100+i*160L,160,.82));
        float[] quiet=new float[200],loud=new float[200];
        java.util.Arrays.fill(quiet,.30f);
        java.util.Arrays.fill(loud,.85f);
        List<Chart.Note> quietHard=ImportedChartBuilder.build(
            dense,3200,2,24,quiet);
        List<Chart.Note> loudHard=ImportedChartBuilder.build(
            dense,3200,2,24,loud);
        ok(quietHard.size()<=loudHard.size(),
            "quiet sections cannot be denser than loud sections");
        for(Chart.Note n:quietHard){
            boolean measured=false;
            for(Chart.DetectedPitch d:dense)
                if(n.at==Chart.LEAD+d.atMs)measured=true;
            ok(measured,"do not invent notes in quiet sections");
        }
        System.out.println("GAME_FEEL_FIXTURE easy="+easy.size()+
            " normal="+normal.size()+" hard="+hard.size()+
            " holds="+stats[0][0]+" chords="+stats[0][1]);
        System.out.println("PASS: pulse, playability, confidence, file format");
    }
}
