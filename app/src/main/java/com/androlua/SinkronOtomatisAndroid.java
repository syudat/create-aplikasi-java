package com.androlua;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import java.io.File;
import java.io.FileInputStream;
import java.text.SimpleDateFormat;
import java.util.Date;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Perekat Android untuk sinkronisasi otomatis (SinkronOtomatis) dan
 * pasar online: SharedPreferences, pembacaan token github.cfg dari
 * Context (bukan Activity, supaya bisa dipanggil penerima alarm),
 * pemicu latar, dan penjadwalan berkala AlarmManager.
 *
 * Pemicu yang tersedia:
 * - pemicuAplikasiDibuka(): dipanggil layar utama saat aplikasi dibuka
 *   (satu baris di JavaHomeActivity; lihat laporan perubahan).
 * - pemicuProyekBerubah(): dipanggil sesudah proyek disimpan/dibangun.
 * - PenerimaSinkron: alarm berkala tiap 6 jam + sesudah HP menyala.
 * - sinkronSekarang(): tombol manual di CloudActivity.
 *
 * Semua pemicu menghormati saklar aktif dan jeda minimum supaya tidak
 * menghabiskan kuota; hanya sinkronSekarang yang memaksa jalan.
 * Keadaan terakhir selalu tersimpan untuk ditampilkan di CloudActivity.
 */
public class SinkronOtomatisAndroid {

    /** Berkas SharedPreferences bersama pasar online + sinkron otomatis. */
    public static final String NAMA_PREF = "kausar_pasar_cloud";
    public static final String KUNCI_AKTIF = "sinkron_otomatis_aktif";
    public static final String KUNCI_REPO_PASAR = "pasar_repo_github";

    /** Aksi broadcast alarm sinkron berkala. */
    public static final String AKSI_SINKRON = "com.androlua.SINKRON_OTOMATIS";

    /** Jarak sinkron berkala: 6 jam. */
    public static final long JARAK_BERKALA_MS = 6L * 60L * 60L * 1000L;
    /** Jeda minimum pemicu aplikasi dibuka: 5 menit. */
    public static final long JEDA_BUKA_MS = 5L * 60L * 1000L;
    /** Jeda minimum pemicu proyek berubah: 1 menit. */
    public static final long JEDA_UBAH_MS = 60L * 1000L;

    private static final AtomicBoolean SEDANG_JALAN = new AtomicBoolean(false);

    /** Pendengar selesai sinkron; dipanggil di thread utama. */
    public interface Pendengar {
        void selesai(SinkronOtomatis.Hasil hasil);
    }

    public static SharedPreferences pref(Context ctx) {
        return ctx.getSharedPreferences(NAMA_PREF, Context.MODE_PRIVATE);
    }

    public static boolean aktif(Context ctx) {
        return pref(ctx).getBoolean(KUNCI_AKTIF, false);
    }

    /** Nyalakan/matikan saklar; menyalakan juga memasang alarm berkala. */
    public static void aturAktif(Context ctx, boolean nyala) {
        pref(ctx).edit().putBoolean(KUNCI_AKTIF, nyala).apply();
        if (nyala) {
            jadwalkanBerkala(ctx);
        } else {
            batalkanBerkala(ctx);
        }
    }

