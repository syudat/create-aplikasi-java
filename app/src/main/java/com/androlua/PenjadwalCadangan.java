package com.androlua;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Build;
import android.os.Environment;
import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Cadangan otomatis terjadwal (kategori Cadangan Otomatis di Pengaturan).
 *
 * Penjadwalan nyata tanpa dependensi baru: AlarmManager satu kali
 * (setAndAllowWhileIdle di Android 6+, set() di bawahnya — keduanya
 * tidak tepat persis dan bisa ditunda Android demi hemat baterai),
 * dijadwalkan ulang oleh PenerimaCadangan sesudah tiap cadangan dan
 * dipasang lagi sesudah HP restart lewat BOOT_COMPLETED. Jadwal:
 * cadangan pertama pukul 02.00 berikutnya, lalu tiap hari (harian)
 * atau tiap 7 hari (mingguan) dari jadwal itu.
 *
 * Isi cadangan: satu ZIP bertanggal berisi SEMUA proyek di folder
 * proyek aktif (FolderProyek), format entri sama seperti Ekspor ZIP
 * ("NamaProyek/init.lua", ...). Folder bin/ dan build/ di tingkat atas
 * proyek serta berkas *.zip tidak ikut (sama seperti EksporProyek,
 * ditambah build/). Hasil disimpan di Download/cadangan-kausar/
 * (di luar folder proyek supaya tidak ikut tercadang dan tidak hilang
 * bila folder proyek diganti), paling banyak 7 berkas terbaru.
 *
 * Hasil terakhir (waktu, berhasil/gagal, jalur/pesan) dicatat di
 * SharedPreferences "pengaturan" dan ditampilkan di layar kategori
 * Cadangan Otomatis.
 *
 * Logika ZIP/retensi/jadwal (buatCadanganSemua, retensi,
 * waktuBerikutnya, intervalDari) hanya memakai java.io/java.util
 * sehingga bisa diuji di JVM biasa dengan folder sementara.
 */
public class PenjadwalCadangan {

    /** Aksi intent alarm cadangan (eksplisit ke PenerimaCadangan). */
    public static final String AKSI_CADANGAN =
            "com.androlua.CADANGAN_OTOMATIS";

    public static final String NAMA_PREF = "pengaturan";
    public static final String KUNCI_MODE = "cadangan_otomatis";
    public static final String KUNCI_JADWAL_MODE = "cadangan_jadwal_mode";
    public static final String KUNCI_JADWAL_WAKTU = "cadangan_jadwal_waktu";
    public static final String KUNCI_TERAKHIR_WAKTU = "cadangan_terakhir_waktu";
    public static final String KUNCI_TERAKHIR_BERHASIL = "cadangan_terakhir_berhasil";
    public static final String KUNCI_TERAKHIR_JALUR = "cadangan_terakhir_jalur";
    public static final String KUNCI_TERAKHIR_PESAN = "cadangan_terakhir_pesan";

    /** Paling banyak berkas cadangan otomatis yang disimpan. */
    public static final int MAKS_CADANGAN = 7;
    /** Awalan nama berkas cadangan otomatis. */
    public static final String AWALAN_BERKAS = "cadangan-proyek-";

    private static final long SEHARI = 24L * 60L * 60L * 1000L;
    private static final int KODE_MINTA = 7301;

    private PenjadwalCadangan() {
    }

    /** Hasil satu kali pembuatan cadangan semua proyek. */
    public static class Hasil {
        public final boolean berhasil;
        /** Berkas ZIP hasil; null bila gagal. */
        public final File berkas;
        public final int jumlahProyek;
        /** Pesan jujur untuk dicatat/ditampilkan. */
        public final String pesan;

        Hasil(boolean berhasil, File berkas, int jumlahProyek, String pesan) {
            this.berhasil = berhasil;
            this.berkas = berkas;
            this.jumlahProyek = jumlahProyek;
            this.pesan = pesan == null ? "" : pesan;
        }
    }

    // ------------------------------------------------------------ jadwal

    /** Interval mode: harian 1 hari, mingguan 7 hari, selain itu 0 (mati). */
    public static long intervalDari(String mode) {
        if ("harian".equals(mode)) return SEHARI;
        if ("mingguan".equals(mode)) return 7L * SEHARI;
        return 0L;
    }

    /**
     * Waktu cadangan pertama: pukul 02.00 berikutnya sesudah sekarang
     * (waktu setempat). Murni hitungan kalender, bisa diuji di JVM.
     */
    public static long waktuBerikutnya(long sekarang) {
        Calendar c = Calendar.getInstance();
        c.setTimeInMillis(sekarang);
        c.set(Calendar.HOUR_OF_DAY, 2);
        c.set(Calendar.MINUTE, 0);
        c.set(Calendar.SECOND, 0);
        c.set(Calendar.MILLISECOND, 0);
        if (c.getTimeInMillis() <= sekarang) {
            c.add(Calendar.DAY_OF_YEAR, 1);
        }
        return c.getTimeInMillis();
    }

