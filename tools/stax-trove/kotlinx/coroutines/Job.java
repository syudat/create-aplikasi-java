package kotlinx.coroutines;

/**
 * Stub minimal kotlinx.coroutines.Job untuk compiler Kotlin di Android.
 * Hanya anggota yang dirujuk compiler (Cancellation.isCancelled) yang
 * disediakan; job sungguhan tidak pernah dipasang di jalur kompilasi Plus,
 * jadi Cancellation selalu melihat job kosong / tidak batal.
 */
public interface Job {
    boolean isCancelled();
}
