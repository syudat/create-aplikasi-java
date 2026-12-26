package com.androlua.update;

import android.content.Context;
import com.androlua.TeksUI;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.BufferedReader;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * Data satu rilis pembaruan dari GitHub Releases.
 *
 * urlUnduh adalah browser_download_url aset APK pada rilis itu
 * (tautan publik, diunduh tanpa Authorization). Boleh kosong bila
 * rilis tidak punya aset APK; layar pembaruan lalu menonaktifkan
 * tombol unduh dan menjelaskan apa adanya.
 */
class InfoPembaruan {
    public final int kodeVersi;
    public final String namaVersi;
    public final String namaApk;
    public final String pesan;
    public final String pemilik;
    public final String repo;
    public final String cabang;
    public final int intervalDetik;
    public final String judulDialog;
    public final String tombolBatal;
    public final String tombolPasang;
    public final String siaran;
    /** browser_download_url aset APK (publik, tanpa token). */
    public final String urlUnduh;
    /** tag_name rilis, misalnya 1.0-kausar-apk-builder-plus. */
    public final String tagRilis;

    public InfoPembaruan(int kodeVersi, String namaVersi, String namaApk, String pesan,
                         String pemilik, String repo, String cabang, int intervalDetik,
                         String judulDialog, String tombolBatal, String tombolPasang,
                         String siaran, String urlUnduh, String tagRilis) {
        this.kodeVersi = kodeVersi;
        this.namaVersi = namaVersi == null ? "" : namaVersi;
        this.namaApk = namaApk == null ? "" : namaApk;
        this.pesan = pesan == null ? "" : pesan;
        this.pemilik = pemilik == null ? "" : pemilik;
        this.repo = repo == null ? "" : repo;
        this.cabang = cabang == null ? "" : cabang;
        this.intervalDetik = intervalDetik;
        this.judulDialog = judulDialog == null ? "" : judulDialog;
        this.tombolBatal = tombolBatal == null ? "" : tombolBatal;
        this.tombolPasang = tombolPasang == null ? "" : tombolPasang;
        this.siaran = siaran == null ? "" : siaran;
        this.urlUnduh = urlUnduh == null ? "" : urlUnduh;
        this.tagRilis = tagRilis == null ? "" : tagRilis;
    }

    public InfoPembaruan(int kodeVersi, String namaVersi, String namaApk, String pesan,
                         String pemilik, String repo, String cabang, int intervalDetik,
                         String judulDialog, String tombolBatal, String tombolPasang, String siaran) {
        this(kodeVersi, namaVersi, namaApk, pesan, pemilik, repo, cabang, intervalDetik,
                judulDialog, tombolBatal, tombolPasang, siaran, "", "");
    }

    public InfoPembaruan(int kodeVersi, String namaVersi, String namaApk, String pesan,
                         String pemilik, String repo, String cabang) {
        this(kodeVersi, namaVersi, namaApk, pesan, pemilik, repo, cabang,
                0, "", "", "", "", "", "");
    }
}

/**
 * Pemeriksa pembaruan lewat GitHub Releases API publik.
 *
 * GET https://api.github.com/repos/syudat/create-aplikasi-java/releases/latest
 * dengan header Accept application/vnd.github+json dan User-Agent,
 * TANPA token dan tanpa Authorization (repo publik). Dari jawaban
 * dibaca tag_name, name, body, dan assets (name +
 * browser_download_url). Versi diambil dari nomor x.y di awal tag
 * (misalnya tag 1.0-kausar-apk-builder-plus berarti versi 1.0) lalu
 * dibandingkan secara numerik dengan versionName terpasang.
 *
 * Keadaan hasil dibedakan dengan jujur: ada pembaruan, sudah
 * terbaru, gagal jaringan/HTTP, batas API GitHub (HTTP 403/429
 * dengan X-RateLimit-Remaining 0 — tidak pernah dilaporkan sebagai
 * "sudah terbaru"), rilis tanpa berkas APK, dan pemeriksaan
 * otomatis yang dilewati karena belum waktunya.
 *
 * Pemeriksaan otomatis latar paling sering tiap 6 jam (waktu
 * pemeriksaan terakhir disimpan di prefs update_otomatis).
 * Pemeriksaan manual dari layar pembaruan selalu jalan.
 *
 * Fungsi urai/banding versi murni Java (tanpa Android) supaya bisa
 * diuji di JVM dengan JSON contoh.
 */
