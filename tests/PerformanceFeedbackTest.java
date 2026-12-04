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
        System.out.println("PASS: musical gesture feedback labels");
    }
}
