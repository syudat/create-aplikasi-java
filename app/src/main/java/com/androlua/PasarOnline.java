package com.androlua;

import java.io.BufferedOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Map;

/**
 * Pasar proyek ONLINE lewat repo GitHub pilihan pengguna.
 *
 * TIDAK ada server pasar buatan aplikasi: daftar proyek diambil dari
 * repo GitHub yang diisi sendiri oleh pengguna (pemilik/repo, boleh
 * ditambah folder di belakangnya) memakai GitHub Contents API. Repo
 * publik bisa dibaca tanpa token; bila token GitHub pengguna sudah
 * tersimpan (github.cfg, token yang sama untuk bangun online), token
 * itu ikut dikirim supaya batas permintaan (rate limit) lebih tinggi
 * dan repo privat milik pengguna juga bisa dibaca. Token hanya dikirim
 * ke api.github.com (dan ke alamat unduhan resmi GitHub).
 *
 * Berkas .zip di repo itu ditampilkan sebagai proyek pasar. Mengunduh
 * memakai Contents API (isi base64 untuk berkas kecil) atau alamat
 * download_url resmi GitHub untuk berkas besar; pemasangan ke folder
 * proyek dilakukan pemanggil lewat jalur impor ZIP yang sudah ada
 * (ArsipProyek/SinkronCloud), bukan di kelas ini.
 *
 * Murni java.io/java.net (tanpa API Android) supaya logikanya bisa
 * diuji di JRE dengan pengirim HTTP palsu.
 */
public class PasarOnline {

    /** Batas ukuran ZIP pasar yang mau diunduh (200 MB). */
    public static final long MAKS_UKURAN_ZIP = 200L * 1024L * 1024L;

    /** Repo pasar pilihan pengguna: pemilik, nama repo, folder ("" = akar repo). */
    public static class RepoPasar {
        public final String pemilik;
        public final String repo;
        public final String folder;

        public RepoPasar(String pemilik, String repo, String folder) {
            this.pemilik = pemilik;
            this.repo = repo;
            this.folder = folder == null ? "" : folder;
        }

        /** Bentuk tulisannya: "pemilik/repo" atau "pemilik/repo/folder". */
        public String tulisan() {
            return folder.isEmpty() ? pemilik + "/" + repo
                    : pemilik + "/" + repo + "/" + folder;
        }
    }

    /** Satu berkas .zip proyek di repo pasar. */
    public static class ItemOnline {
        public final String nama;
        public final String jalur;
        public final long ukuran;
        public final String sha;
        public final String urlUnduh;

        public ItemOnline(String nama, String jalur, long ukuran, String sha, String urlUnduh) {
            this.nama = nama;
            this.jalur = jalur;
            this.ukuran = ukuran;
            this.sha = sha == null ? "" : sha;
            this.urlUnduh = urlUnduh == null ? "" : urlUnduh;
        }
    }

    /** Hasil mengambil daftar: item bila berhasil, galat bila gagal. */
    public static class HasilDaftar {
        public final List<ItemOnline> item;
        public final String galat;

        public HasilDaftar(List<ItemOnline> item, String galat) {
            this.item = item == null ? new ArrayList<ItemOnline>() : item;
            this.galat = galat;
        }
    }

    // ------------------------------------------------------- masukan repo

    /**
     * Urai masukan repo dari pengguna. Menerima "pemilik/repo",
     * "pemilik/repo/folder", alamat "https://github.com/pemilik/repo"
     * (boleh berakhiran .git). Mengembalikan null bila bentuknya salah.
     */
    public static RepoPasar uraiRepo(String masukan) {
        if (masukan == null) return null;
        String s = masukan.trim();
        if (s.isEmpty()) return null;
        String bawah = s.toLowerCase(Locale.US);
        String[] awalan = {"https://github.com/", "http://github.com/",
                "https://www.github.com/", "http://www.github.com/", "github.com/"};
        for (int i = 0; i < awalan.length; i++) {
            if (bawah.startsWith(awalan[i])) {
                s = s.substring(awalan[i].length());
                break;
            }
        }
        while (s.endsWith("/")) s = s.substring(0, s.length() - 1);
        if (s.toLowerCase(Locale.US).endsWith(".git")) {
            s = s.substring(0, s.length() - 4);
        }
        String[] bagian = s.split("/");
        if (bagian.length < 2) return null;
        String pemilik = bagian[0].trim();
        String repo = bagian[1].trim();
        if (!namaGithubValid(pemilik) || !namaGithubValid(repo)) return null;
        StringBuilder folder = new StringBuilder();
        for (int i = 2; i < bagian.length; i++) {
            String b = bagian[i].trim();
            if (b.isEmpty() || ".".equals(b) || "..".equals(b)) return null;
            if (folder.length() > 0) folder.append('/');
            folder.append(b);
        }
        return new RepoPasar(pemilik, repo, folder.toString());
    }

