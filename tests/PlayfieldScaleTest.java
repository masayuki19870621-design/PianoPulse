package jp.pianopulse;

public final class PlayfieldScaleTest {
    static void near(float actual,float want,String msg){
        if(Math.abs(actual-want)>.001f)
            throw new AssertionError(msg+" actual="+actual);
    }
    public static void main(String[] args){
        near(PlayfieldScale.dp(400),.85f,"minimum readable text scale");
        near(PlayfieldScale.dp(540),1,"base landscape height");
        near(PlayfieldScale.dp(864),1.6f,"real Android emulator content without bars");
        near(PlayfieldScale.dp(960),960f/540,"immersive 1600x960 landscape");
        near(PlayfieldScale.dp(1000),1000f/540,"11-inch reference viewport");
        near(PlayfieldScale.dp(1600),2.6f,"high resolution cap");
        boolean rejected=false;
        try{PlayfieldScale.dp(0);}catch(IllegalArgumentException ex){rejected=true;}
        if(!rejected)throw new AssertionError("invalid viewport accepted");
        System.out.println("PASS: readable tablet HUD scaling from 400 to 1600 pixels high");
    }
}