public class PemeriksaPembaruan {

    /** Keadaan hasil pemeriksaan pembaruan. */
    public enum Keadaan {
        ADA_PEMBARUAN,
        SUDAH_TERBARU,
        GAGAL_JARINGAN,
        BATAS_API,
        TANPA_BERKAS_APK,
        BELUM_WAKTUNYA
    }

    /** Hasil pemeriksaan: keadaan + info rilis (bila ada) + rincian galat. */
    public static class HasilPeriksa {
        public final Keadaan keadaan;
        public final InfoPembaruan info;
        /** Rincian galat untuk catatan; tidak memuat token apa pun. */
        public final String galat;

        public HasilPeriksa(Keadaan keadaan, InfoPembaruan info, String galat) {
            this.keadaan = keadaan;
            this.info = info;
            this.galat = galat == null ? "" : galat;
        }
    }

    /** Jarak minimum pemeriksaan otomatis latar: 6 jam. */
    static final long INTERVAL_OTOMATIS_MS = 6L * 60L * 60L * 1000L;

    private static final String PREFS = "update_otomatis";
    private static final String KUNCI_TERAKHIR_OTOMATIS = "terakhir_periksa_otomatis";
    private static final int BATAS_TUBUH_HURUF = 1000000;
    private static final int BATAS_PESAN_HURUF = 4000;

    // ---------------------------------------------------- pemeriksaan

    /**
     * Pemeriksaan manual dari layar pembaruan: selalu menghubungi
     * GitHub, tidak dibatasi jarak 6 jam. Berjalan di utas pemanggil
     * (panggil dari utas latar).
     */
    public static HasilPeriksa periksaManual(Context context) {
        HasilPeriksa hasil = periksaKeGithub(context);
        simpanWaktuPeriksa(context);
        return hasil;
    }

