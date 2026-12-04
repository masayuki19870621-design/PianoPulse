package jp.pianopulse;

public final class ImportedPerformanceMixTest {
    static void check(boolean yes,String why){if(!yes)throw new AssertionError(why);}
    public static void main(String[] args){
        for(int percent:new int[]{0,25,50,70,100}){
            float expected=AudioBalance.mediaGain(percent,false);
            check(ImportedPerformanceMix.mediaGain(percent,true,0)==expected,
                "successful notes must NOT duck the media");
            check(ImportedPerformanceMix.mediaGain(percent,true,380)==expected,
                "song volume is constant between notes");
            check(ImportedPerformanceMix.mediaGain(percent,false,-1)==expected,
                "turning mode off preserves user selected media level");
        }
        check(ImportedPerformanceMix.mediaGain(100,true,0)==1f,
            "full media volume restored to 100%");
        check(ImportedPerformanceMix.pianoVelocity(1,true,false)==.73f,
            "correct piano note no longer overpowers import");
        check(ImportedPerformanceMix.pianoVelocity(0,true,false)==.20f,
            "wrong keys are quiet in performance mode");
        check(ImportedPerformanceMix.pianoVelocity(0,false,true)==.23f,
            "old rhythm mode remains unchanged");
        check(ImportedPerformanceMix.pianoVelocity(0,false,false)==.86f,
            "free playing remains unchanged");
        System.out.println("PASS: 100% imported media, no ducking, piano balance");
    }
}
