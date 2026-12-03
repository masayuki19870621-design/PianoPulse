package jp.pianopulse;

/**
 * Geometry and pitch mapping for either one or two fully independent octaves.
 * Keys 0..11 = C4..B4, keys 12..23 = C5..B5.
 */
final class PianoKeys {
    static final int ONE=12, TWO=24;
    private static final int[] WHITE={0,2,4,5,7,9,11};
    private static final int[] BLACK={1,3,6,8,10};
    private static final int[] BOUND={1,2,4,5,6};
    private PianoKeys(){}
    static int validate(int count){
        if(count!=ONE && count!=TWO)
            throw new IllegalArgumentException("Keyboard must have 12 or 24 keys");
        return count;
    }
    static int midiToKey(int midi,int keys){
        validate(keys);
        if(keys==ONE)return Math.floorMod(midi,12);
        // Transpose by octaves only, preserving pitch class.
        int m=midi;
        while(m<60)m+=12;
        while(m>83)m-=12;
        return m-60;
    }
    static String label(int key){
        if(key<0 || key>=24)throw new IllegalArgumentException("Invalid key");
        return Chart.NAMES[key%12]+(4+key/12);
    }
    static boolean isBlack(int key){
        if(key<0 || key>=24)return false;
        for(int n:BLACK)if(n==key%12)return true;
        return false;
    }
    static int whiteCount(int keys){return validate(keys)*7/12;}
    static float center(int key,float left,float width,int keys){
        validate(keys);
        if(key<0 || key>=keys)throw new IllegalArgumentException("Invalid key");
        int octave=key/12, pitch=key%12;
        int totalWhite=whiteCount(keys);
        float unit=width/totalWhite;
        for(int i=0;i<WHITE.length;i++)
            if(WHITE[i]==pitch)return left+(octave*7+i+.5f)*unit;
        for(int i=0;i<BLACK.length;i++)
            if(BLACK[i]==pitch)return left+(octave*7+BOUND[i])*unit;
        throw new IllegalArgumentException("Invalid pitch");
    }
    static int keyAt(float x,float width,float yFraction,int keys){
        validate(keys);
        if(x<0 || x>=width || yFraction<0 || yFraction>=1)return -1;
        int totalWhite=whiteCount(keys);
        float lane=x*totalWhite/width;
        if(yFraction<.60f){
            for(int octave=0;octave<keys/12;octave++)
                for(int i=0;i<BLACK.length;i++)
                    if(Math.abs(lane-(octave*7+BOUND[i]))<.29f)
                        return octave*12+BLACK[i];
        }
        int i=Math.min(totalWhite-1,(int)lane);
        return i/7*12+WHITE[i%7];
    }
}
