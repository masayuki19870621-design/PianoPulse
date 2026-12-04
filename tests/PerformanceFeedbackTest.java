package jp.pianopulse;

public final class PerformanceFeedbackTest {
    static void yes(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        yes("PERFECT".equals(PerformanceFeedback.label(1,Chart.Note.TAP)),
            "TAP label");
        yes("HOLD  PERFECT".equals(PerformanceFeedback.label(1,Chart.Note.HOLD)),
            "HOLD completed");
        yes("SLIDE  GREAT".equals(PerformanceFeedback.label(2,Chart.Note.SLIDE)),
            "SLIDE graded");
        yes("MISS".equals(PerformanceFeedback.label(4,Chart.Note.SLIDE)),
            "miss is not congratulated");
        yes(PerformanceFeedback.durationMs(1,Chart.Note.HOLD)>
            PerformanceFeedback.durationMs(1,Chart.Note.TAP),
            "gesture feedback linger");
        yes(PerformanceFeedback.underlineWidth(1,Chart.Note.SLIDE,1f)>
            PerformanceFeedback.underlineWidth(1,Chart.Note.HOLD,1f),
            "slide accent is longer than hold");
        yes(PerformanceFeedback.underlineWidth(1,Chart.Note.HOLD,1f)>
            PerformanceFeedback.underlineWidth(1,Chart.Note.TAP,1f),
            "hold accent is longer than tap");
        yes(PerformanceFeedback.accentAlpha(4,Chart.Note.HOLD,0f)==0,
            "miss has no success accent");
        yes(PerformanceFeedback.accentAlpha(1,Chart.Note.HOLD,1f)==0,
            "success accent fades completely");
        yes(PerformanceFeedback.underlineWidth(2,Chart.Note.SLIDE,-1f)>=0f,
            "out of range phase clamps");
        System.out.println("PASS: musical gesture feedback labels");
    }
}
