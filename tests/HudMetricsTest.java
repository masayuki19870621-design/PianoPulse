package jp.pianopulse;

public final class HudMetricsTest {
    private static void ok(boolean condition,String what){
        if(!condition)throw new AssertionError(what);
    }
    private static void close(float a,float b,String name){
        if(Math.abs(a-b)>.00001f)throw new AssertionError(name+" "+a);
    }
    public static void main(String[] args){
        ok("000000".equals(HudMetrics.score(0)),"score at start");
        ok("068921".equals(HudMetrics.score(68921)),"real score padded");
        ok("100000".equals(HudMetrics.score(100000)),"perfect score intact");
        ok("000000".equals(HudMetrics.score(-42)),"score cannot be negative");
        ok("0:00".equals(HudMetrics.time(-10)),"negative preroll clamped");
        ok("1:09".equals(HudMetrics.time(69999)),"elapsed time");
        ok("63:05".equals(HudMetrics.time(3785000)),"long imported track");
        close(HudMetrics.progress(-10,1200,10200),0f,"pre-roll");
        close(HudMetrics.progress(1200,1200,10200),0f,"start");
        close(HudMetrics.progress(5700,1200,10200),.5f,"actual playback");
        close(HudMetrics.progress(10200,1200,10200),1f,"complete");
        close(HudMetrics.progress(20000,1200,10200),1f,"post-roll");
        close(HudMetrics.progress(9000,1200,1200),0f,"empty chart");
        ok(HudMetrics.keyRange(24).contains("C4")&&
           HudMetrics.keyRange(24).contains("B5"),"two real octaves");
        ok(HudMetrics.keyRange(12).contains("B4"),"one octave");
        int black=0,white=0;
        for(int k=0;k<24;k++){
            if(PianoKeys.isBlack(k))black++;else white++;
            float x=KeyboardViewport.centerX(k,25,1550,24,false);
            ok(KeyboardViewport.keyAt(x-25,1550,
                PianoKeys.isBlack(k)?.20f:.75f,24,false)==k,
                "true piano touch alignment for "+PianoKeys.label(k));
        }
        ok(black==10 && white==14,"exactly 14 white and 10 black playable keys");
        System.out.println("PASS: accurate gameplay HUD data and 24-key pitch/touch geometry");
    }
}
