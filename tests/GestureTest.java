package jp.pianopulse;

public final class GestureTest {
    private static void yes(boolean value,String message){
        if(!value)throw new AssertionError(message);
    }
    private static Chart.Note find(Chart chart,int type){
        for(Chart.Note n:chart.notes)if(n.type==type)return n;
        throw new AssertionError("no note of type "+type);
    }
    private static Chart.Note chord(Chart chart){
        for(int i=1;i<chart.notes.size();i++){
            Chart.Note a=chart.notes.get(i-1),b=chart.notes.get(i);
            if(a.at==b.at && a.type==Chart.Note.TAP && b.type==Chart.Note.TAP
                    && a.key!=b.key)return a;
        }
        throw new AssertionError("no simultaneous chord");
    }
    public static void main(String[] args){
        Chart original=new Chart(2);
        int holds=0,slides=0,chords=0;
        for(int i=0;i<original.notes.size();i++){
            Chart.Note n=original.notes.get(i);
            if(n.type==Chart.Note.HOLD){holds++;yes(n.until>n.at,"HOLD duration");}
            if(n.type==Chart.Note.SLIDE){slides++;yes(n.targetKey!=n.key,"SLIDE destination");}
            if(i>0 && original.notes.get(i-1).at==n.at)chords++;
        }
        yes(holds>=3 && slides>=3 && chords>=2,"preset must actually include gestures and chords");

        Chart hold=new Chart(2);
        Chart.Note hn=find(hold,Chart.Note.HOLD);
        yes(hold.press(101,hn.key,hn.at)==5,"hold starts");
        hold.advance(hn.at+Chart.WINDOW+1);
        yes(hn.verdict==0,"HOLD must NOT disappear at tap window");
        hold.move(101,hn.key,hn.at+250);
        hold.advance(hn.until-1);
        yes(hn.verdict==0,"HOLD persists until the real end");
        hold.advance(hn.until);
        yes(hn.verdict==1 && hold.activeCount()==0,"HOLD perfect at end");
        yes(hold.latestScoredType==Chart.Note.HOLD,"HOLD completion feedback type");

        // Regression: pausing during an unfinished HOLD does not cause MISS.
        Chart pausedHold=new Chart(2);
        Chart.Note ph=find(pausedHold,Chart.Note.HOLD);
        yes(pausedHold.press(123,ph.key,ph.at)==5,"start paused hold");
        int missesBeforePause=pausedHold.missed;
        long checkpoint=pausedHold.checkpointForPause(ph.at+250);
        yes(checkpoint<ph.at && ph.verdict==0 &&
                pausedHold.missed<=missesBeforePause,
            "pause rewinds without adding a penalty");
        yes(pausedHold.press(124,ph.key,ph.at)==5,"replayed hold accepted");
        pausedHold.move(124,ph.key,ph.until-10);
        pausedHold.advance(ph.until);
        yes(ph.verdict==1,
            "replayed hold receives its own PERFECT after pause");
        // Other unplayed notes legitimately expire during the resumed section.
        yes(pausedHold.perfect>=1,"pause does not erase a retried HOLD score");
        Chart pausedSlide=new Chart(2);
        Chart.Note ps=find(pausedSlide,Chart.Note.SLIDE);
        yes(pausedSlide.press(124,ps.key,ps.at)==5,"start paused slide");
        int beforeSlidePause=pausedSlide.missed;
        pausedSlide.checkpointForPause(ps.at+100);
        yes(ps.verdict==0 && !ps.started &&
                pausedSlide.missed<=beforeSlidePause,
            "pause resets unscored slide without additional MISS");

        Chart hEarly=new Chart(2);
        Chart.Note he=find(hEarly,Chart.Note.HOLD);
        yes(hEarly.press(111,he.key,he.at)==5,"early release setup");
        yes(hEarly.release(111,he.at+100)==4,"early release fails");
        hEarly.advance(he.until+600);
        yes(he.verdict==4 && hEarly.missed>=1,"no duplicate finish after release");

        Chart hDetour=new Chart(2);
        Chart.Note hd=find(hDetour,Chart.Note.HOLD);
        yes(hDetour.press(12,hd.key,hd.at)==5,"detour starts");
        hDetour.move(12,(hd.key+1)%12,hd.at+200);
        yes(hd.verdict==0,"momentary movement must not MISS");
        hDetour.move(12,hd.key,hd.until-200);
        hDetour.advance(hd.until);
        yes(hd.verdict==1,"return to HOLD key succeeds");

        Chart slide=new Chart(2);
        Chart.Note sn=find(slide,Chart.Note.SLIDE);
        yes(slide.press(19,sn.key,sn.at)==5,"slide starts");
        slide.advance(sn.at+Chart.WINDOW+1);
        yes(sn.verdict==0,"SLIDE must survive tap expiry");
        yes(!slide.moveWithArrival(19,sn.key,sn.at+250),
            "staying at origin should not sound another note");
        yes(!slide.moveWithArrival(19,(sn.key+1)%12,sn.at+270),
            "crossing unrelated piano keys is silent");
        yes(slide.moveWithArrival(19,sn.targetKey,sn.at+330),
            "first genuine slide arrival sounds the destination");
        yes(!slide.moveWithArrival(19,sn.targetKey,sn.at+340),
            "destination note only plays once");
        yes(sn.reached,"slide target reached");
        slide.advance(sn.until-1);
        yes(sn.verdict==0,"slide ribbon remains until end");
        slide.advance(sn.until);
        yes(sn.verdict==1,"slide completes with finger at target");
        yes(slide.latestScoredType==Chart.Note.SLIDE,"SLIDE completion feedback type");

        // The last MOVE may be dispatched at precisely the SLIDE endpoint.
        // Judge the arrived target, not the stale location before that MOVE.
        Chart slideAtBoundary=new Chart(2);
        Chart.Note boundary=find(slideAtBoundary,Chart.Note.SLIDE);
        yes(slideAtBoundary.press(44,boundary.key,boundary.at)==5,
            "boundary slide starts");
        slideAtBoundary.move(44,boundary.key,boundary.at+120);
        slideAtBoundary.move(44,boundary.targetKey,boundary.until);
        yes(boundary.verdict==1,
            "arriving at destination exactly at end succeeds");
        yes(slideAtBoundary.activeCount()==0,
            "boundary-completed slide releases active pointer");
        Chart lateArrival=new Chart(2);
        Chart.Note lateNote=find(lateArrival,Chart.Note.SLIDE);
        yes(lateArrival.press(46,lateNote.key,lateNote.at)==5,
            "late-arrival slide starts");
        lateArrival.move(46,lateNote.targetKey,lateNote.until+1);
        yes(lateNote.verdict==4,
            "arriving after end must not count as an on-time slide");

        Chart slideTooLate=new Chart(2);
        Chart.Note expired=find(slideTooLate,Chart.Note.SLIDE);
        yes(slideTooLate.press(45,expired.key,expired.at)==5,
            "expired slide starts");
        slideTooLate.advance(expired.until);
        slideTooLate.move(45,expired.targetKey,expired.until+1);
        yes(expired.verdict==4,
            "already-expired slide does not become a hit retroactively");

        Chart stationary=new Chart(2);
        Chart.Note staticSlide=find(stationary,Chart.Note.SLIDE);
        yes(stationary.press(20,staticSlide.key,staticSlide.at)==5,"still slide starts");
        stationary.advance(staticSlide.at+Chart.WINDOW+10);
        yes(staticSlide.verdict==0,"static pointer should not instantly miss");
        stationary.advance(staticSlide.until);
        yes(staticSlide.verdict==4,"untraced slide fails at actual end only");

        Chart sEarly=new Chart(2);
        Chart.Note se=find(sEarly,Chart.Note.SLIDE);
        yes(sEarly.press(21,se.key,se.at)==5,"slide early release starts");
        sEarly.move(21,se.targetKey,se.at+250);
        yes(sEarly.release(21,se.at+300)==4,"slide early release fails");
        yes(se.verdict==4,"slide early release set");
        
        Chart multi=new Chart(2);
        Chart.Note first=chord(multi);
        Chart.Note second=null;
        for(Chart.Note note:multi.notes)
            if(note!=first && note.at==first.at && note.key!=first.key && note.type==Chart.Note.TAP) {
                second=note;break;
            }
        yes(second!=null,"second chord key");
        yes(multi.press(77,first.key,first.at)==1,"chord first finger");
        yes(multi.press(88,second.key,second.at)==1,"chord second finger");
        yes(first.verdict==1 && second.verdict==1,"both chord notes judged independently");
        yes(multi.bestCombo>=2,"chord combo");

        Chart chordIdle=new Chart(2);
        chordIdle.advance(chordIdle.end);
        yes(chordIdle.missed==chordIdle.notes.size(),"unplayed chart all misses");

        Chart latePress=new Chart(2);
        Chart.Note late=find(latePress,Chart.Note.HOLD);
        yes(latePress.press(99,late.key,late.at+140)==5,"GOOD start");
        latePress.advance(late.until);
        yes(late.verdict==3,"hold start quality kept through finish");

        Chart cancelled=new Chart(2);
        Chart.Note cn=find(cancelled,Chart.Note.HOLD);
        yes(cancelled.press(51,cn.key,cn.at)==5,"cancel setup");
        yes(cancelled.cancelAll()==1,"cancel in-flight");
        yes(cn.verdict==4 && cancelled.activeCount()==0,"cancel clears pointer state");
        yes(cancelled.cancelAll()==0,"cancel idempotent");

        System.out.println("PASS: HOLD/SLIDE lifecycle, motion, static finger, chord, cancel, score and expiration");
    }
}
