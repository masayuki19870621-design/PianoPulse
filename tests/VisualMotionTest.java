package jp.pianopulse;

/** Regressions for premium, frame-rate independent hit effects. */
public final class VisualMotionTest {
    private static void check(boolean yes,String reason){
        if(!yes)throw new AssertionError(reason);
    }
    public static void main(String[] args){
        check(VisualMotion.progress(VisualMotion.HIT_MS)==0,"starts at zero");
        check(VisualMotion.progress(0)==1,"ends at one");
        check(VisualMotion.progress(-999)==1,"clamps expired flashes");
        check(VisualMotion.progress(9999)==0,"clamps unstarted flashes");
        check(VisualMotion.fade(0)==1&&VisualMotion.fade(1)==0,"fade endpoints");
        check(VisualMotion.easeOut(0)==0&&VisualMotion.easeOut(1)==1,"ease endpoints");
        float last=0;
        for(int i=0;i<=100;i++){
            float t=i/100f,e=VisualMotion.easeOut(t);
            check(e>=last && e>=0 && e<=1,"easing monotone");
            last=e;
            check(VisualMotion.fade(t)>=0&&VisualMotion.fade(t)<=1,"fade bounded");
        }
        for(int key=0;key<24;key++)
            for(int dot=0;dot<7;dot++){
                float d=VisualMotion.drift(key,dot,VisualMotion.HIT_MS/2);
                check(d>=0&&d<=1,"particle drift bounded");
            }
        System.out.println("PASS: subtle hit effect easing and particle decay");
    }
}
