package jp.pianopulse;

/** Pure score presentation. All figures come from the real Chart counters. */
final class ResultPresentation {
    static final int PERFECT=0,GREAT=1,GOOD=2,MISS=3;
    private ResultPresentation(){}
    static int total(int perfect,int great,int good,int missed){
        return Math.max(0,perfect)+Math.max(0,great)+Math.max(0,good)+Math.max(0,missed);
    }
    /** The literal fraction of judged notes receiving PERFECT. */
    static int perfectPercent(int perfect,int great,int good,int missed){
        int n=total(perfect,great,good,missed);
        return n==0?0:Math.round(100f*Math.max(0,perfect)/n);
    }
    static float fraction(int value,int total){
        return total<=0?0f:Math.max(0f,Math.min(1f,value/(float)total));
    }
    /** Bar widths are proportional to the number of actual chart judgments. */
    static float[] fractions(int perfect,int great,int good,int missed){
        int sum=total(perfect,great,good,missed);
        return new float[]{fraction(perfect,sum),fraction(great,sum),
            fraction(good,sum),fraction(missed,sum)};
    }
}
