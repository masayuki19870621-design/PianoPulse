package jp.pianopulse;

public final class RhythmMotionTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    static void approx(float actual,float expected,String why){
        check(Math.abs(actual-expected)<.002f,why+" got "+actual);
    }
    public static void main(String[] args){
        approx(RhythmMotion.ribbonPhase(1000,1000,500),0f,"phase at note start");
        approx(RhythmMotion.ribbonPhase(1125,1000,500),.25f,"quarter beat");
        approx(RhythmMotion.ribbonPhase(1500,1000,500),0f,"phase loops on beat");
        approx(RhythmMotion.ribbonPhase(875,1000,500),.75f,"negative note-relative time");
        approx(RhythmMotion.ribbonPhase(1000+160,1000,1),0f,"min beat duration");
        approx(RhythmMotion.ribbonPhase(1000+1800,1000,99999),0f,"max beat duration");
        approx(RhythmMotion.ribbonGlow(0),0f,"no glow at leading edge");
        approx(RhythmMotion.ribbonGlow(.5f),1f,"single brightest midpoint");
        approx(RhythmMotion.ribbonGlow(1),0f,"no glow at trailing edge");
        approx(RhythmMotion.ribbonGlow(.25f),RhythmMotion.ribbonGlow(.75f),
            "symmetrical glow");
        for(int i=0;i<=100;i++){
            float p=i/100f;
            float g=RhythmMotion.ribbonGlow(p);
            check(g>=0f && g<=1f,"glow within 0..1");
            approx(RhythmMotion.mix(4f,12f,p),4f+8f*p,
                "slide reflection follows actual note trajectory");
        }
        approx(RhythmMotion.keyTravel(1,-100),1f,"held keys always depressed");
        approx(RhythmMotion.keyTravel(2,0),1f,"multi-touch held keys remain down");
        approx(RhythmMotion.keyTravel(0,-1),0f,"released key settles");
        approx(RhythmMotion.keyTravel(0,VisualMotion.HIT_MS),1f,
            "touch attack visible immediately");
        float last=1.01f;
        for(int age=0;age<VisualMotion.HIT_MS;age+=5){
            float value=RhythmMotion.keyTravel(0,VisualMotion.HIT_MS-age);
            check(value<=last && value>=0,"release does not bounce");
            last=value;
        }
        approx(RhythmMotion.mix(-4,20,.5f),8f,"floating center");
        System.out.println("PASS: musical ribbon timebase, slide trajectory, restrained key travel");
    }
}