    /** Mode tersimpan ("mati"/"harian"/"mingguan"; bawaan "mati"). */
    public static String mode(Context ctx) {
        try {
            String v = pref(ctx).getString(KUNCI_MODE, "mati");
            if ("harian".equals(v) || "mingguan".equals(v)) return v;
            return "mati";
        } catch (Throwable t) {
            return "mati";
        }
    }

    /**
     * Pasang/batalkan jadwal mengikuti mode tersimpan. Aman dipanggil
     * berulang (saat aplikasi dibuka, saat pilihan diubah, sesudah
     * boot): bila mode sama dan jadwal tersimpan masih di masa depan,
     * alarm dipasang pada waktu yang sama persis — tidak menggeser
     * jadwal mingguan dan sekaligus memulihkan alarm sesudah restart
     * (alarm hilang saat HP mati, catatan jadwal tetap ada).
     *
     * Mengembalikan waktu alarm berikutnya (ms), atau 0 bila mati/gagal.
     */
    public static long pasang(Context ctx) {
        if (ctx == null) return 0L;
        String mode = mode(ctx);
        long interval = intervalDari(mode);
        if (interval <= 0L) {
            batalkan(ctx);
            return 0L;
        }
        long sekarang = System.currentTimeMillis();
        long waktu = 0L;
        try {
            SharedPreferences p = pref(ctx);
            if (mode.equals(p.getString(KUNCI_JADWAL_MODE, ""))) {
                waktu = p.getLong(KUNCI_JADWAL_WAKTU, 0L);
            }
        } catch (Throwable ignored) {
            waktu = 0L;
        }
        if (waktu <= sekarang) {
            waktu = waktuBerikutnya(sekarang);
        }
        return pasangPada(ctx, mode, waktu) ? waktu : 0L;
    }

    /**
     * Jadwalkan cadangan berikutnya sesudah satu cadangan berjalan:
     * jadwal lama + interval (dilewati bila sudah lewat, mis. HP mati
     * lama — satu cadangan yang baru jalan dianggap menggantikan yang
     * terlewat). Dipanggil PenerimaCadangan.
     */
    public static long jadwalkanBerikutnya(Context ctx) {
        if (ctx == null) return 0L;
        String mode = mode(ctx);
        long interval = intervalDari(mode);
        if (interval <= 0L) {
            batalkan(ctx);
            return 0L;
        }
        long sekarang = System.currentTimeMillis();
        long waktu = 0L;
        try {
            waktu = pref(ctx).getLong(KUNCI_JADWAL_WAKTU, 0L);
        } catch (Throwable ignored) {
            waktu = 0L;
        }
        if (waktu <= 0L) {
            waktu = sekarang + interval;
        } else {
            while (waktu <= sekarang) {
                waktu += interval;
            }
        }
        return pasangPada(ctx, mode, waktu) ? waktu : 0L;
    }

