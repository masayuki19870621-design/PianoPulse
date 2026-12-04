package jp.pianopulse;

/** Score-based, restrained judgment wording; never fabricate success. */
final class PerformanceFeedback {
    private PerformanceFeedback(){}
    static String label(int verdict,int noteType){
        if(verdict==5)return "HOLD / SLIDE";
        if(verdict==4)return "MISS";
        String grade=verdict==1?"PERFECT":verdict==2?"GREAT":
            verdict==3?"GOOD":"";
        if(grade.isEmpty())return "";
        return noteType==Chart.Note.HOLD?"HOLD  "+grade:
            noteType==Chart.Note.SLIDE?"SLIDE  "+grade:grade;
    }
    /** Geometry of the judgment accent: subtle, type-specific and bounded. */
    static float underlineWidth(int verdict,int type,float phase){
        if(verdict<1||verdict>3)return 0f;
        float progress=Math.max(0f,Math.min(1f,phase));
        float easing=1f-(1f-progress)*(1f-progress);
        float full=type==Chart.Note.HOLD?.125f:
            type==Chart.Note.SLIDE?.16f:.075f;
        return full*(.40f+.60f*easing);
    }
    static int accentAlpha(int verdict,int type,float phase){
        if(verdict<1||verdict>3)return 0;
        float progress=Math.max(0f,Math.min(1f,phase));
        float strength=type==Chart.Note.TAP?68f:105f;
        return Math.round(strength*(1f-progress)*(1f-progress));
    }
    static int durationMs(int verdict,int type){
        return verdict>=1&&verdict<=3&&type!=Chart.Note.TAP?650:470;
    }
}
