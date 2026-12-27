package kotlinx.coroutines;

/** Pabrik CompletableJob sederhana yang benar-benar menyimpan keadaan. */
public final class JobKt {
    private JobKt() {
    }

    public static CompletableJob Job(Job parent) {
        return new SimpleCompletableJob();
    }

    static final class SimpleCompletableJob implements CompletableJob {
        private volatile boolean cancelled;
        private volatile boolean completed;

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
        public synchronized boolean completeExceptionally(Throwable exception) {
            if (completed || cancelled) return false;
            cancelled = true;
            completed = true;
            return true;
        }
    }
}
