package jp.pianopulse;

public final class ResultPresentationTest {
    static void check(boolean value,String why){if(!value)throw new AssertionError(why);}
    static void approx(float a,float b,String why){
        check(Math.abs(a-b)<.0001f,why+" actual "+a);
    }
    public static void main(String[] args){
        check(ResultPresentation.total(40,5,3,2)==50,"actual judged count");
        check(ResultPresentation.perfectPercent(40,5,3,2)==80,"literal PERFECT% calculation");
        check(ResultPresentation.perfectPercent(1,2,0,0)==33,"round percentage");
        check(ResultPresentation.perfectPercent(0,0,0,0)==0,"zero notes");
        check(ResultPresentation.total(-5,4,-2,1)==5,"negative counts defensive");
        float[] data=ResultPresentation.fractions(40,5,3,2);
        approx(data[0],.8f,"perfect bar");
        approx(data[1],.1f,"great bar");
        approx(data[2],.06f,"good bar");
        approx(data[3],.04f,"miss bar");
        approx(data[0]+data[1]+data[2]+data[3],1f,"all bar ratios");
        float[] none=ResultPresentation.fractions(0,0,0,0);
        for(float f:none)approx(f,0f,"empty chart");
        System.out.println("PASS: truthful results percentages, judgment proportions and zero counts");
    }
}