    /**
     * Pemeriksaan otomatis latar: paling sering tiap 6 jam. Bila
     * belum waktunya, mengembalikan BELUM_WAKTUNYA tanpa jaringan.
     * Berjalan di utas pemanggil (panggil dari utas latar).
     */
    public static HasilPeriksa periksaOtomatis(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE);
        long terakhir = prefs.getLong(KUNCI_TERAKHIR_OTOMATIS, 0);
        long sekarang = System.currentTimeMillis();
        if (terakhir > 0 && sekarang >= terakhir
                && sekarang - terakhir < INTERVAL_OTOMATIS_MS) {
            return new HasilPeriksa(Keadaan.BELUM_WAKTUNYA, null, "");
        }
        HasilPeriksa hasil = periksaKeGithub(context);
        simpanWaktuPeriksa(context);
        return hasil;
    }

    /**
     * Cara lama untuk pemanggil lama: pemeriksaan otomatis, info
     * hanya bila benar-benar ada pembaruan yang bisa diunduh.
     */
    public static InfoPembaruan periksa(Context context) {
        HasilPeriksa hasil = periksaOtomatis(context);
        return hasil.keadaan == Keadaan.ADA_PEMBARUAN ? hasil.info : null;
    }

    private static void simpanWaktuPeriksa(Context context) {
        // Dicatat sesudah tiap percobaan (berhasil, gagal jaringan,
        // maupun batas API) supaya pemeriksaan latar tidak
        // menghantam API GitHub berulang-ulang.
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
                .edit()
                .putLong(KUNCI_TERAKHIR_OTOMATIS, System.currentTimeMillis())
                .apply();
    }

    private static HasilPeriksa periksaKeGithub(Context context) {
        HttpURLConnection koneksi = null;
        try {
            URL url = new URL(TokenPembaruan.URL_RILIS_TERBARU);
            koneksi = (HttpURLConnection) url.openConnection();
            koneksi.setRequestMethod("GET");
            koneksi.setRequestProperty("Accept", "application/vnd.github+json");
            koneksi.setRequestProperty("User-Agent",
                    "KausarAPKBuilderPlus/" + namaVersiTerpasang(context) + " (Android)");
            // Tanpa Authorization: repo publik, tanpa token pribadi.
            koneksi.setConnectTimeout(10000);
            koneksi.setReadTimeout(15000);
            koneksi.connect();
            int kode = koneksi.getResponseCode();
            if (apakahBatasApi(kode, koneksi.getHeaderField("X-RateLimit-Remaining"))) {
                return new HasilPeriksa(Keadaan.BATAS_API, null,
                        "HTTP " + kode + ", X-RateLimit-Remaining 0");
            }
            if (kode != HttpURLConnection.HTTP_OK) {
                return new HasilPeriksa(Keadaan.GAGAL_JARINGAN, null, "HTTP " + kode);
            }
            String isi = bacaTubuh(koneksi.getInputStream());
            return uraiRilisJson(isi, namaVersiTerpasang(context));
        } catch (Exception e) {
            String pesan = e.getMessage();
            return new HasilPeriksa(Keadaan.GAGAL_JARINGAN, null,
                    pesan == null ? e.getClass().getSimpleName() : pesan);
        } finally {
            if (koneksi != null) koneksi.disconnect();
        }
    }

    private static String bacaTubuh(InputStream masuk) throws Exception {
        StringBuilder hasil = new StringBuilder();
        BufferedReader pembaca = new BufferedReader(
                new InputStreamReader(masuk, StandardCharsets.UTF_8));
        try {
            char[] bufer = new char[8192];
            int dibaca;
            while ((dibaca = pembaca.read(bufer)) != -1) {
                hasil.append(bufer, 0, dibaca);
                if (hasil.length() > BATAS_TUBUH_HURUF) {
                    hasil.setLength(BATAS_TUBUH_HURUF);
                    break;
                }
            }
        } finally {
            pembaca.close();
        }
        return hasil.toString();
    }

    /** versionName terpasang, misalnya "1.0"; "0" bila tidak terbaca. */
    public static String namaVersiTerpasang(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            if (info.versionName != null && !info.versionName.trim().isEmpty()) {
                return info.versionName.trim();
            }
        } catch (Exception ignored) {
        }
        return "0";
    }

    public static int kodeVersiTerpasang(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager()
                    .getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 33) {
                return (int) info.getLongVersionCode();
            } else {
                return info.versionCode;
            }
        } catch (Exception e) {
            return 0;
        }
    }

    // ------------------------------------------- urai + banding versi
    // Murni Java, diuji di JVM dengan JSON contoh.

    /** True bila jawaban GitHub menandakan batas API tercapai. */
    static boolean apakahBatasApi(int kodeHttp, String sisaBatas) {
        if (kodeHttp != 403 && kodeHttp != 429) return false;
        return sisaBatas != null && "0".equals(sisaBatas.trim());
    }

    /**
     * Mengurai jawaban releases/latest dan membandingkannya dengan
     * versi terpasang. Tidak pernah mengembalikan null.
     */
    static HasilPeriksa uraiRilisJson(String json, String versiTerpasang) {
        if (json == null || json.trim().isEmpty()) {
            return new HasilPeriksa(Keadaan.GAGAL_JARINGAN, null, TeksUI.t("Jawaban GitHub kosong"));
        }
        String tag = ambilStringJson(json, "tag_name", 0);
        if (tag == null || tag.trim().isEmpty()) {
            return new HasilPeriksa(Keadaan.GAGAL_JARINGAN, null,
                    TeksUI.t("tag_name tidak ada di jawaban GitHub"));
        }
        int[] versiRilis = ekstrakVersiDariTag(tag);
        if (versiRilis == null) {
            return new HasilPeriksa(Keadaan.GAGAL_JARINGAN, null,
                    TeksUI.t("Versi tidak terbaca dari tag ") + tag.trim());
        }
        String namaVersi = gabungVersi(versiRilis);
        if (bandingKomponen(versiRilis, ekstrakVersiDariTag(versiTerpasang)) <= 0) {
            return new HasilPeriksa(Keadaan.SUDAH_TERBARU, null, "");
        }
        String judul = ambilStringJson(json, "name", 0);
        String body = ambilStringJson(json, "body", 0);
        String pesan = body == null ? "" : body.trim();
        if (pesan.length() > BATAS_PESAN_HURUF) {
            pesan = pesan.substring(0, BATAS_PESAN_HURUF);
        }
        if (judul != null && !judul.trim().isEmpty()
                && !judul.trim().equals(tag.trim())) {
            pesan = pesan.isEmpty() ? judul.trim() : judul.trim() + "\n\n" + pesan;
        }
        String[] asetApk = cariAsetApk(json);
        String namaApk = asetApk == null ? "" : asetApk[0];
        String urlUnduh = asetApk == null ? "" : asetApk[1];
        InfoPembaruan info = new InfoPembaruan(
                kodeDariVersi(versiRilis), namaVersi, namaApk, pesan,
                TokenPembaruan.PEMILIK, TokenPembaruan.REPO, "", 0,
                "", "", "", "", urlUnduh, tag.trim());
        if (asetApk == null || urlUnduh.isEmpty()) {
            return new HasilPeriksa(Keadaan.TANPA_BERKAS_APK, info,
                    TeksUI.t("Rilis ") + tag.trim() + TeksUI.t(" tidak punya aset .apk"));
        }
        return new HasilPeriksa(Keadaan.ADA_PEMBARUAN, info, "");
    }

    /**
     * Mengambil nomor versi di awal tag: "1.0-kausar-apk-builder-plus"
     * menjadi {1, 0}, "v1.10.2" menjadi {1, 10, 2}. null bila tag
     * tidak diawali nomor versi.
     */
    static int[] ekstrakVersiDariTag(String tag) {
        if (tag == null) return null;
        String t = tag.trim();
        if (t.startsWith("v") || t.startsWith("V")) {
            t = t.substring(1);
        }
        List<Integer> komponen = new ArrayList<Integer>();
        int i = 0;
        while (i < t.length()) {
            int awal = i;
            while (i < t.length() && Character.isDigit(t.charAt(i))) i++;
            if (awal == i) break;
            try {
                komponen.add(Integer.valueOf(t.substring(awal, i)));
            } catch (NumberFormatException e) {
                return null;
            }
            if (i < t.length() && t.charAt(i) == '.'
                    && i + 1 < t.length() && Character.isDigit(t.charAt(i + 1))) {
                i++;
            } else {
                break;
            }
        }
        if (komponen.isEmpty()) return null;
        int[] hasil = new int[komponen.size()];
        for (int j = 0; j < komponen.size(); j++) {
            hasil[j] = komponen.get(j).intValue();
        }
        return hasil;
    }

    /** Banding numerik dua versi teks; negatif/0/positif seperti compareTo. */
    static int bandingVersi(String a, String b) {
        return bandingKomponen(ekstrakVersiDariTag(a), ekstrakVersiDariTag(b));
    }

    /** Banding numerik komponen versi; komponen hilang dianggap 0. */
    static int bandingKomponen(int[] a, int[] b) {
        int[] x = a == null ? new int[]{0} : a;
        int[] y = b == null ? new int[]{0} : b;
        int panjang = Math.max(x.length, y.length);
        for (int i = 0; i < panjang; i++) {
            int nilaiX = i < x.length ? x[i] : 0;
            int nilaiY = i < y.length ? y[i] : 0;
            if (nilaiX != nilaiY) return nilaiX < nilaiY ? -1 : 1;
        }
        return 0;
    }

    private static String gabungVersi(int[] komponen) {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < komponen.length; i++) {
            if (i > 0) sb.append('.');
            sb.append(komponen[i]);
        }
        return sb.toString();
    }

    /** Kode angka kasar dari versi (1.2.3 -> 10203), bukan versionCode. */
    private static int kodeDariVersi(int[] komponen) {
        int mayor = komponen.length > 0 ? komponen[0] : 0;
        int minor = komponen.length > 1 ? komponen[1] : 0;
        int tambal = komponen.length > 2 ? komponen[2] : 0;
        return mayor * 10000 + minor * 100 + tambal;
    }

    /**
     * Mencari aset .apk pertama di daftar assets rilis.
     * Mengembalikan {nama berkas, browser_download_url} atau null.
     */
    private static String[] cariAsetApk(String json) {
        int posAset = json.indexOf("\"assets\"");
        if (posAset < 0) return null;
        int pos = posAset;
        while (true) {
            int posNama = json.indexOf("\"name\"", pos);
            if (posNama < 0) return null;
            String nama = ambilStringJson(json, "name", posNama);
            int posUrl = json.indexOf("\"browser_download_url\"", posNama);
            if (posUrl < 0) return null;
            String url = ambilStringJson(json, "browser_download_url", posUrl);
            if (nama != null && url != null
                    && nama.toLowerCase(Locale.US).endsWith(".apk")) {
                return new String[]{nama, url};
            }
            pos = posUrl + 1;
        }
    }

    /**
     * Mengambil nilai string JSON untuk kunci tertentu, mulai
     * pencarian dari posisi mulaiDari. null bila tidak ada atau
     * nilainya bukan string. Tanda petik di dalam string JSON lain
     * ter-escape di teks mentah, jadi tidak ikut terbaca.
     */
    static String ambilStringJson(String json, String kunci, int mulaiDari) {
        if (json == null || kunci == null) return null;
        String cari = "\"" + kunci + "\"";
        int idx = json.indexOf(cari, Math.max(0, mulaiDari));
        while (idx >= 0) {
            int p = idx + cari.length();
            while (p < json.length() && Character.isWhitespace(json.charAt(p))) p++;
            if (p < json.length() && json.charAt(p) == ':') {
                p++;
                while (p < json.length() && Character.isWhitespace(json.charAt(p))) p++;
                if (p < json.length() && json.charAt(p) == '"') {
                    return bacaStringJson(json, p);
                }
                return null;
            }
            idx = json.indexOf(cari, idx + 1);
        }
        return null;
    }

    /** Membaca isi string JSON mulai tanda petik pembuka (urai escape). */
    private static String bacaStringJson(String json, int awal) {
        StringBuilder b = new StringBuilder();
        for (int i = awal + 1; i < json.length(); i++) {
            char c = json.charAt(i);
            if (c == '\\' && i + 1 < json.length()) {
                char n = json.charAt(i + 1);
                if (n == 'n') b.append('\n');
                else if (n == 'r') b.append('\r');
                else if (n == 't') b.append('\t');
                else if (n == 'b') b.append('\b');
                else if (n == 'f') b.append('\f');
                else if (n == 'u' && i + 5 < json.length()) {
                    try {
                        b.append((char) Integer.parseInt(json.substring(i + 2, i + 6), 16));
                    } catch (NumberFormatException e) {
                        // escape rusak diabaikan
                    }
                    i += 4;
                } else b.append(n);
                i++;
            } else if (c == '"') {
                return b.toString();
            } else {
                b.append(c);
            }
        }
        return b.toString();
    }
}
