package jp.pianopulse;

public final class ImportedPerformanceMixTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        check(ImportedPerformanceMix.mediaGain(100,false,0)==1f,"legacy import gain");
        float base=ImportedPerformanceMix.mediaGain(100,true,-1);
        check(base>.60f&&base<.67f,"backing remains");
        float hit=ImportedPerformanceMix.mediaGain(100,true,0);
        float mid=ImportedPerformanceMix.mediaGain(100,true,260);
        float end=ImportedPerformanceMix.mediaGain(100,true,441);
        check(hit<mid&&mid<end&&Math.abs(end-base)<.001f,"recover smoothly");
        check(ImportedPerformanceMix.mediaGain(0,true,0)==0,"mute");
        check(ImportedPerformanceMix.pianoVelocity(1,true,false)>
            ImportedPerformanceMix.pianoVelocity(0,true,false),"valid hit is foreground");
        check(ImportedPerformanceMix.pianoVelocity(0,false,true)==.23f,"legacy rhythm");
        check(ImportedPerformanceMix.pianoVelocity(0,false,false)==.86f,"legacy play");
        System.out.println("PASS: imported audio performance mix");
    }
}
