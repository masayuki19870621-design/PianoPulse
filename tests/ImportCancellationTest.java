package jp.pianopulse;

import java.util.concurrent.CancellationException;

public final class ImportCancellationTest {
    static void check(boolean value,String reason){
        if(!value)throw new AssertionError(reason);
    }
    static void expectsCancel(Runnable action) {
        try{action.run();throw new AssertionError("Cancellation not detected");}
        catch(CancellationException expected){}
    }
    public static void main(String[] args) {
        ImportCancellation.check(null);
        ImportCancellation.check(()->false);
        expectsCancel(()->ImportCancellation.check(()->true));
        expectsCancel(()->ImportCancellation.check(()->true,1L));
        Thread.currentThread().interrupt();
        try{expectsCancel(()->ImportCancellation.check(()->false));}
        finally{Thread.interrupted();}
        boolean timedOut=false;
        try{ImportCancellation.check(()->false,1L);}
        catch(IllegalStateException expected){timedOut=true;}
        check(timedOut,"stalled decoder must still time out");
        ImportCancellation.check(()->false,System.nanoTime()+10_000_000_000L);
        System.out.println("PASS: cancelled/stale imports stop promptly and preserve decoder timeout");
    }
}
