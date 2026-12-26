package com.androlua.update;

import android.app.Activity;
import android.content.Intent;
import android.net.Uri;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import androidx.core.content.FileProvider;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

public class PemasangPembaruan {

    public static final int KODE_MINTA_IZIN = 9001;

    private static File berkasTertunda = null;
    private static final Handler utama = new Handler(Looper.getMainLooper());

    public interface KemajuanListener {
        void saatKemajuan(int persen);
    }

    public interface SelesaiListener {
        void saatSelesai(boolean berhasil);
    }

    public static void unduhDanPasang(final Activity activity, final InfoPembaruan info,
                                      final KemajuanListener saatKemajuan, final SelesaiListener saatSelesai) {
        new Thread(new Runnable() {
            @Override
            public void run() {
                final File berkas = unduh(activity, info, saatKemajuan);
                if (berkas == null) {
                    utama.post(new Runnable() {
                        @Override
                        public void run() {
                            saatSelesai.saatSelesai(false);
                        }
                    });
                    return;
                }
                utama.post(new Runnable() {
                    @Override
                    public void run() {
                        pasang(activity, berkas);
                        saatSelesai.saatSelesai(true);
                    }
                });
            }
        }).start();
    }

    /**
     * Mengunduh APK dari browser_download_url aset rilis GitHub
     * (tautan publik, TANPA Authorization/token). GitHub
     * mengalihkan tautan itu ke penyimpanan berkasnya;
     * HttpURLConnection mengikuti pengalihan https ke https.
     */
    private static File unduh(Activity activity, InfoPembaruan info, final KemajuanListener saatKemajuan) {
        String alamat = info.urlUnduh == null ? "" : info.urlUnduh.trim();
        if (!alamat.startsWith("https://")) return null;
        HttpURLConnection koneksi = null;
        File berkas = null;
        try {
            URL url = new URL(alamat);
            koneksi = (HttpURLConnection) url.openConnection();
            koneksi.setRequestMethod("GET");
            koneksi.setInstanceFollowRedirects(true);
            koneksi.setRequestProperty("Accept", "application/octet-stream");
            koneksi.setRequestProperty("User-Agent",
                    "KausarAPKBuilderPlus/" + PemeriksaPembaruan.namaVersiTerpasang(activity)
                            + " (Android)");
            koneksi.setConnectTimeout(15000);
            koneksi.setReadTimeout(30000);
            koneksi.connect();
            if (koneksi.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            long total = koneksi.getContentLengthLong();
            File dasar = activity.getExternalFilesDir(null);
            if (dasar == null) dasar = activity.getFilesDir();
            File folder = new File(dasar, "update");
            if (!folder.exists()) folder.mkdirs();
            berkas = new File(folder, namaBerkasAman(info.namaApk));
            InputStream masuk = koneksi.getInputStream();
            try {
                FileOutputStream keluar = new FileOutputStream(berkas);
                try {
                    byte[] bufer = new byte[8192];
                    int dibaca;
                    long terkumpul = 0;
                    int persenTerakhir = -1;
                    while ((dibaca = masuk.read(bufer)) != -1) {
                        keluar.write(bufer, 0, dibaca);
                        terkumpul += dibaca;
                        if (total > 0) {
                            int persen = (int) ((terkumpul * 100) / total);
                            if (persen != persenTerakhir) {
                                persenTerakhir = persen;
                                final int p = persen;
                                utama.post(new Runnable() {
                                    @Override
                                    public void run() {
                                        saatKemajuan.saatKemajuan(p);
                                    }
                                });
                            }
                        }
                    }
                } finally {
                    keluar.close();
                }
            } finally {
                masuk.close();
            }
            if (berkas.length() <= 0) {
                berkas.delete();
                return null;
            }
            return berkas;
        } catch (Exception e) {
            // Unduhan gagal di tengah jalan: hapus berkas separuh
            // supaya tidak terpasang sebagai APK rusak.
            if (berkas != null) berkas.delete();
            return null;
        } finally {
            if (koneksi != null) koneksi.disconnect();
        }
    }

    /** Nama berkas APK tanpa jalur; cadangan bila nama rilis aneh. */
    static String namaBerkasAman(String namaApk) {
        String nama = namaApk == null ? "" : namaApk.trim();
        int garis = Math.max(nama.lastIndexOf('/'), nama.lastIndexOf('\\'));
        if (garis >= 0) nama = nama.substring(garis + 1);
        if (nama.isEmpty() || !nama.toLowerCase(java.util.Locale.US).endsWith(".apk")) {
            return "pembaruan.apk";
        }
        return nama;
    }

    public static void pasang(Activity activity, File berkas) {
        if (Build.VERSION.SDK_INT >= 26 && !activity.getPackageManager().canRequestPackageInstalls()) {
            berkasTertunda = berkas;
            Intent niat = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES);
            niat.setData(Uri.parse("package:" + activity.getPackageName()));
            activity.startActivityForResult(niat, KODE_MINTA_IZIN);
            return;
        }
        bukaPemasang(activity, berkas);
    }

    public static boolean lanjutkanSetelahIzin(Activity activity, int kodeMinta, int kodeHasil) {
        if (kodeMinta != KODE_MINTA_IZIN) return false;
        File berkas = berkasTertunda;
        berkasTertunda = null;
        if (berkas != null && berkas.exists() && (Build.VERSION.SDK_INT < 26 || activity.getPackageManager().canRequestPackageInstalls())) {
            bukaPemasang(activity, berkas);
        }
        return true;
    }

    private static void bukaPemasang(Activity activity, File berkas) {
        Uri uri = FileProvider.getUriForFile(activity, activity.getPackageName() + ".fileprovider", berkas);
        Intent niat = new Intent(Intent.ACTION_VIEW);
        niat.setDataAndType(uri, "application/vnd.android.package-archive");
        niat.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        niat.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK);
        activity.startActivity(niat);
    }
}