    private static boolean namaGithubValid(String nama) {
        if (nama == null || nama.isEmpty() || nama.length() > 100) return false;
        if (".".equals(nama) || "..".equals(nama)) return false;
        for (int i = 0; i < nama.length(); i++) {
            char c = nama.charAt(i);
            boolean ok = (c >= 'a' && c <= 'z') || (c >= 'A' && c <= 'Z')
                    || (c >= '0' && c <= '9') || c == '-' || c == '_' || c == '.';
            if (!ok) return false;
        }
        return true;
    }

    // ------------------------------------------------------------ daftar

    /**
     * Ambil daftar berkas .zip dari repo pasar (Contents API).
     * Token boleh kosong/null untuk repo publik.
     */
    public static HasilDaftar daftarZip(String token, String apiDasar, RepoPasar repo,
                                        SinkronCloud.PengirimHttp http) {
        if (repo == null) {
            return new HasilDaftar(null, TeksUI.t("Repo pasar belum diatur."));
        }
        if (http == null) {
            return new HasilDaftar(null, TeksUI.t("Pengirim HTTP tidak ada."));
        }
        String url = urlContents(apiDasar, repo.pemilik, repo.repo, repo.folder);
        try {
            SinkronCloud.Respon r = http.kirim("GET", url,
                    token == null ? "" : token, null);
            if (r.kode == 200) {
                try {
                    return new HasilDaftar(uraiDaftarZip(r.tubuh), null);
                } catch (IllegalArgumentException e) {
                    return new HasilDaftar(null,
                            TeksUI.t("Jawaban GitHub tidak bisa dibaca. Coba lagi nanti."));
                }
            }
            return new HasilDaftar(null, pesanGalatHttp(r.kode, r.tubuh, repo));
        } catch (IOException e) {
            return new HasilDaftar(null, TeksUI.t("Tidak bisa menghubungi GitHub. ")
                    + TeksUI.t("Periksa koneksi internet, lalu coba lagi."));
        }
    }

    /**
     * Urai jawaban Contents API (array isi folder, atau satu objek
     * berkas) menjadi daftar item .zip saja, urut nama.
     */
    public static List<ItemOnline> uraiDaftarZip(String json) {
        List<ItemOnline> hasil = new ArrayList<ItemOnline>();
        Object akar = JsonMini.urai(json);
        List<Object> array = JsonMini.sebagaiArray(akar);
        if (array != null) {
            for (int i = 0; i < array.size(); i++) {
                ItemOnline item = itemDariObjek(JsonMini.sebagaiObjek(array.get(i)));
                if (item != null) hasil.add(item);
            }
        } else {
            ItemOnline item = itemDariObjek(JsonMini.sebagaiObjek(akar));
            if (item != null) hasil.add(item);
        }
        Collections.sort(hasil, new Comparator<ItemOnline>() {
            @Override
            public int compare(ItemOnline a, ItemOnline b) {
                return a.nama.toLowerCase(Locale.US)
                        .compareTo(b.nama.toLowerCase(Locale.US));
            }
        });
        return hasil;
    }

    private static ItemOnline itemDariObjek(Map<String, Object> objek) {
        if (objek == null) return null;
        String tipe = JsonMini.ambilString(objek, "type");
        if (!tipe.isEmpty() && !"file".equals(tipe)) return null;
        String nama = JsonMini.ambilString(objek, "name");
        if (nama.isEmpty() || !nama.toLowerCase(Locale.US).endsWith(".zip")) return null;
        String jalur = JsonMini.ambilString(objek, "path");
        if (jalur.isEmpty()) jalur = nama;
        return new ItemOnline(nama, jalur,
                JsonMini.ambilAngka(objek, "size", 0),
                JsonMini.ambilString(objek, "sha"),
                JsonMini.ambilString(objek, "download_url"));
    }

    // ------------------------------------------------------------ unduh

    /** Unduh satu item pasar ke berkas tujuan. Null bila berhasil, pesan galat bila gagal. */
    public static String unduhZip(String token, String apiDasar, RepoPasar repo,
                                  ItemOnline item, File tujuan,
                                  SinkronCloud.PengirimHttp http) {
        if (repo == null || item == null) return TeksUI.t("Proyek pasar tidak ditentukan.");
        return unduhBerkasRepo(token, apiDasar, repo.pemilik, repo.repo,
                item.jalur, item.urlUnduh, tujuan, http);
    }

