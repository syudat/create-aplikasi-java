package com.androlua;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Environment;
import android.util.Log;
import java.io.File;
import java.io.FileOutputStream;

/**
 * Folder proyek aktif (satu-satunya sumber kebenaran lokasi proyek).
 *
 * Nilai tersimpan ada di SharedPreferences "pengaturan" kunci
 * "folder_proyek" (diatur di PengaturanActivity kategori Folder Proyek).
 * Bila kosong, folder bawaan Download/project dipakai — sama seperti
 * versi lama, supaya pengguna lama tidak kehilangan proyeknya.
 *
 * Bila jalur tersimpan tidak valid (kosong, bukan jalur absolut, berupa
 * berkas, tidak bisa dibuat, atau tidak bisa ditulis), folder bawaan
 * dipakai dan alasannya dicatat di kunci "folder_proyek_alasan_terakhir"
 * (juga ditulis ke log) supaya layar Pengaturan bisa menampilkannya
 * dengan jujur, bukan diam-diam berpindah.
 *
 * Logika pemilihan/validasi (pilih/periksa) hanya memakai java.io
 * sehingga bisa diuji di JVM biasa dengan folder sementara; hanya
 * folder(Context)/bawaan() yang menyentuh API Android.
 */
public class FolderProyek {

    public static final String NAMA_PREF = "pengaturan";
    public static final String KUNCI_FOLDER = "folder_proyek";
    public static final String KUNCI_ALASAN = "folder_proyek_alasan_terakhir";

    private FolderProyek() {
    }

    /** Hasil pemilihan folder: folder yang dipakai + alasan bila jatuh ke bawaan. */
    public static class Hasil {
        /** Folder yang benar-benar dipakai. */
        public final File folder;
        /** True bila jalur yang diperiksa valid dan dipakai apa adanya. */
        public final boolean valid;
        /** True bila folder yang dipakai adalah folder kustom (bukan bawaan). */
        public final boolean kustom;
        /** Alasan jatuh ke bawaan; "" bila tidak ada masalah. */
        public final String alasan;

        Hasil(File folder, boolean valid, boolean kustom, String alasan) {
            this.folder = folder;
            this.valid = valid;
            this.kustom = kustom;
            this.alasan = alasan == null ? "" : alasan;
        }
    }

    /** Folder bawaan: Download/project di penyimpanan eksternal. */
    public static File bawaan() {
        return new File(Environment.getExternalStorageDirectory(),
                "Download/project");
    }

    /**
     * Periksa satu jalur calon folder proyek. Valid berarti: tidak kosong,
     * jalur absolut, bisa dibuat sebagai folder, dan benar-benar bisa
     * ditulis (dibuktikan dengan berkas uji kecil yang langsung dihapus,
     * karena File.canWrite() saja sering berbohong di penyimpanan
     * bersama Android). Mengembalikan Hasil dengan alasan berbahasa
     * Indonesia bila tidak valid; folder pada Hasil tidak valid adalah
     * folder bawaan.
     */
    public static Hasil periksa(String jalur, File folderBawaan) {
        if (jalur == null || jalur.trim().isEmpty()) {
            return new Hasil(folderBawaan, false, false,
                    TeksUI.t("jalur folder kosong"));
        }
        String bersih = jalur.trim();
        // Buang garis miring di akhir (kecuali akar "/") supaya jalur
        // tersimpan rapi dan perbandingan dengan bawaan tepat.
        while (bersih.length() > 1 && bersih.endsWith("/")) {
            bersih = bersih.substring(0, bersih.length() - 1);
        }
        File calon = new File(bersih);
        if (!calon.isAbsolute()) {
            return new Hasil(folderBawaan, false, false,
                    TeksUI.t("jalur harus absolut, contoh /storage/emulated/0/Download/project"));
        }
        if (calon.exists() && !calon.isDirectory()) {
            return new Hasil(folderBawaan, false, false,
                    TeksUI.t("jalur itu berupa berkas, bukan folder: ") + bersih);
        }
        if (!calon.isDirectory() && !calon.mkdirs() && !calon.isDirectory()) {
            return new Hasil(folderBawaan, false, false,
                    TeksUI.t("folder tidak bisa dibuat: ") + bersih);
        }
        if (!bisaDitulis(calon)) {
            return new Hasil(folderBawaan, false, false,
                    TeksUI.t("folder tidak bisa ditulis (izin penyimpanan?): ") + bersih);
        }
        boolean kustom = folderBawaan == null
                || !bersih.equals(folderBawaan.getAbsolutePath());
        return new Hasil(calon, true, kustom, "");
    }

