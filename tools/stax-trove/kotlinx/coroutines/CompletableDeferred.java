package kotlinx.coroutines;

import java.util.concurrent.CancellationException;

/** Stub minimal; lihat Job.java. */
public interface CompletableDeferred<T> extends CompletableJob {
    void cancel(CancellationException exception);

    boolean complete(T value);

    CancellationException getCancellationException();
}
