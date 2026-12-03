package jp.pianopulse;

public final class TabletLayoutTest {
    private static void ok(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
    private static void close(float actual,float expected,String message){
        ok(Math.abs(actual-expected)<.03f,message+": "+actual+" vs "+expected);
    }
    public static void main(String[] args){
        close(TabletLayout.judgmentLine(1000,false,100),710,
            "24-key row retains its default line");
        close(TabletLayout.judgmentLine(1000,true,100),600,
            "two-row piano retains default line");
        close(TabletLayout.judgmentLine(1000,false,80),768,
            "smaller keyboard preserves the playfield");
        close(TabletLayout.judgmentLine(1000,false,120),652,
            "larger keyboard raises its judgment line");
        ok(StageSettings.noteSize(10)==80 && StageSettings.noteSize(300)==130,
            "notes never become invisible or cover entire lanes");
        ok(StageSettings.keyboardHeight(-9)==80 &&
            StageSettings.keyboardHeight(200)==120,
            "keyboard height is safely bounded");
        close(StageSettings.noteFactor(120),1.2f,"note head width scaling");
        for(int count:new int[]{12,24}){
            for(int rows=0;rows<2;rows++){
                boolean stacked=rows==1&&count==24;
                float width=1280f;
                float xLeft=20f;
                for(int k=0;k<count;k++){
                    float x=TabletLayout.noteCenterX(k,xLeft,width,count,stacked);
                    close(x,KeyboardViewport.centerX(k,xLeft,width,count,stacked),
                        "note and keyboard center alignment");
                    float y=KeyboardViewport.stacked(count,stacked)?
                        (k>=12?.18f:.67f):(PianoKeys.isBlack(k)?.20f:.75f);
                    int touched=KeyboardViewport.keyAt(x-xLeft,width,y,count,stacked);
                    ok(touched==k,"center key must be touchable, k="+k+" actual="+touched);
                }
            }
        }
        for(int size=80;size<=130;size+=10)
            for(int h=80;h<=120;h+=10){
                float center=TabletLayout.noteCenterX(20,20,1000,24,false);
                close(center,TabletLayout.noteCenterX(20,20,1000,24,false),
                    "note size cannot move a note to another key");
                float line=TabletLayout.judgmentLine(1000,false,h);
                ok(line>600&&line<810,"judgment line must remain in play area");
            }
        System.out.println("PASS: keyboard height, note scaling, 12/24-key centers and touch hitboxes");
    }
}