    /**
     * Pilih folder dari nilai tersimpan: kosong berarti bawaan (bukan
     * galat), nilai tidak valid berarti jatuh ke bawaan dengan alasan.
     */
    public static Hasil pilih(String tersimpan, File folderBawaan) {
        if (tersimpan == null || tersimpan.trim().isEmpty()) {
            return new Hasil(folderBawaan, true, false, "");
        }
        return periksa(tersimpan, folderBawaan);
    }

    /** Bukti tulis nyata: buat berkas uji kecil lalu hapus lagi. */
    static boolean bisaDitulis(File folder) {
        if (folder == null || !folder.isDirectory()) return false;
        File uji = new File(folder,
                ".uji-tulis-kausar-" + System.nanoTime() + ".tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(uji);
            out.write(1);
            out.flush();
            out.close();
            out = null;
            return uji.isFile();
        } catch (Throwable t) {
            return false;
        } finally {
            if (out != null) {
                try {
                    out.close();
                } catch (Throwable ignored) {
                }
            }
            try {
                if (uji.exists()) uji.delete();
            } catch (Throwable ignored) {
            }
        }
    }

    /**
     * Folder proyek aktif menurut pengaturan. Folder dibuat bila belum
     * ada. Bila jalur tersimpan tidak valid, folder bawaan dikembalikan
     * dan alasannya dicatat di SharedPreferences + log.
     */
    public static File folder(Context ctx) {
        File bawaan = bawaan();
        if (ctx == null) {
            try {
                bawaan.mkdirs();
            } catch (Throwable ignored) {
            }
            return bawaan;
        }
        String tersimpan = "";
        SharedPreferences pref = null;
        try {
            pref = ctx.getSharedPreferences(NAMA_PREF, Context.MODE_PRIVATE);
            tersimpan = pref.getString(KUNCI_FOLDER, "");
        } catch (Throwable t) {
            // Nilai tersimpan bertipe salah / pref rusak: pakai bawaan.
            tersimpan = "";
        }
        Hasil hasil = pilih(tersimpan, bawaan);
        if (!hasil.valid) {
            Log.w("FolderProyek", TeksUI.t("Folder proyek tersimpan tidak valid (")
                    + hasil.alasan + "), memakai bawaan "
                    + bawaan.getAbsolutePath());
            catatAlasan(pref, hasil.alasan);
            try {
                bawaan.mkdirs();
            } catch (Throwable ignored) {
            }
            return bawaan;
        }
        // Folder valid (kustom atau bawaan): pastikan ada, hapus catatan
        // alasan lama supaya Pengaturan tidak menampilkan peringatan basi.
        try {
            hasil.folder.mkdirs();
        } catch (Throwable ignored) {
        }
        catatAlasan(pref, "");
        return hasil.folder;
    }

    /** Jalur absolut folder proyek aktif. */
    public static String jalur(Context ctx) {
        return folder(ctx).getAbsolutePath();
    }

    /** Alasan terakhir jatuh ke bawaan ("" bila tidak ada). */
    public static String alasanTerakhir(Context ctx) {
        try {
            String v = ctx.getSharedPreferences(NAMA_PREF, Context.MODE_PRIVATE)
                    .getString(KUNCI_ALASAN, "");
            return v == null ? "" : v;
        } catch (Throwable t) {
            return "";
        }
    }

    private static void catatAlasan(SharedPreferences pref, String alasan) {
        if (pref == null) return;
        try {
            String lama = pref.getString(KUNCI_ALASAN, "");
            if (alasan.equals(lama == null ? "" : lama)) return;
            pref.edit().putString(KUNCI_ALASAN, alasan).apply();
        } catch (Throwable ignored) {
        }
    }
}
