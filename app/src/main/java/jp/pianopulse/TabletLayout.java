package jp.pianopulse;

/** Pure 11-inch landscape piano layout math shared with pointer mapping. */
final class TabletLayout {
    private TabletLayout(){}
    /**
     * Default: 24 compact keys start at 71% screen height.
     * Two-row keys start at 60%; the percentage only changes their height.
     * All visuals and hitboxes use the same returned judgment line.
     */
    static float judgmentLine(float height,boolean stacked,int keyboardHeight){
        if(height<=0)throw new IllegalArgumentException("height must be positive");
        float baseline=stacked?.60f:.71f;
        float pianoHeight=(1-baseline)*StageSettings.keyboardHeight(keyboardHeight)*.01f;
        float fraction=Math.min(.83f,Math.max(.50f,1f-pianoHeight));
        return height*fraction;
    }
    /** Center of the 2-octave white/black key, invariant under vertical layout. */
    static float noteCenterX(int key,float left,float width,
            int keys,boolean stacked){
        return KeyboardViewport.centerX(key,left,width,keys,stacked);
    }
}
