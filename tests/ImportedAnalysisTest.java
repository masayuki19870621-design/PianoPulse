package jp.pianopulse;

import java.util.ArrayList;
import java.util.List;

/** Synthetic audio-frame regression, no Android runtime or copyrighted media. */
public final class ImportedAnalysisTest {
    static void yes(boolean condition,String message){
        if(!condition)throw new AssertionError(message);
    }
    static List<Chart.DetectedPitch> fixture(){
        List<Chart.DetectedPitch> p=new ArrayList<>();
        p.add(new Chart.DetectedPitch(60,100,820,.92));
        p.add(new Chart.DetectedPitch(64,100,710,.80)); // simultaneous major third
        p.add(new Chart.DetectedPitch(62,1100,155,.9));
        p.add(new Chart.DetectedPitch(64,1370,130,.65));
        p.add(new Chart.DetectedPitch(65,1660,800,.95));
        p.add(new Chart.DetectedPitch(65,2540,165,.87)); // repeated note
        p.add(new Chart.DetectedPitch(67,2920,170,.18)); // low-confidence candidate
        p.add(new Chart.DetectedPitch(69,3300,180,.88));
        return p;
    }
    public static void main(String[] args){
        List<Chart.DetectedPitch> p=fixture();
        Chart easy=new Chart(p,4100,ImportedChartBuilder.EASY);
        Chart normal=new Chart(p,4100,ImportedChartBuilder.NORMAL);
        Chart hard=new Chart(p,4100,ImportedChartBuilder.HARD);
        yes(easy.notes.size()>=4,"EASY must preserve melodic repeated notes");
        yes(easy.notes.size()<normal.notes.size(),"EASY removes notes compared with NORMAL");
        yes(normal.notes.size()<=hard.notes.size(),"HARD does not reduce note density");
        boolean repeated=false;
        long prev=0;
        for(Chart.Note n:easy.notes){
            yes(n.type==Chart.Note.TAP,"EASY is tap only");
            yes(n.at>=prev,"sorted notes");
            prev=n.at;
            if(n.key==5 && n.at==Chart.LEAD+2540)repeated=true;
        }
        yes(repeated,"EASY cannot suppress repeated notes forever");
        yes(normal.notes.get(0).type==Chart.Note.HOLD,"NORMAL sustains strong notes");
        yes(hard.notes.get(0).type==Chart.Note.HOLD,"HARD sustains long notes");
        boolean hasChord=false;
        for(int i=1;i<normal.notes.size();i++)
            if(normal.notes.get(i).at==normal.notes.get(i-1).at
               && normal.notes.get(i).key!=normal.notes.get(i-1).key)hasChord=true;
        yes(hasChord,"NORMAL generates confident chord candidates");
        int firstKey=normal.notes.get(0).key;
        long t=normal.notes.get(0).at;
        yes(normal.press(12,firstKey,t)==5,"imported HOLD starts");
        normal.advance(t+Chart.WINDOW+10);
        yes(normal.notes.get(0).verdict==0,"imported HOLD remains after tap window");
        normal.advance(normal.notes.get(0).until);
        yes(normal.notes.get(0).verdict==1,"imported HOLD completes");

        List<AudioEventExtractor.Frame> f=new ArrayList<>();
        for(int i=0;i<44;i++){
            int midi=i<4?-1:i<20?60:i<28?62:i<36?64:67;
            int second=i>=4 && i<20?64:-1;
            boolean start=i==4 || i==20 || i==28 || i==36;
            double rms=midi<0?.001:.10;
            f.add(new AudioEventExtractor.Frame(i*50L,midi,second,rms,
                start?.50:.035,midi<0?0:.91,second>=0?.79:0));
        }
        List<Chart.DetectedPitch> parsed=AudioEventExtractor.extract(f);
        yes(parsed.size()>=4,"detect pitched onsets");
        yes(parsed.get(0).midi==60 && parsed.get(0).atMs==200,"first onset");
        yes(parsed.get(0).durationMs>=600,"detect sustained sound");
        yes(parsed.get(0).confidence>.6,"emit confidence");
        boolean doubled=false;
        for(Chart.DetectedPitch n:parsed)
            if(n.atMs==200 && n.midi==64)doubled=true;
        yes(doubled,"emit stable independent second candidate");
        boolean failed=false;
        try{AudioEventExtractor.extract(new ArrayList<AudioEventExtractor.Frame>());}
        catch(IllegalArgumentException expected){failed=true;}
        yes(failed,"empty signal rejected");
        System.out.println("PASS: difficulty generation, sustained notes, stable pitch/chord candidates");
    }
}
