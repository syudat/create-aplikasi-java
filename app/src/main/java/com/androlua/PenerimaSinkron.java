package com.androlua;

import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;

/**
 * Penerima alarm sinkron berkala + sesudah HP menyala.
 *
 * CATATAN: kelas ini baru bekerja sesudah didaftarkan di
 * AndroidManifest.xml (berkas itu tidak diubah di tugas ini; XML yang
 * dibutuhkan ada di laporan perubahan):
 *
 * <receiver
 *     android:name="com.androlua.PenerimaSinkron"
 *     android:enabled="true"
 *     android:exported="true">
 *     <intent-filter>
 *         <action android:name="android.intent.action.BOOT_COMPLETED" />
 *         <action android:name="com.androlua.SINKRON_OTOMATIS" />
 *     </intent-filter>
 * </receiver>
 *
 * Izin RECEIVE_BOOT_COMPLETED sudah ada di manifest. exported=true
 * mengikuti pola PenerimaBootAdb yang sudah ada (supaya siaran sistem
 * BOOT_COMPLETED sampai); pemicuan dari aplikasi lain tidak berbahaya
 * karena sinkron hanya menyalin proyek pengguna ke repo GitHub-nya
 * sendiri dan dibatasi jeda minimum.
 */
public class PenerimaSinkron extends BroadcastReceiver {

    @Override
    public void onReceive(Context context, Intent intent) {
        if (!SinkronOtomatisAndroid.aktif(context)) return;
        // Alarm tidak persis bisa hilang sesudah HP menyala ulang;
        // pasang lagi setiap penerima ini terpanggil.
        SinkronOtomatisAndroid.jadwalkanBerkala(context);
        final PendingResult hasilTunda = goAsync();
        boolean jalan = SinkronOtomatisAndroid.jalankanDiLatar(context,
                SinkronOtomatisAndroid.JEDA_BUKA_MS,
                new SinkronOtomatisAndroid.Pendengar() {
                    @Override
                    public void selesai(SinkronOtomatis.Hasil hasil) {
                        hasilTunda.finish();
                    }
                });
        if (!jalan) {
            hasilTunda.finish();
        }
    }
}
