package jp.pianopulse;

import java.io.FileInputStream;

public final class PracticeRangeTest {
    static void assertThat(boolean p,String msg){if(!p)throw new AssertionError(msg);}
    public static void main(String[] args)throws Exception{
        FlagshipSong song;
        try(FileInputStream f=new FileInputStream("music/moonlake_score.tsv")){
            song=FlagshipSong.load(f);
        }
        PracticeRange range=new PracticeRange(8,12,true);
        assertThat(range.repeat && range.startMs()>20000,"mid-song bars");
        assertThat(range.endMs()<FlagshipSong.durationMs(),"section end");
        for(int keys:new int[]{12,24}){
            for(int level=0;level<3;level++){
                Chart segment=new Chart(song,level,keys,8,12);
                assertThat(segment.notes.size()>0,"non-empty practice");
                assertThat(segment.end==range.audioStartChartMs()+
                    (range.endMs()-range.startMs())+320,
                    "practice chart's finish time");
                for(Chart.Note n:segment.notes)
                    assertThat(PracticeRange.barOf(n)>=8&&PracticeRange.barOf(n)<12,
                        "no notes outside rehearsal");
                segment.advance(Long.MAX_VALUE);
                int[] misses=PracticeRange.missesByBar(segment);
                int sum=0;
                for(int i=0;i<16;i++){
                    if(i<8||i>=12)assertThat(misses[i]==0,"no unrelated MISS");
                    sum+=misses[i];
                }
                assertThat(sum==segment.notes.size(),"unfinished rehearsal MISS tally");
                assertThat(PracticeRange.worstBar(misses)>=8&&
                    PracticeRange.worstBar(misses)<12,"worst bar within played section");
            }
        }
        boolean rejected=false;
        try{new PracticeRange(15,17,false);}
        catch(IllegalArgumentException ok){rejected=true;}
        assertThat(rejected,"invalid practice range rejected");
        System.out.println("PASS: authored section practice, replay time and missed bars");
    }
}
