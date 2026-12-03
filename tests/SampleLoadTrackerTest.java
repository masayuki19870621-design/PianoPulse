package jp.pianopulse;

/** Regression tests for SoundPool callbacks before or after load returns. */
public final class SampleLoadTrackerTest {
    private static void assertTrue(boolean ok,String message){
        if(!ok)throw new AssertionError(message);
    }
    public static void main(String[] args) {
        SampleLoadTracker bank=new SampleLoadTracker(24);
        // Exactly the dangerous case for the first loaded note C4.
        bank.complete(101,0);
        bank.register(0,101);
        assertTrue(bank.isReady(0),"C4 early callback was lost");
        assertTrue(bank.idAt(0)==101,"C4 sound ID changed");

        bank.register(1,102);
        assertTrue(!bank.isReady(1),"unfinished C#4 incorrectly ready");
        bank.complete(102,0);
        assertTrue(bank.isReady(1),"normal callback not acknowledged");

        bank.complete(103,-1);
        bank.register(2,103);
        assertTrue(!bank.isReady(2),"failed sample must not be used");
        assertTrue(bank.failedCount()==1,"failed decode not counted");

        bank.register(3,0);
        assertTrue(!bank.isReady(3),"soundId=0 must be unavailable");
        assertTrue(bank.failedCount()==2,"failed queue not counted");
        assertTrue(bank.readyCount()==2,"ready sample count");
        assertTrue(bank.registeredCount()==3,"registered sample count");
        assertTrue(bank.idAt(2)==0,"failed ID should not be exposed");
        System.out.println("PASS: SoundPool load completion race and failure fallback");
    }
}
