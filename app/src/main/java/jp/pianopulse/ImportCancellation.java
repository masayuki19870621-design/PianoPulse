package jp.pianopulse;

import java.util.concurrent.CancellationException;
import java.util.function.BooleanSupplier;

/** Cancellation gate shared by long-running media import and its decoder. */
final class ImportCancellation {
    private ImportCancellation(){}
    static void check(BooleanSupplier cancelled) {
        if(Thread.currentThread().isInterrupted() ||
           (cancelled!=null && cancelled.getAsBoolean()))
            throw new CancellationException("取り込みをキャンセルしました。");
    }
    static void check(BooleanSupplier cancelled,long deadlineNs) {
        check(cancelled); // Cancellation takes priority over a timeout.
        if(System.nanoTime()>deadlineNs)
            throw new IllegalStateException(
                "音声デコードが停止しました。短いファイルをお試しください。");
    }
}
