package jp.pianopulse;

/** Score-based, restrained judgment wording; never fabricate success. */
final class PerformanceFeedback {
    private PerformanceFeedback(){}
    static String label(int verdict,int noteType){
        if(verdict==5)return noteType==Chart.Note.HOLD?"HOLD  押し続ける":"SLIDE  終点へ";
        if(verdict==4)return "MISS";
        String grade=verdict==1?"PERFECT":verdict==2?"GREAT":
            verdict==3?"GOOD":"";
        if(grade.isEmpty())return "";
        return noteType==Chart.Note.HOLD?"HOLD  "+grade:
            noteType==Chart.Note.SLIDE?"SLIDE  "+grade:grade;
    }
    static int durationMs(int verdict,int type){
        return verdict>=1&&verdict<=3&&type!=Chart.Note.TAP?650:470;
    }
}