    /** Token GitHub tersimpan (berkas github.cfg yang sama); "" bila belum ada. */
    public static String bacaToken(Context ctx) {
        File f = new File(ctx.getFilesDir(), "github.cfg");
        if (!f.exists()) return "";
        try {
            FileInputStream masuk = new FileInputStream(f);
            byte[] data = new byte[(int) f.length()];
            int n = masuk.read(data);
            masuk.close();
            if (n <= 0) return "";
            return new String(data, 0, n, "UTF-8").trim();
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Keadaan sinkron berbasis SharedPreferences. */
    public static SinkronOtomatis.Keadaan keadaan(final Context ctx) {
        final SharedPreferences p = pref(ctx.getApplicationContext());
        return new SinkronOtomatis.Keadaan() {
            @Override
            public String baca(String kunci) {
                return p.getString(kunci, "");
            }

            @Override
            public void tulis(String kunci, String nilai) {
                p.edit().putString(kunci, nilai == null ? "" : nilai).apply();
            }
        };
    }

    /** Folder proyek aktif menurut Pengaturan (bawaan Download/project). */
    public static File dirRootProyek(Context ctx) {
        return FolderProyek.folder(ctx);
    }

    public static File dirSementara() {
        return new File(Environment.getExternalStorageDirectory(),
                "Download/" + SinkronCloud.DIR_CLOUD + "/.sementara");
    }

    // ------------------------------------------------------------ pemicu

    /** Panggil dari layar utama saat aplikasi dibuka. */
    public static void pemicuAplikasiDibuka(Context ctx) {
        if (!aktif(ctx)) return;
        jadwalkanBerkala(ctx);
        jalankanDiLatar(ctx, JEDA_BUKA_MS, null);
    }

    /** Panggil sesudah proyek disimpan atau selesai dibangun. */
    public static void pemicuProyekBerubah(Context ctx) {
        if (!aktif(ctx)) return;
        jalankanDiLatar(ctx, JEDA_UBAH_MS, null);
    }

    /** Sinkron sekarang juga (tombol manual); mengabaikan jeda minimum. */
    public static boolean sinkronSekarang(Context ctx, Pendengar pendengar) {
        return jalankanDiLatar(ctx, 0, pendengar);
    }

    public static boolean sedangJalan() {
        return SEDANG_JALAN.get();
    }

    /**
     * Jalankan satu putaran sinkron di thread latar. Mengembalikan
     * false bila tidak jadi jalan (sedang jalan, atau jeda minimum
     * belum lewat); pendengar hanya dipanggil bila benar-benar jalan.
     */
    public static boolean jalankanDiLatar(final Context ctx, long jedaMinMs,
                                          final Pendengar pendengar) {
        final Context aplikasi = ctx.getApplicationContext();
        if (jedaMinMs > 0) {
            long terakhir = bacaLong(pref(aplikasi).getString(
                    SinkronOtomatis.KUNCI_TERAKHIR_WAKTU, ""));
            if (terakhir > 0
                    && System.currentTimeMillis() - terakhir < jedaMinMs) {
                return false;
            }
        }
        if (!SEDANG_JALAN.compareAndSet(false, true)) return false;
        new Thread(new Runnable() {
            @Override
            public void run() {
                SinkronOtomatis.Hasil hasil;
                try {
                    hasil = SinkronOtomatis.jalankan(
                            bacaToken(aplikasi), SinkronCloud.API_GITHUB,
                            new SinkronCloud.PengirimHttpBawaan(),
                            dirRootProyek(aplikasi), dirSementara(),
                            keadaan(aplikasi), System.currentTimeMillis());
                } finally {
                    SEDANG_JALAN.set(false);
                }
                if (pendengar != null) {
                    final SinkronOtomatis.Hasil hasilAkhir = hasil;
                    new Handler(Looper.getMainLooper()).post(new Runnable() {
                        @Override
                        public void run() {
                            pendengar.selesai(hasilAkhir);
                        }
                    });
                }
            }
        }).start();
        return true;
    }

    // ------------------------------------------------------------ alarm

    /** Pasang alarm berkala tidak persis (tanpa izin alarm persis). */
    public static void jadwalkanBerkala(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return;
            am.setInexactRepeating(AlarmManager.ELAPSED_REALTIME_WAKEUP,
                    SystemClock.elapsedRealtime() + JARAK_BERKALA_MS,
                    JARAK_BERKALA_MS, pendingIntentSinkron(ctx));
        } catch (Throwable ignored) {
        }
    }

    public static void batalkanBerkala(Context ctx) {
        try {
            AlarmManager am = (AlarmManager) ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pendingIntentSinkron(ctx));
        } catch (Throwable ignored) {
        }
    }

    private static PendingIntent pendingIntentSinkron(Context ctx) {
        Intent intent = new Intent(ctx, PenerimaSinkron.class);
        intent.setAction(AKSI_SINKRON);
        int bendera = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            bendera |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, 0, intent, bendera);
    }

    // ------------------------------------------------------------ status

    /**
     * Teks keadaan untuk layar Cloud: saklar, sinkron terakhir kapan,
     * berhasil/gagal, dan alasannya. Jujur bila belum pernah jalan
     * atau token belum ada.
     */
    public static String statusTeks(Context ctx) {
        StringBuilder sb = new StringBuilder();
        boolean nyala = aktif(ctx);
        sb.append(nyala
                ? TeksUI.t("Sinkronisasi otomatis: aktif. ")
                : TeksUI.t("Sinkronisasi otomatis: tidak aktif. "));
        if (nyala && bacaToken(ctx).isEmpty()) {
            sb.append(TeksUI.t("Token GitHub belum diisi, sinkron tidak akan jalan sampai token diisi di Pengaturan GitHub. "));
        }
        SharedPreferences p = pref(ctx);
        long terakhir = bacaLong(p.getString(SinkronOtomatis.KUNCI_TERAKHIR_WAKTU, ""));
        if (terakhir <= 0) {
            sb.append(TeksUI.t("Belum pernah sinkron otomatis."));
            return sb.toString();
        }
        String kapan = new SimpleDateFormat("dd-MM-yyyy HH:mm", Locale.US)
                .format(new Date(terakhir));
        boolean berhasil = "1".equals(p.getString(
                SinkronOtomatis.KUNCI_TERAKHIR_BERHASIL, ""));
        String pesan = p.getString(SinkronOtomatis.KUNCI_TERAKHIR_PESAN, "");
        sb.append(TeksUI.t("Sinkron terakhir ")).append(kapan).append(": ")
                .append(berhasil ? TeksUI.t("berhasil. ") : TeksUI.t("belum berhasil. "))
                .append(pesan);
        return sb.toString();
    }

    private static long bacaLong(String s) {
        try {
            return s == null || s.isEmpty() ? 0 : Long.parseLong(s.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
