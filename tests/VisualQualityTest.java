package jp.pianopulse;

/** Pure Java checks for screen fades, motion and adaptive cosmetic complexity. */
public final class VisualQualityTest {
    static void check(boolean condition,String reason){
        if(!condition)throw new AssertionError(reason);
    }
    public static void main(String[] args){
        check(ScreenTransition.progress(-10)==0,"negative transition time clamped");
        check(ScreenTransition.progress(0)==0,"reveal begins at 0");
        check(ScreenTransition.progress(ScreenTransition.REVEAL_MS)==1,"reveal ends");
        check(ScreenTransition.veilAlpha(0,false)==126,"menu reveal dark start");
        check(ScreenTransition.veilAlpha(0,true)==82,"game reveal unobtrusive");
        check(ScreenTransition.veilAlpha(ScreenTransition.REVEAL_MS,true)==0,
            "overlay ends after fade");
        int last=1000;
        for(int i=0;i<=ScreenTransition.REVEAL_MS;i+=5){
            int alpha=ScreenTransition.veilAlpha(i,false);
            check(alpha<=last && alpha>=0 && alpha<=126,
                "transition remains monotonic");
            last=alpha;
        }
        check(ScreenTransition.rise(0)==1 && ScreenTransition.rise(999)==0,
            "optional panel rise bounded");
        RenderQualityGate q=new RenderQualityGate();
        check(!q.reduced(),"full quality on start");
        q.observe(44,60);
        check(!q.reduced(),"single delayed batch is not enough to degrade");
        q.observe(44,60);
        check(q.reduced(),"two bad pacing windows reduce cosmetics");
        for(int i=0;i<3;i++)q.observe(59,3);
        check(q.reduced(),"do not fluctuate after brief recovery");
        q.observe(49,20);
        check(q.reduced(),"mid-range window keeps current quality");
        for(int i=0;i<5;i++)q.observe(59,2);
        check(!q.reduced(),"five sustained good windows restore detail");
        q.observe(59,40);
        q.observe(59,40);
        check(q.reduced(),"high late-frame rate triggers reduction");
        q.reset();
        check(!q.reduced(),"new chart starts in normal quality");
        q.observe(0,100);
        check(!q.reduced(),"unknown stats ignored");
        System.out.println("PASS: restrained UI reveal and stable frame-pacing quality fallback");
    }
}
