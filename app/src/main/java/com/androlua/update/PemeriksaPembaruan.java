package com.androlua.update;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.Build;
import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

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

    public InfoPembaruan(int kodeVersi, String namaVersi, String namaApk, String pesan,
                         String pemilik, String repo, String cabang, int intervalDetik,
                         String judulDialog, String tombolBatal, String tombolPasang, String siaran) {
        this.kodeVersi = kodeVersi;
        this.namaVersi = namaVersi;
        this.namaApk = namaApk;
        this.pesan = pesan;
        this.pemilik = pemilik;
        this.repo = repo;
        this.cabang = cabang;
        this.intervalDetik = intervalDetik;
        this.judulDialog = judulDialog;
        this.tombolBatal = tombolBatal;
        this.tombolPasang = tombolPasang;
        this.siaran = siaran;
    }

    public InfoPembaruan(int kodeVersi, String namaVersi, String namaApk, String pesan,
                         String pemilik, String repo, String cabang) {
        this(kodeVersi, namaVersi, namaApk, pesan, pemilik, repo, cabang,
                0, "Pembaruan Tersedia", "Nanti", "Perbarui", "");
    }
}

public class PemeriksaPembaruan {

    public static InfoPembaruan periksa(Context context) {
        String token = TokenPembaruan.token(context);
        String tautan = TokenPembaruan.tautanRepo(context);
        if (token.isEmpty() || tautan.isEmpty()) return null;
        String bersih = tautan.trim();
        while (bersih.endsWith("/")) {
            bersih = bersih.substring(0, bersih.length() - 1);
        }
        if (bersih.endsWith(".git")) {
            bersih = bersih.substring(0, bersih.length() - 4);
        }
        String[] bagian = bersih.split("/");
        if (bagian.length < 2) return null;
        String pemilik = bagian[bagian.length - 2];
        String repo = bagian[bagian.length - 1];
        if (pemilik.isEmpty() || repo.isEmpty() || pemilik.contains(".")) return null;
        SharedPreferences prefs = context.getSharedPreferences("update_otomatis", Context.MODE_PRIVATE);
        int intervalTersimpan = prefs.getInt("interval_detik", 0);
        long terakhirPeriksa = prefs.getLong("terakhir_periksa", 0);
        if (intervalTersimpan > 0 && terakhirPeriksa > 0 && System.currentTimeMillis() - terakhirPeriksa < intervalTersimpan * 1000L) return null;
        String[] cabangDaftar = new String[]{"main", "master"};
        for (String cabang : cabangDaftar) {
            String isi = ambilTeks("https://raw.githubusercontent.com/" + pemilik + "/" + repo + "/" + cabang + "/recovery.txt", token);
            if (isi == null) continue;
            List<String> baris = barisBersih(isi);
            if (baris.size() < 3) return null;
            Integer kode = parseIntAtauNull(baris.get(0));
            if (kode == null) return null;
            int interval = 0;
            if (baris.size() >= 4) {
                Integer nilaiInterval = parseIntAtauNull(baris.get(3));
                interval = nilaiInterval == null ? 0 : nilaiInterval.intValue();
            }
            prefs.edit().putInt("interval_detik", interval).putLong("terakhir_periksa", System.currentTimeMillis()).apply();
            String siaran = ambilTeks("https://raw.githubusercontent.com/" + pemilik + "/" + repo + "/" + cabang + "/cache.txt", token);
            siaran = siaran == null ? "" : siaran.trim();
            if (kode.intValue() <= kodeVersiTerpasang(context)) {
                if (siaran.isEmpty()) return null;
                return new InfoPembaruan(kode.intValue(), baris.get(1), baris.get(2), "", pemilik, repo, cabang, interval, "Pembaruan Tersedia", "Nanti", "Perbarui", siaran);
            }
            String pesan = ambilTeks("https://raw.githubusercontent.com/" + pemilik + "/" + repo + "/" + cabang + "/notes.txt", token);
            if (pesan == null) pesan = "";
            String dialog = ambilTeks("https://raw.githubusercontent.com/" + pemilik + "/" + repo + "/" + cabang + "/layout.txt", token);
            List<String> barisDialog = dialog == null ? new ArrayList<String>() : barisBersih(dialog);
            String judul = barisDialog.size() >= 1 ? barisDialog.get(0) : "Pembaruan Tersedia";
            String batal = barisDialog.size() >= 2 ? barisDialog.get(1) : "Nanti";
            String pasang = barisDialog.size() >= 3 ? barisDialog.get(2) : "Perbarui";
            return new InfoPembaruan(kode.intValue(), baris.get(1), baris.get(2), pesan, pemilik, repo, cabang, interval, judul, batal, pasang, siaran);
        }
        for (String cabang : cabangDaftar) {
            String siaran = ambilTeks("https://raw.githubusercontent.com/" + pemilik + "/" + repo + "/" + cabang + "/cache.txt", token);
            if (siaran == null) continue;
            siaran = siaran.trim();
            if (siaran.isEmpty()) continue;
            return new InfoPembaruan(0, "", "", "", pemilik, repo, cabang, 0, "Pembaruan Tersedia", "Nanti", "Perbarui", siaran);
        }
        return null;
    }

    private static String ambilTeks(String alamat, String token) {
        HttpURLConnection koneksi = null;
        try {
            URL url = new URL(alamat);
            koneksi = (HttpURLConnection) url.openConnection();
            koneksi.setRequestMethod("GET");
            koneksi.setRequestProperty("Authorization", "token " + token);
            koneksi.setRequestProperty("User-Agent", "UpdateOtomatis");
            koneksi.setConnectTimeout(10000);
            koneksi.setReadTimeout(15000);
            koneksi.connect();
            if (koneksi.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            StringBuilder hasil = new StringBuilder();
            BufferedReader pembaca = new BufferedReader(new InputStreamReader(koneksi.getInputStream(), StandardCharsets.UTF_8));
            try {
                String baris = pembaca.readLine();
                while (baris != null) {
                    hasil.append(baris).append('\n');
                    baris = pembaca.readLine();
                }
            } finally {
                pembaca.close();
            }
            return hasil.toString();
        } catch (Exception e) {
            return null;
        } finally {
            if (koneksi != null) koneksi.disconnect();
        }
    }

    public static int kodeVersiTerpasang(Context context) {
        try {
            android.content.pm.PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
            if (Build.VERSION.SDK_INT >= 33) {
                return (int) info.getLongVersionCode();
            } else {
                return info.versionCode;
            }
        } catch (Exception e) {
            return 0;
        }
    }

    private static List<String> barisBersih(String isi) {
        List<String> hasil = new ArrayList<String>();
        String[] mentah = isi.split("\n");
        for (String baris : mentah) {
            String bersih = baris.trim();
            if (!bersih.isEmpty()) hasil.add(bersih);
        }
        return hasil;
    }

    private static Integer parseIntAtauNull(String teks) {
        try {
            return Integer.valueOf(teks.trim());
        } catch (Exception e) {
            return null;
        }
    }
}
