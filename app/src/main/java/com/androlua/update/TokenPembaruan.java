package com.androlua.update;

import android.content.Context;

/**
 * Konfigurasi pemeriksaan pembaruan Kausar APK Builder Plus.
 *
 * Pemeriksaan memakai GitHub Releases API publik untuk repo publik
 * syudat/create-aplikasi-java, TANPA token pribadi dan tanpa
 * header Authorization. Karena itu tidak ada lagi token yang
 * ditanam di aplikasi: TOKEN_GITHUB lama yang kosong (yang membuat
 * pemeriksaan selalu mati) sudah dihapus, begitu juga pembuka
 * nilai tersamar untuk tautan repo.
 *
 * Nama kelas dipertahankan supaya pemanggil lama tidak berubah;
 * isinya sekarang hanya alamat repo publik dan status aktif.
 */
public class TokenPembaruan {

    /** Pemilik repo publik di GitHub. */
    public static final String PEMILIK = "syudat";

    /** Nama repo publik di GitHub. */
    public static final String REPO = "create-aplikasi-java";

    /** Alamat API rilis terbaru (publik, tanpa token). */
    public static final String URL_RILIS_TERBARU =
            "https://api.github.com/repos/" + PEMILIK + "/" + REPO + "/releases/latest";

    /**
     * Tidak ada token lagi: pemeriksaan pembaruan berjalan lewat
     * API publik tanpa Authorization. Metode dipertahankan untuk
     * pemanggil lama dan selalu mengembalikan string kosong.
     */
    public static String token(Context context) {
        return "";
    }

    /**
     * True bila pemeriksaan pembaruan bisa jalan. Cara baru tidak
     * butuh token, jadi selalu aktif; keberhasilan pemeriksaan
     * bergantung pada jaringan dan batas API GitHub, yang
     * dilaporkan jujur oleh PemeriksaPembaruan.
     */
    public static boolean aktif(Context context) {
        return true;
    }

    /** Tautan repo publik (teks biasa, bukan rahasia). */
    public static String tautanRepo(Context context) {
        return "https://github.com/" + PEMILIK + "/" + REPO;
    }
}