    /** Batalkan alarm dan hapus catatan jadwal. */
    public static void batalkan(Context ctx) {
        if (ctx == null) return;
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am != null) am.cancel(pendingIntent(ctx));
        } catch (Throwable ignored) {
        }
        try {
            pref(ctx).edit()
                    .remove(KUNCI_JADWAL_MODE)
                    .remove(KUNCI_JADWAL_WAKTU)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private static boolean pasangPada(Context ctx, String mode, long waktu) {
        try {
            AlarmManager am = (AlarmManager)
                    ctx.getSystemService(Context.ALARM_SERVICE);
            if (am == null) return false;
            PendingIntent pi = pendingIntent(ctx);
            // Inexact + boleh jalan saat Doze (kuota Android untuk alarm
            // jenis ini jauh di atas kebutuhan harian/mingguan). Tanpa
            // izin alarm tepat, dan Android boleh menundanya.
            if (Build.VERSION.SDK_INT >= 23) {
                am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, waktu, pi);
            } else {
                am.set(AlarmManager.RTC_WAKEUP, waktu, pi);
            }
            pref(ctx).edit()
                    .putString(KUNCI_JADWAL_MODE, mode)
                    .putLong(KUNCI_JADWAL_WAKTU, waktu)
                    .apply();
            return true;
        } catch (Throwable t) {
            return false;
        }
    }

    private static PendingIntent pendingIntent(Context ctx) {
        Intent it = new Intent(ctx, PenerimaCadangan.class);
        it.setAction(AKSI_CADANGAN);
        int bendera = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) {
            bendera |= PendingIntent.FLAG_IMMUTABLE;
        }
        return PendingIntent.getBroadcast(ctx, KODE_MINTA, it, bendera);
    }

    /** Waktu alarm terjadwal tersimpan (0 bila tidak ada). */
    public static long waktuTerjadwal(Context ctx) {
        try {
            return pref(ctx).getLong(KUNCI_JADWAL_WAKTU, 0L);
        } catch (Throwable t) {
            return 0L;
        }
    }

    // ------------------------------------------------- hasil terakhir

    /** Catat hasil cadangan terakhir untuk ditampilkan di Pengaturan. */
    public static void catatHasil(Context ctx, Hasil hasil, long waktu) {
        if (ctx == null || hasil == null) return;
        try {
            pref(ctx).edit()
                    .putLong(KUNCI_TERAKHIR_WAKTU, waktu)
                    .putBoolean(KUNCI_TERAKHIR_BERHASIL, hasil.berhasil)
                    .putString(KUNCI_TERAKHIR_JALUR, hasil.berkas == null
                            ? "" : hasil.berkas.getAbsolutePath())
                    .putString(KUNCI_TERAKHIR_PESAN, hasil.pesan)
                    .apply();
        } catch (Throwable ignored) {
        }
    }

    private static SharedPreferences pref(Context ctx) {
        return ctx.getSharedPreferences(NAMA_PREF, Context.MODE_PRIVATE);
    }

    // ------------------------------------------------------------ ZIP

    /** Folder hasil cadangan otomatis: Download/cadangan-kausar. */
    public static File folderCadanganBawaan() {
        return new File(Environment.getExternalStorageDirectory(),
                "Download/cadangan-kausar");
    }

    /**
     * Cadangkan semua proyek (folder berisi init.lua) di folderProyek
     * menjadi satu ZIP bertanggal di folderCadangan, lalu terapkan
     * retensi MAKS_CADANGAN. Ditulis ke berkas sementara dulu dan
     * diganti nama sesudah selesai, supaya ZIP setengah jadi tidak
     * pernah terlihat sebagai cadangan utuh.
     */
    public static Hasil buatCadanganSemua(File folderProyek,
                                          File folderCadangan,
                                          long sekarang) {
        if (folderProyek == null || !folderProyek.isDirectory()) {
            return new Hasil(false, null, 0,
                    TeksUI.t("folder proyek tidak ditemukan: ")
                            + (folderProyek == null ? ""
                                    : folderProyek.getAbsolutePath()));
        }
        if (folderCadangan == null) {
            return new Hasil(false, null, 0, TeksUI.t("folder cadangan tidak ditentukan"));
        }
        List<File> proyek = new ArrayList<File>();
        File[] anak = folderProyek.listFiles();
        if (anak != null) {
            for (int i = 0; i < anak.length; i++) {
                if (anak[i].isDirectory()
                        && new File(anak[i], "init.lua").isFile()
                        && !samaFolder(anak[i], folderCadangan)) {
                    proyek.add(anak[i]);
                }
            }
        }
        Collections.sort(proyek, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getName().toLowerCase(Locale.US)
                        .compareTo(b.getName().toLowerCase(Locale.US));
            }
        });
        if (proyek.isEmpty()) {
            return new Hasil(false, null, 0,
                    TeksUI.t("tidak ada proyek di folder proyek aktif, tidak ada yang dicadangkan"));
        }
        if (!folderCadangan.isDirectory() && !folderCadangan.mkdirs()
                && !folderCadangan.isDirectory()) {
            return new Hasil(false, null, 0,
                    TeksUI.t("folder cadangan tidak bisa dibuat: ")
                            + folderCadangan.getAbsolutePath());
        }
        String stempel = new SimpleDateFormat("yyyy-MM-dd-HHmmss", Locale.US)
                .format(new Date(sekarang));
        File tujuan = new File(folderCadangan,
                AWALAN_BERKAS + stempel + ".zip");
        // Dua cadangan dalam detik yang sama: beri akhiran nomor.
        int nomor = 2;
        while (tujuan.exists()) {
            tujuan = new File(folderCadangan,
                    AWALAN_BERKAS + stempel + "-" + nomor + ".zip");
            nomor++;
        }
        File sementara = new File(folderCadangan,
                tujuan.getName() + ".sementara");
        ZipOutputStream zos = null;
        try {
            zos = new ZipOutputStream(new BufferedOutputStream(
                    new FileOutputStream(sementara)));
            for (int i = 0; i < proyek.size(); i++) {
                File p = proyek.get(i);
                tambahKeZip(zos, p, p.getName() + "/", true,
                        new HashSet<String>());
            }
            zos.finish();
            zos.close();
            zos = null;
            if (!sementara.isFile() || sementara.length() == 0) {
                sementara.delete();
                return new Hasil(false, null, proyek.size(),
                        TeksUI.t("berkas cadangan hasil kosong"));
            }
            if (!sementara.renameTo(tujuan)) {
                sementara.delete();
                return new Hasil(false, null, proyek.size(),
                        TeksUI.t("gagal memindahkan berkas cadangan ke ")
                                + tujuan.getAbsolutePath());
            }
            retensi(folderCadangan, MAKS_CADANGAN);
            return new Hasil(true, tujuan, proyek.size(),
                    proyek.size() + TeksUI.t(" proyek dicadangkan"));
        } catch (Throwable t) {
            try {
                if (sementara.exists()) sementara.delete();
            } catch (Throwable ignored) {
            }
            return new Hasil(false, null, proyek.size(),
                    TeksUI.t("gagal membuat cadangan: ") + t.getMessage());
        } finally {
            if (zos != null) {
                try {
                    zos.close();
                } catch (Throwable ignored) {
                }
            }
        }
    }

    /**
     * Tambah folder/berkas ke ZIP. Di tingkat atas proyek, folder bin/
     * dan build/ dilewati (hasil build besar, bisa dibuat ulang — sama
     * seperti EksporProyek untuk bin/); berkas *.zip dilewati di semua
     * tingkat. Folder yang sudah dikunjungi (tautan melingkar) dilewati.
     */
    private static void tambahKeZip(ZipOutputStream zos, File berkas,
                                    String entri, boolean tingkatAtasProyek,
                                    Set<String> dikunjungi)
            throws IOException {
        if (berkas.isDirectory()) {
            String kanon;
            try {
                kanon = berkas.getCanonicalPath();
            } catch (IOException e) {
                kanon = berkas.getAbsolutePath();
            }
            if (!dikunjungi.add(kanon)) return;
            File[] isi = berkas.listFiles();
            if (isi == null) return;
            for (int i = 0; i < isi.length; i++) {
                File a = isi[i];
                if (tingkatAtasProyek && a.isDirectory()
                        && ("bin".equals(a.getName())
                                || "build".equals(a.getName()))) {
                    continue;
                }
                tambahKeZip(zos, a,
                        entri + a.getName() + (a.isDirectory() ? "/" : ""),
                        false, dikunjungi);
            }
            return;
        }
        if (berkas.getName().toLowerCase(Locale.US).endsWith(".zip")) return;
        ZipEntry e = new ZipEntry(entri);
        e.setTime(berkas.lastModified());
        zos.putNextEntry(e);
        BufferedInputStream masuk = new BufferedInputStream(
                new FileInputStream(berkas));
        try {
            byte[] buf = new byte[16384];
            int n;
            while ((n = masuk.read(buf)) > 0) {
                zos.write(buf, 0, n);
            }
        } finally {
            masuk.close();
        }
        zos.closeEntry();
    }

    /**
     * Retensi: simpan paling banyak maks berkas cadangan otomatis
     * terbaru (awalan AWALAN_BERKAS, akhiran .zip), hapus sisanya.
     * Berkas lain di folder yang sama tidak disentuh. Mengembalikan
     * jumlah berkas yang dihapus.
     */
    public static int retensi(File folderCadangan, int maks) {
        if (folderCadangan == null || !folderCadangan.isDirectory()) return 0;
        if (maks < 0) maks = 0;
        List<File> daftar = new ArrayList<File>();
        File[] anak = folderCadangan.listFiles();
        if (anak == null) return 0;
        for (int i = 0; i < anak.length; i++) {
            String nama = anak[i].getName();
            if (anak[i].isFile() && nama.startsWith(AWALAN_BERKAS)
                    && nama.toLowerCase(Locale.US).endsWith(".zip")) {
                daftar.add(anak[i]);
            }
        }
        Collections.sort(daftar, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                long d = b.lastModified() - a.lastModified();
                if (d != 0) return d < 0 ? -1 : 1;
                return b.getName().compareTo(a.getName());
            }
        });
        int dihapus = 0;
        for (int i = maks; i < daftar.size(); i++) {
            try {
                if (daftar.get(i).delete()) dihapus++;
            } catch (Throwable ignored) {
            }
        }
        return dihapus;
    }

    private static boolean samaFolder(File a, File b) {
        if (a == null || b == null) return false;
        try {
            return a.getCanonicalPath().equals(b.getCanonicalPath());
        } catch (Throwable t) {
            return a.getAbsolutePath().equals(b.getAbsolutePath());
        }
    }
}
