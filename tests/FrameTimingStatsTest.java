package jp.pianopulse;

public final class FrameTimingStatsTest {
    static void check(boolean ok,String why){if(!ok)throw new AssertionError(why);}
    public static void main(String[] args){
        FrameTimingStats stats=new FrameTimingStats();
        long t=1_000_000_000L;
        for(int i=0;i<65;i++){stats.sample(t);t+=16_666_667L;}
        check(stats.fps()>=59 && stats.fps()<=61,"60fps smooth frames");
        check(stats.slowPercent()==0,"no slow frames at 16ms");
        stats.reset();
        t=1_000_000_000L;
        for(int i=0;i<55;i++){stats.sample(t);t+=33_333_333L;}
        check(stats.fps()>=29 && stats.fps()<=31,"30fps estimate");
        check(stats.slowPercent()==100,"all 33ms frames are slow");
        stats.reset();
        t=1_000_000_000L;
        for(int i=0;i<60;i++){stats.sample(t);t+=16_666_667L;}
        t+=500_000_000L;
        stats.sample(t);
        check(stats.slowPercent()==0,"outlier pause does not skew overlay");
        System.out.println("PASS: frame pacing estimate, slow frame % and pause filtering");
    }
}
