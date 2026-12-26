package com.androlua;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import java.io.File;

/**
 * Penerima alarm cadangan otomatis + BOOT_COMPLETED.
 *
 * - BOOT_COMPLETED: pasang lagi jadwal (alarm hilang saat HP restart;
 *   izin RECEIVE_BOOT_COMPLETED sudah ada di manifest).
 * - Aksi cadangan (dari AlarmManager lewat PenjadwalCadangan):
 *   cadangkan semua proyek di folder proyek aktif ke
 *   Download/cadangan-kausar di utas latar (goAsync), catat hasil
 *   terakhir, lalu jadwalkan cadangan berikutnya.
 *
 * Receiver ini exported=true di manifest (syarat BOOT_COMPLETED di
 * perangkat ini, sama seperti PenerimaBootAdb), jadi aksi cadangan
 * dijaga: hanya jalan bila mode bukan mati dan waktunya memang sudah
 * tiba menurut catatan jadwal (toleransi 10 menit). Siaran palsu dari
 * aplikasi lain sebelum waktunya diabaikan dan tidak menggeser jadwal.
 */
public class PenerimaCadangan extends BroadcastReceiver {

    /** Toleransi alarm datang sedikit lebih awal dari catatan (ms). */
    private static final long TOLERANSI_AWAL = 10L * 60L * 1000L;

    @Override
    public void onReceive(final Context context, Intent intent) {
        if (context == null || intent == null) return;
        String aksi = intent.getAction();
        if (Intent.ACTION_BOOT_COMPLETED.equals(aksi)) {
            try {
                PenjadwalCadangan.pasang(context);
            } catch (Throwable ignored) {
            }
            return;
        }
        if (!PenjadwalCadangan.AKSI_CADANGAN.equals(aksi)) return;
        if (PenjadwalCadangan.intervalDari(
                PenjadwalCadangan.mode(context)) <= 0L) {
            // Mode mati: pastikan tidak ada alarm tersisa.
            PenjadwalCadangan.batalkan(context);
            return;
        }
        long terjadwal = PenjadwalCadangan.waktuTerjadwal(context);
        long sekarang = System.currentTimeMillis();
        if (terjadwal > 0L && sekarang + TOLERANSI_AWAL < terjadwal) {
            // Belum waktunya: bukan alarm kita (atau alarm lama yang
            // sudah diganti jadwalnya). Abaikan, jangan geser jadwal.
            return;
        }
        final PendingResult hasilTertunda = goAsync();
        final Context konteksAplikasi = context.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    File folderProyek = FolderProyek.folder(konteksAplikasi);
                    File folderCadangan =
                            PenjadwalCadangan.folderCadanganBawaan();
                    PenjadwalCadangan.Hasil hasil =
                            PenjadwalCadangan.buatCadanganSemua(
                                    folderProyek, folderCadangan,
                                    System.currentTimeMillis());
                    PenjadwalCadangan.catatHasil(konteksAplikasi, hasil,
                            System.currentTimeMillis());
                } catch (Throwable t) {
                    try {
                        PenjadwalCadangan.catatHasil(konteksAplikasi,
                                new PenjadwalCadangan.Hasil(false, null, 0,
                                        TeksUI.t("gagal membuat cadangan: ")
                                                + t.getMessage()),
                                System.currentTimeMillis());
                    } catch (Throwable ignored) {
                    }
                } finally {
                    // Jadwal berikutnya dipasang apa pun hasil cadangan
                    // ini, supaya satu kegagalan tidak mematikan jadwal.
                    try {
                        PenjadwalCadangan.jadwalkanBerikutnya(konteksAplikasi);
                    } catch (Throwable ignored) {
                    }
                    try {
                        hasilTertunda.finish();
                    } catch (Throwable ignored) {
                    }
                }
            }
        }, "cadangan-otomatis").start();
    }
}