    /**
     * Unduh satu berkas dari repo GitHub ke berkas tujuan. Jalur utama
     * Contents API (base64); berkas besar yang isinya tidak dikirim API
     * diunduh lewat download_url resmi GitHub. Dipakai juga sinkronisasi
     * otomatis untuk menarik cadangan (berkas bisa lebih dari 1 MB).
     * Null bila berhasil, pesan galat bila gagal.
     */
    public static String unduhBerkasRepo(String token, String apiDasar, String pemilik,
                                         String repo, String jalur, String urlUnduhCadangan,
                                         File tujuan, SinkronCloud.PengirimHttp http) {
        if (tujuan == null) return TeksUI.t("Tujuan unduhan tidak ditentukan.");
        if (http == null) return TeksUI.t("Pengirim HTTP tidak ada.");
        String tokenAman = token == null ? "" : token;
        String url = urlContents(apiDasar, pemilik, repo, jalur);
        try {
            SinkronCloud.Respon r = http.kirim("GET", url, tokenAman, null);
            if (r.kode == 200) {
                Map<String, Object> objek = null;
                try {
                    objek = JsonMini.sebagaiObjek(JsonMini.urai(r.tubuh));
                } catch (IllegalArgumentException ignored) {
                }
                if (objek != null) {
                    long ukuran = JsonMini.ambilAngka(objek, "size", 0);
                    if (ukuran > MAKS_UKURAN_ZIP) {
                        return TeksUI.t("Berkas terlalu besar untuk diunduh dari aplikasi (")
                                + formatUkuran(ukuran) + ").";
                    }
                    String isi64 = JsonMini.ambilString(objek, "content")
                            .replaceAll("\\s", "");
                    if (!isi64.isEmpty()) {
                        try {
                            byte[] data = Base64.getDecoder().decode(isi64);
                            return tulisBerkas(tujuan, data);
                        } catch (IllegalArgumentException e) {
                            return TeksUI.t("Isi berkas dari GitHub rusak (base64 tidak valid).");
                        }
                    }
                    String urlUnduh = JsonMini.ambilString(objek, "download_url");
                    if (!urlUnduh.isEmpty()) {
                        return unduhBiner(urlUnduh, tokenAman, tujuan);
                    }
                }
                return TeksUI.t("GitHub tidak mengirim isi berkas ini.");
            }
            // API gagal (mis. batas permintaan) tetapi alamat unduhan
            // resmi sudah diketahui dari daftar: coba alamat itu.
            if (r.kode != 401 && urlUnduhCadangan != null && !urlUnduhCadangan.isEmpty()) {
                String galatBiner = unduhBiner(urlUnduhCadangan, tokenAman, tujuan);
                if (galatBiner == null) return null;
            }
            return pesanGalatHttp(r.kode, r.tubuh, new RepoPasar(pemilik, repo, ""));
        } catch (IOException e) {
            return TeksUI.t("Tidak bisa menghubungi GitHub. ")
                    + TeksUI.t("Periksa koneksi internet, lalu coba lagi.");
        }
    }

