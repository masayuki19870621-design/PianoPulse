package jp.pianopulse;

import java.io.FileInputStream;
import java.io.IOException;
import java.util.List;

/** Checks a manually authored score, not a synthetic auto-generated chart. */
public final class FlagshipSongTest {
    private static void ok(boolean yes,String msg){
        if(!yes)throw new AssertionError(msg);
    }
    public static void main(String[] args) throws IOException {
        FlagshipSong score;
        try(FileInputStream in=new FileInputStream("music/moonlake_score.tsv")){
            score=FlagshipSong.load(in);
        }
        ok(FlagshipSong.durationMs()>42000 && FlagshipSong.durationMs()<45000,
            "Expected original 16-bar musical form");
        int[] count24=new int[3];
        int[] easyBars=new int[FlagshipSong.BARS];
        for(int keys:new int[]{12,24}){
            int[] counts=new int[3];
            for(int difficulty=0;difficulty<3;difficulty++){
                Chart chart=new Chart(score,difficulty,keys);
                counts[difficulty]=chart.notes.size();
                int held=0,slides=0;
                long previous=-1;
                for(Chart.Note note:chart.notes) {
                    ok(note.key>=0 && note.key<keys,"note must be playable");
                    ok(note.at>=previous && note.at>=Chart.LEAD,
                        "time order and lead");
                    ok(note.until<=Chart.LEAD+FlagshipSong.durationMs(),
                        "note must end within authored song");
                    previous=note.at;
                    if(note.type==Chart.Note.HOLD)held++;
                    if(note.type==Chart.Note.SLIDE){
                        slides++;
                        ok(Math.abs(note.targetKey-note.key)==1,
                            "authored slide travels to adjacent pitch");
                        ok(note.until-note.at>=300 && note.until-note.at<=400,
                            "short controlled musical slide");
                    }
                    if(keys==24&&difficulty==0){
                        int bar=Math.min(15,(int)((note.at-Chart.LEAD)/
                            (60000.0/FlagshipSong.BPM*4)));
                        easyBars[bar]++;
                    }
                }
                if(difficulty==0)ok(held==0,"EASY should be all TAP");
                if(difficulty==1)ok(held>0,"NORMAL should contain written HOLDs");
                if(difficulty==2)ok(slides==2,"HARD has exactly two intentional slides");
                else ok(slides==0,"no automatic slide on EASY or NORMAL");
                ok(chart.end>Chart.LEAD+FlagshipSong.durationMs(),
                    "backing ambience has a release tail");
            }
            ok(counts[0]>=20 && counts[0]<counts[1],
                "EASY should retain a recognizable but simpler tune");
            ok(counts[1]<counts[2],
                "HARD should add only genuinely authored extra touches");
            if(keys==24)System.arraycopy(counts,0,count24,0,3);
        }
        ok(easyBars[0]<easyBars[8] && easyBars[8]<easyBars[12],
            "EASY breathes, rises, and culminates in increased activity");
        ok(easyBars[15]<easyBars[12],
            "EASY returns to quiet phrasing");
        ok(FlagshipSong.sceneDim(Chart.LEAD,40)>
                FlagshipSong.sceneDim(Chart.LEAD+
                    FlagshipSong.tickToMs(13*FlagshipSong.TICKS_PER_BAR),40),
            "Climax has subtly brighter scene than intro");
        int previous=FlagshipSong.sceneDim(Chart.LEAD,40);
        for(int i=1;i<400;i++){
            long t=Chart.LEAD+i*110L;
            int cur=FlagshipSong.sceneDim(t,40);
            ok(Math.abs(cur-previous)<=4,"No harsh lighting jumps");
            previous=cur;
        }
        System.out.println("FLAGSHIP authored chart: easy="+count24[0]+
            " normal="+count24[1]+" hard="+count24[2]+
            " duration="+FlagshipSong.durationMs()+"ms");
        System.out.println("PASS: original score, keys, phrasing, playback and scene.");
    }
}
