package jp.pianopulse;

public final class PerformanceFeedbackTest {
    static void yes(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        for(int type:new int[]{Chart.Note.HOLD,Chart.Note.SLIDE}){
            Chart chart=new Chart(2,24);
            Chart.Note n=chart.notes.stream().filter(note->note.type==type).findFirst().get();
            yes(chart.press(71,n.key,n.at)==5,"gesture starts");
            yes(chart.activeGesture(71)==n && chart.activeGesture(72)==null,"finger owns cue");
            yes(PerformanceFeedback.label(5,type).startsWith(type==Chart.Note.HOLD?"HOLD":"SLIDE"),"start cue");
            if(type==Chart.Note.SLIDE)chart.move(71,n.targetKey,n.until);
            else chart.release(71,n.until);
            yes(n.verdict==1 && chart.activeGesture(71)==null,"end event retains own grade");
        }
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
