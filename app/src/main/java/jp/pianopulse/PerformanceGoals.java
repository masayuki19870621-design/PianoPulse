package jp.pianopulse;

/**
 * Accurate, completion-only achievement rules.
 * Fully graded means all notes have verdicts; a pause is never a full combo.
 * Song/difficulty/key-mode persistence is owned by MainActivity.
 */
final class PerformanceGoals {
    private PerformanceGoals(){}
    static boolean fullCombo(int perfect,int great,int good,int miss,int total){
        return total>0 && miss==0 && perfect+great+good==total;
    }
    static boolean allPerfect(int perfect,int great,int good,int miss,int total){
        return total>0 && perfect==total && great==0 && good==0 && miss==0;
    }
    static String completedLabel(boolean fullCombo,boolean allPerfect){
        if(allPerfect)return "ALL PERFECT  /  全PERFECT達成";
        if(fullCombo)return "FULL COMBO  /  フルコンボ達成";
        return "NEXT GOAL  /  フルコンボを目指そう";
    }
    static String previousAttemptDelta(int previous,int current){
        if(previous<0)return "前回の記録なし";
        int diff=current-previous;
        if(diff>0)return "前回比 +"+diff;
        if(diff<0)return "前回比 -"+(-diff);
        return "前回と同点";
    }
    static String personalBestDelta(int previous,int current){
        if(previous<=0)return "初めての記録";
        if(current>previous)return "自己ベスト +"+(current-previous);
        if(current==previous)return "自己ベストと同点";
        return "自己ベストまで "+(previous-current);
    }
}
