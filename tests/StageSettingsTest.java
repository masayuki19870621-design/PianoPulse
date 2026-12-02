package jp.pianopulse;

/** Display settings must never alter the time at which a note is judged. */
public final class StageSettingsTest {
    static void check(boolean value){if(!value)throw new AssertionError("Stage settings regression");}
    public static void main(String[] args){
        check(StageSettings.speed(-20)==70);
        check(StageSettings.speed(120)==120);
        check(StageSettings.speed(1000)==180);
        check(StageSettings.effect(-2)==0);
        check(StageSettings.effect(9)==3);
        check(StageSettings.dim(1)==10 && StageSettings.dim(80)==70);
        check(StageSettings.offset(-999)==-150 && StageSettings.offset(999)==150);
        check(StageSettings.visualLead(1900,100)==1900L);
        check(StageSettings.visualLead(1900,70)>1900L);
        check(StageSettings.visualLead(1900,180)<1900L);
        check(StageSettings.visualLead(1900,120)<StageSettings.visualLead(1900,100));
        for(int speed=70;speed<=180;speed+=10){
            Chart song=new Chart(0);
            long actualTime=song.notes.get(0).at;
            check(StageSettings.visualLead(Chart.LEAD,speed)>0);
            check(song.hit(song.notes.get(0).key,actualTime)==1);
            check(song.score()>0);
        }
        System.out.println("PASS: speed, effects, contrast and offset settings preserve judgments");
    }
}
