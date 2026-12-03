package jp.pianopulse;

/**
 * Lightweight frame pacing counter for optional tablet performance testing.
 * Measures presented UI draws, NOT touch or audio latency.
 */
final class FrameTimingStats {
    private long lastNs;
    private long elapsedNs;
    private int intervals,late;
    private int fps,slowPercent;
    private int completedWindows;
    void reset(){
        lastNs=0;elapsedNs=0;intervals=0;late=0;fps=0;slowPercent=0;completedWindows=0;
    }
    void sample(long nowNs){
        if(nowNs<=0)return;
        if(lastNs!=0){
            long delta=nowNs-lastNs;
            if(delta>0 && delta<=150_000_000L){
                elapsedNs+=delta;
                intervals++;
                if(delta>22_000_000L)late++;
                if(intervals>=50){
                    fps=(int)Math.round(intervals*1_000_000_000d/elapsedNs);
                    slowPercent=(int)Math.round(late*100d/intervals);
                    completedWindows++;
                    elapsedNs=0;intervals=0;late=0;
                }
            }else{
                elapsedNs=0;intervals=0;late=0;
            }
        }
        lastNs=nowNs;
    }
    int fps(){return fps;}
    int slowPercent(){return slowPercent;}
    int completedWindows(){return completedWindows;}
}
