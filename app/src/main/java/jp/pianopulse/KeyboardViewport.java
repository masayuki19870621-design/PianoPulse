package jp.pianopulse;

/**
 * Shared hit-area and drawing geometry for a more playable 24-key keyboard.
 * 24 compact: 14 white keys in one row (legacy v1.8).
 * 24 stacked: upper C5–B5 across top row; lower C4–B4 across bottom row.
 * Both octaves are always reachable: a cross-octave chord never disappears.
 */
final class KeyboardViewport {
    private KeyboardViewport(){}
    static final float TOP_ROW_END=.48f;
    static final float LOWER_ROW_START=.52f;
    static boolean stacked(int keys,boolean wantStacked){
        PianoKeys.validate(keys);
        return keys==24 && wantStacked;
    }
    static float centerX(int key,float left,float width,int keys,boolean wantStacked){
        if(key<0 || key>=keys)throw new IllegalArgumentException("Invalid key");
        if(stacked(keys,wantStacked))
            return PianoKeys.center(key%12,left,width,12);
        return PianoKeys.center(key,left,width,keys);
    }
    static int keyAt(float x,float width,float yFraction,int keys,boolean wantStacked){
        if(!stacked(keys,wantStacked))
            return PianoKeys.keyAt(x,width,yFraction,keys);
        if(yFraction<0 || yFraction>=1)return -1;
        if(yFraction<TOP_ROW_END){
            int result=PianoKeys.keyAt(x,width,yFraction/TOP_ROW_END,12);
            return result<0?-1:12+result;
        }
        if(yFraction<LOWER_ROW_START)return -1;
        return PianoKeys.keyAt(x,width,
            (yFraction-LOWER_ROW_START)/(1-LOWER_ROW_START),12);
    }
    static float upperBottom(float top,float bottom){
        return top+(bottom-top)*TOP_ROW_END;
    }
    static float lowerTop(float top,float bottom){
        return top+(bottom-top)*LOWER_ROW_START;
    }
    static float impactY(int key,float top,float bottom,int keys,boolean wantStacked){
        if(stacked(keys,wantStacked) && key<12)
            return lowerTop(top,bottom);
        return top;
    }
    static int visualWhiteCount(int keys,boolean wantStacked){
        return PianoKeys.whiteCount(stacked(keys,wantStacked)?12:keys);
    }
}
