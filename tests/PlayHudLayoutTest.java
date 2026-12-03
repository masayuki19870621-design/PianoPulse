package jp.pianopulse;

public final class PlayHudLayoutTest {
    private static void ok(boolean cond,String message){
        if(!cond)throw new AssertionError(message);
    }
    public static void main(String[] args){
        int tested=0;
        float[][] landscape={
            {800,500,.85f},{960,600,1f},{1280,800,1.2f},
            {1600,1000,1.65f},{1920,1200,2f},
            {2560,1600,2.5f},{2400,1080,1.8f},
            {2304,1440,2.25f},{1800,1200,1.9f},
        };
        for(float[] screen:landscape){
            float w=screen[0],h=screen[1],dp=screen[2];
            float margin=11*dp;
            float top=Math.min(90*dp,h*.21f);
            for(int row=0;row<2;row++){
                for(int height=80;height<=120;height+=10){
                    float judgment=TabletLayout.judgmentLine(h,row==1,height);
                    PlayHudLayout l=PlayHudLayout.of(w,h,dp,margin,top);
                    ok(l.safe(),"no header/score/pause collision: "+
                        w+"x"+h+" @"+dp);
                    ok(l.titleWidth>80,"song title readable");
                    ok(l.titleTextX-l.ornamentRight>=6f*dp,
                        "gold ornament and Japanese song title never overlap");
                    ok(l.elapsedTextX>l.railEnd,
                        "time capsule starts after progress rail");
                    ok(l.railY<top,"progress rail above incoming notes");
                    ok(l.pauseTop<l.pauseBottom,"pause hit region valid");
                    ok(l.pauseBottom<top,"pause input region outside note lanes");
                    ok(judgment>top+(h-top)*.25f,"judgment beneath HUD");
                    ok(l.railStart<l.railEnd,
                        "progress rail has a positive width");
                    tested++;
                }
            }
        }
        boolean invalid=false;
        try{PlayHudLayout.of(0,100,1,10,50);}catch(IllegalArgumentException error){invalid=true;}
        ok(invalid,"invalid viewport rejected");
        System.out.println("PASS: "+tested+" responsive HUD combinations across tablet resolutions");
    }
}