    /**
     * Unduh biner dari alamat resmi GitHub saja (https, host github.com
     * atau *.githubusercontent.com). Alamat lain ditolak supaya token
     * tidak terkirim ke server asing dan berkas tidak datang dari
     * sumber yang tidak jelas.
     */
    public static String unduhBiner(String url, String token, File tujuan) {
        if (!urlUnduhResmi(url)) {
            return TeksUI.t("Alamat unduhan bukan alamat resmi GitHub, unduhan ditolak.");
        }
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setConnectTimeout(30000);
            c.setReadTimeout(120000);
            c.setRequestProperty("User-Agent", "Create-Aplikasi");
            c.setRequestProperty("Accept", "application/octet-stream");
            if (token != null && !token.isEmpty()) {
                c.setRequestProperty("Authorization", "token " + token);
            }
            int kode = c.getResponseCode();
            if (kode != 200) {
                return pesanGalatHttp(kode, "", null);
            }
            File induk = tujuan.getParentFile();
            if (induk != null) induk.mkdirs();
            InputStream masuk = c.getInputStream();
            OutputStream keluar = new BufferedOutputStream(new FileOutputStream(tujuan));
            try {
                byte[] buf = new byte[16384];
                long total = 0;
                int n;
                while ((n = masuk.read(buf)) > 0) {
                    total += n;
                    if (total > MAKS_UKURAN_ZIP) {
                        keluar.close();
                        masuk.close();
                        tujuan.delete();
                        return TeksUI.t("Berkas terlalu besar untuk diunduh dari aplikasi.");
                    }
                    keluar.write(buf, 0, n);
                }
            } finally {
                try {
                    masuk.close();
                } catch (IOException ignored) {
                }
                try {
                    keluar.close();
                } catch (IOException ignored) {
                }
            }
            if (!tujuan.isFile() || tujuan.length() == 0) {
                tujuan.delete();
                return TeksUI.t("Unduhan kosong dari GitHub.");
            }
            return null;
        } catch (IOException e) {
            if (tujuan != null && tujuan.exists()) tujuan.delete();
            return TeksUI.t("Gagal mengunduh dari GitHub: ") + e.getMessage();
        } finally {
            if (c != null) c.disconnect();
        }
    }

    /** True bila alamat unduhan https di host resmi GitHub. */
    public static boolean urlUnduhResmi(String url) {
        if (url == null || url.isEmpty()) return false;
        try {
            URL u = new URL(url);
            if (!"https".equalsIgnoreCase(u.getProtocol())) return false;
            String host = u.getHost() == null ? "" : u.getHost().toLowerCase(Locale.US);
            return "github.com".equals(host)
                    || "api.github.com".equals(host)
                    || host.endsWith(".githubusercontent.com");
        } catch (Exception e) {
            return false;
        }
    }

    private static String tulisBerkas(File tujuan, byte[] data) {
        try {
            File induk = tujuan.getParentFile();
            if (induk != null) induk.mkdirs();
            FileOutputStream keluar = new FileOutputStream(tujuan);
            try {
                keluar.write(data);
            } finally {
                keluar.close();
            }
            if (!tujuan.isFile() || tujuan.length() == 0) {
                tujuan.delete();
                return TeksUI.t("Unduhan kosong dari GitHub.");
            }
            return null;
        } catch (IOException e) {
            return TeksUI.t("Gagal menyimpan unduhan: ") + e.getMessage();
        }
    }

    // ------------------------------------------------------------ galat

    /** Pesan galat jujur untuk kode HTTP GitHub (termasuk batas permintaan). */
    public static String pesanGalatHttp(int kode, String tubuh, RepoPasar repo) {
        String isi = tubuh == null ? "" : tubuh.toLowerCase(Locale.US);
        if (kode == 429 || (kode == 403 && isi.contains("rate limit"))) {
            return TeksUI.t("Batas permintaan GitHub tercapai (rate limit). ")
                    + TeksUI.t("Tunggu beberapa menit lalu coba lagi. ")
                    + TeksUI.t("Mengisi token di Pengaturan GitHub menaikkan batasnya.");
        }
        if (kode == 401) {
            return TeksUI.t("Token GitHub tidak valid (HTTP 401). Periksa token di Pengaturan GitHub.");
        }
        if (kode == 404) {
            if (repo != null) {
                return TeksUI.t("Repo \"") + repo.tulisan()
                        + TeksUI.t("\" tidak ditemukan di GitHub (HTTP 404). ")
                        + TeksUI.t("Periksa tulisan pemilik/repo; repo privat hanya terbaca bila token GitHub terisi dan punya izin.");
            }
            return TeksUI.t("Berkas tidak ditemukan di GitHub (HTTP 404).");
        }
        if (kode == 403) {
            return TeksUI.t("GitHub menolak permintaan (HTTP 403). ")
                    + TeksUI.t("Mungkin batas permintaan tercapai atau token tidak punya izin.");
        }
        return TeksUI.t("GitHub menjawab HTTP ") + kode + ".";
    }

    /** Ukuran berkas terbaca manusia: "850 B", "12,5 KB", "3,2 MB". */
    public static String formatUkuran(long ukuran) {
        if (ukuran < 1024) return ukuran + " B";
        if (ukuran < 1024L * 1024L) return satuDesimal(ukuran / 1024.0) + " KB";
        return satuDesimal(ukuran / (1024.0 * 1024.0)) + " MB";
    }

    private static String satuDesimal(double v) {
        long bulat = Math.round(v * 10.0);
        return (bulat / 10) + "," + (bulat % 10);
    }

    /** Alamat Contents API dengan tiap potongan jalur di-encode. */
    public static String urlContents(String apiDasar, String pemilik, String repo, String jalur) {
        StringBuilder sb = new StringBuilder(apiDasar);
        sb.append("/repos/").append(encode(pemilik)).append('/').append(encode(repo))
                .append("/contents");
        if (jalur != null && !jalur.isEmpty()) {
            String[] bagian = jalur.split("/");
            for (int i = 0; i < bagian.length; i++) {
                if (!bagian[i].isEmpty()) sb.append('/').append(encode(bagian[i]));
            }
        }
        return sb.toString();
    }

    private static String encode(String s) {
        try {
            return URLEncoder.encode(s == null ? "" : s, "UTF-8").replace("+", "%20");
        } catch (Exception e) {
            return s == null ? "" : s;
        }
    }
}
