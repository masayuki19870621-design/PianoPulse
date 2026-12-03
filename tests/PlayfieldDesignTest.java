package jp.pianopulse;

/**
 * Tests the design contract from the approved 16:10 play-screen concept:
 * only one actual, continuous two-octave keyboard; all notes land on keys.
 */
public final class PlayfieldDesignTest {
    private static void check(boolean ok,String msg){
        if(!ok)throw new AssertionError(msg);
    }
    public static void main(String[] args){
        int white=0,black=0;
        for(int key=0;key<24;key++){
            if(PianoKeys.isBlack(key))black++;else white++;
        }
        check(white==14&&black==10,"C4-B5 must have 14 white and 10 black keys");
        float width=1600f,margin=15f,full=width-margin*2;
        for(int song=0;song<3;song++){
            Chart legacy=new Chart(song),landscape=new Chart(song,24);
            check(legacy.keyCount==12,"12-key preset remains compatible");
            check(landscape.keyCount==24,"all landscape preset screens use 24 notes");
            check(legacy.notes.size()==landscape.notes.size(),
                "no notes disappear when switching to 24 keys");
            check(legacy.end==landscape.end,"the musical timeline stays unchanged");
            boolean low=false,high=false;
            for(Chart.Note note:landscape.notes){
                check(note.key>=0 && note.key<24,"note pitch in two octaves");
                check(note.targetKey>=0&&note.targetKey<24,
                    "hold and slide targets must be in two octaves");
                if(note.key<12)low=true;else high=true;
                float x=KeyboardViewport.centerX(note.key,margin,full,24,false);
                float y=PianoKeys.isBlack(note.key)?.2f:.77f;
                int detected=KeyboardViewport.keyAt(x-margin,full,y,24,false);
                check(detected==note.key,"same touch and visual key: "+
                    PianoKeys.label(note.key));
                if(note.type==Chart.Note.SLIDE){
                    int target=note.targetKey;
                    float targetX=KeyboardViewport.centerX(target,margin,full,24,false);
                    int touched=KeyboardViewport.keyAt(targetX-margin,full,
                        PianoKeys.isBlack(target)?.2f:.77f,24,false);
                    check(touched==target,"SLIDE arrives at actual piano key");
                }
            }
            check(low&&high,"both octaves must contain playable notes");
        }
        for(int count:new int[]{12,24}){
            for(int key=0;key<count;key++){
                float x=KeyboardViewport.centerX(key,margin,full,count,false);
                float y=PianoKeys.isBlack(key)?.20f:.77f;
                check(KeyboardViewport.keyAt(x-margin,full,y,count,false)==key,
                    "visual and touch alignment for "+PianoKeys.label(key));
            }
        }
        System.out.println("PASS: continuous single-row 24-key screen, 12-key compatibility, real note/target positions");
    }
}
