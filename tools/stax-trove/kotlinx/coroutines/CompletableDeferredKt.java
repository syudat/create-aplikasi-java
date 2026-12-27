package kotlinx.coroutines;

import java.util.concurrent.CancellationException;

/** Pabrik CompletableDeferred sederhana yang benar-benar menyimpan keadaan. */
public final class CompletableDeferredKt {
    private CompletableDeferredKt() {
    }

    public static <T> CompletableDeferred<T> CompletableDeferred(Job parent) {
        return new SimpleCompletableDeferred<T>();
    }

    static final class SimpleCompletableDeferred<T> implements CompletableDeferred<T> {
        private volatile boolean cancelled;
        private volatile boolean completed;
        private volatile CancellationException cancellationException;

        @Override
        public boolean isCancelled() {
            return cancelled;
        }

        @Override
        public synchronized boolean complete() {
            if (completed || cancelled) return false;
            completed = true;
            return true;
        }

        @Override
        public synchronized boolean complete(T value) {
            if (completed || cancelled) return false;
            completed = true;
            return true;
        }

        @Override
        public synchronized boolean completeExceptionally(Throwable exception) {
            if (completed || cancelled) return false;
            cancelled = true;
            completed = true;
            cancellationException = exception instanceof CancellationException
                    ? (CancellationException) exception
                    : new CancellationException(String.valueOf(exception));
            return true;
        }

        @Override
        public synchronized void cancel(CancellationException exception) {
            if (completed || cancelled) return;
            cancelled = true;
            completed = true;
            cancellationException = exception;
        }

        @Override
        public CancellationException getCancellationException() {
            CancellationException e = cancellationException;
            return e != null ? e : new CancellationException("Job was cancelled");
        }
    }
}
