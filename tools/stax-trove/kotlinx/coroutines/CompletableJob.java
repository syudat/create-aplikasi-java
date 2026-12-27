package kotlinx.coroutines;

/** Stub minimal; lihat Job.java. */
public interface CompletableJob extends Job {
    boolean complete();

    boolean completeExceptionally(Throwable exception);
}
