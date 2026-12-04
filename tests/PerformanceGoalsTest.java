package jp.pianopulse;

public final class PerformanceGoalsTest {
    static void yes(boolean ok,String detail){if(!ok)throw new AssertionError(detail);}
    public static void main(String[] args){
        yes(PerformanceGoals.fullCombo(48,2,1,0,51),"full combo includes GREAT/GOOD");
        yes(!PerformanceGoals.fullCombo(30,0,0,0,51),"unfinished isn't full combo");
        yes(!PerformanceGoals.fullCombo(48,2,0,1,51),"miss breaks full combo");
        yes(PerformanceGoals.allPerfect(51,0,0,0,51),"all perfect strict");
        yes(!PerformanceGoals.allPerfect(50,1,0,0,51),"great is not AP");
        yes(!PerformanceGoals.allPerfect(0,0,0,0,0),"empty score no reward");
        yes(PerformanceGoals.personalBestDelta(0,75000).contains("初めて"),
            "first attempt");
        yes(PerformanceGoals.personalBestDelta(70000,73000).contains("+3000"),
            "improvement");
        yes(PerformanceGoals.personalBestDelta(80000,74000).contains("6000"),
            "difference to personal best");
        yes(PerformanceGoals.previousAttemptDelta(-1,50000).contains("なし"),
            "first song attempt has no prior score");
        yes(PerformanceGoals.previousAttemptDelta(70000,76000).contains("+6000"),
            "positive change against last attempt");
        yes(PerformanceGoals.previousAttemptDelta(73000,69000).contains("-4000"),
            "lower result against last attempt");
        System.out.println("PASS: FC, AP, previous attempt and personal best deltas");
    }
}
