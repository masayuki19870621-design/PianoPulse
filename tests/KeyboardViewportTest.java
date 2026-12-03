package jp.pianopulse;

/** All drawn keys must have a matching pointer hit area in both 24-key layouts. */
public final class KeyboardViewportTest {
    private static void yes(boolean v,String reason){if(!v)throw new AssertionError(reason);}
    public static void main(String[] args){
        for(int keys:new int[]{12,24}){
            for(boolean twoRows:new boolean[]{false,true}){
                boolean stack=KeyboardViewport.stacked(keys,twoRows);
                yes(stack==(keys==24 && twoRows),"stacked decision");
                int white=KeyboardViewport.visualWhiteCount(keys,twoRows);
                yes(white==(stack?7:keys/12*7),"white key layout");
                for(int key=0;key<keys;key++){
                    float x=KeyboardViewport.centerX(key,15,420,keys,twoRows)-15;
                    float y;
                    if(stack){
                        boolean upper=key>=12;
                        y=upper?(PianoKeys.isBlack(key)?.13f:.42f)
                               :(PianoKeys.isBlack(key)?.63f:.95f);
                    }else{
                        y=PianoKeys.isBlack(key)?.25f:.85f;
                    }
                    int hit=KeyboardViewport.keyAt(x,420,y,keys,twoRows);
                    yes(hit==key,"draw-hit mapping key="+key+" count="+keys+
                        " stacked="+twoRows+" actual="+hit);
                }
            }
        }
        yes(KeyboardViewport.keyAt(-3,420,.2f,24,true)==-1,
            "outside upper row x must not become key 11");
        yes(KeyboardViewport.keyAt(422,420,.2f,24,true)==-1,
            "outside upper row x must not become key 11");
        yes(KeyboardViewport.keyAt(120,420,.5f,24,true)==-1,
            "separator is a safe non-playable zone");
        yes(KeyboardViewport.keyAt(120,420,-.1f,24,true)==-1,
            "outside top boundary ignored");
        yes(KeyboardViewport.keyAt(120,420,1.1f,24,true)==-1,
            "outside lower boundary ignored");
        yes(KeyboardViewport.impactY(0,500,790,24,true)>
            KeyboardViewport.impactY(12,500,790,24,true),
            "low octave feedback appears on bottom keyboard");
        yes(KeyboardViewport.impactY(0,500,790,24,false)==500,
            "legacy one-row feedback retained");
        System.out.println("PASS: expanded 24-note touch regions and octave layout");
    }
}
