package com.androlua;

import java.io.BufferedInputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Base64;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/**
 * Sinkronisasi cloud OTOMATIS dua arah lewat repo GitHub milik pengguna
 * sendiri (repo privat cadangan yang sama seperti cadangan manual:
 * SinkronCloud.REPO_CADANGAN, folder "cadangan"). Tidak ada server
 * baru; token yang dipakai token GitHub pengguna yang sudah tersimpan
 * untuk bangun online (github.cfg).
 *
 * Cara kerja:
 * - Tiap proyek dicadangkan sebagai berkas tetap "cadangan/&lt;Nama&gt;.zip"
 *   (cadangan manual bertanggal tetap terpisah, tidak disentuh).
 * - Berkas "cadangan/sinkron-manifest.json" di repo mencatat per proyek:
 *   hash SHA-256 isi proyek, waktu ubah terakhir isi proyek, nama berkas.
 * - Perangkat ini mengingat hash terakhir yang berhasil disinkronkan
 *   per proyek (penanda di Keadaan). Dari tiga hash — lokal, repo,
 *   penanda — diputuskan: sama, unggah (hanya lokal berubah), unduh
 *   (hanya repo berubah), atau konflik (dua-duanya berubah).
 * - KONFLIK TIDAK PERNAH ditimpa diam-diam: proyek lokal dibiarkan,
 *   pengguna diberi tahu, dan ia bisa menarik salinan repo lewat tombol
 *   manual "Unduh dari GitHub" (hasilnya folder "Nama 2", aman).
 * - Unduhan diverifikasi: ZIP diekstrak ke folder sementara dan hash
 *   hasilnya harus sama dengan hash di manifest sebelum folder proyek
 *   lokal diganti; bila tidak sama, proyek lokal tidak disentuh.
 * - Penanda unggahan hanya disimpan sesudah manifest berhasil
 *   diunggah, supaya kegagalan di tengah tidak membuat versi lama di
 *   repo menimpa versi baru lokal pada sinkron berikutnya.
 *
 * Hash isi proyek mengikuti pengecualian EksporProyek persis (folder
 * bin/ tingkat atas dan berkas *.zip tidak ikut), jadi hash folder
 * lokal sama dengan hash hasil ekstraksi ZIP cadangannya.
 *
 * Murni java.io/java.security (tanpa API Android) supaya bisa diuji di
 * JRE dengan pengirim HTTP palsu. Perekat Android (SharedPreferences,
 * alarm, pemicu) ada di SinkronOtomatisAndroid.
 */
public class SinkronOtomatis {

    /** Nama berkas manifest sinkron di folder cadangan repo. */
    public static final String BERKAS_MANIFEST = "sinkron-manifest.json";

    // Kunci keadaan (disimpan perekat Android di SharedPreferences).
    public static final String KUNCI_TERAKHIR_WAKTU = "sinkron_terakhir_waktu";
    public static final String KUNCI_TERAKHIR_BERHASIL = "sinkron_terakhir_berhasil";
    public static final String KUNCI_TERAKHIR_PESAN = "sinkron_terakhir_pesan";
    public static final String AWALAN_PENANDA = "sinkron_penanda_";

    /** Penyimpan keadaan sederhana (SharedPreferences di Android). */
    public interface Keadaan {
        String baca(String kunci);
        void tulis(String kunci, String nilai);
    }

    /** Keputusan sinkron untuk satu proyek. */
    public enum Keputusan {
        SAMA, UNGGAH, UNDUH, KONFLIK, LEWATI
    }

    /** Satu entri manifest: hash isi, waktu ubah isi, nama berkas ZIP di repo. */
    public static class Entri {
        public String hash;
        public long waktu;
        public String berkas;

        public Entri(String hash, long waktu, String berkas) {
            this.hash = hash == null ? "" : hash;
            this.waktu = waktu;
            this.berkas = berkas == null ? "" : berkas;
        }
    }

    /** Hasil satu putaran sinkron. */
    public static class Hasil {
        public boolean berhasil;
        public String ringkasan = "";
        public int diunggah;
        public int diunduh;
        public int sama;
        public int konflik;
        public int gagal;
        public final List<String> rincian = new ArrayList<String>();
    }

    // ------------------------------------------------------- keputusan

    /**
     * Keputusan murni dari keadaan lokal, repo, dan penanda sinkron
     * terakhir di perangkat ini. Hash kosong = tidak ada / tidak tahu.
     *
     * Aturan aman: bila dua sisi sama-sama berubah sejak penanda (atau
     * belum ada penanda dan isi berbeda), hasilnya KONFLIK — waktu
     * ubah hanya dipakai untuk penjelasan, tidak untuk menimpa diam-diam,
     * karena jam antarperangkat bisa berbeda.
     */
    public static Keputusan putuskan(boolean adaLokal, String hashLokal,
                                     boolean adaRepo, String hashRepo,
                                     String hashPenanda) {
        String lokal = hashLokal == null ? "" : hashLokal;
        String repo = hashRepo == null ? "" : hashRepo;
        String penanda = hashPenanda == null ? "" : hashPenanda;
        if (!adaLokal && !adaRepo) return Keputusan.LEWATI;
        if (adaLokal && !adaRepo) return Keputusan.UNGGAH;
        if (!adaLokal && adaRepo) return Keputusan.UNDUH;
        if (!lokal.isEmpty() && lokal.equals(repo)) return Keputusan.SAMA;
        boolean lokalBerubah = penanda.isEmpty() || !lokal.equals(penanda);
        boolean repoBerubah = penanda.isEmpty() || !repo.equals(penanda);
        if (lokalBerubah && !repoBerubah) return Keputusan.UNGGAH;
        if (repoBerubah && !lokalBerubah) return Keputusan.UNDUH;
        return Keputusan.KONFLIK;
    }

    // ------------------------------------------------------- hash proyek

    /**
     * Hash SHA-256 isi proyek (hex kecil), atau null bila ada berkas
     * yang tidak bisa dibaca. Urutan berkas abjad jalur relatif;
     * pengecualian sama seperti EksporProyek.
     */
    public static String hashProyek(File dirProyek) {
        if (dirProyek == null || !dirProyek.isDirectory()) return null;
        List<File> berkas = new ArrayList<File>();
        kumpulkan(dirProyek, dirProyek, berkas);
        Collections.sort(berkas, new java.util.Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return a.getPath().compareTo(b.getPath());
            }
        });
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-256");
            byte[] buf = new byte[16384];
            for (int i = 0; i < berkas.size(); i++) {
                File f = berkas.get(i);
                String relatif = jalurRelatif(dirProyek, f);
                md.update(relatif.getBytes("UTF-8"));
                md.update((byte) 0);
                md.update(String.valueOf(f.length()).getBytes("UTF-8"));
                md.update((byte) 0);
                BufferedInputStream masuk = new BufferedInputStream(new FileInputStream(f));
                try {
                    int n;
                    while ((n = masuk.read(buf)) > 0) md.update(buf, 0, n);
                } finally {
                    masuk.close();
                }
                md.update((byte) 0);
            }
            byte[] hasil = md.digest();
            StringBuilder sb = new StringBuilder();
            for (int i = 0; i < hasil.length; i++) {
                sb.append(String.format(Locale.US, "%02x", hasil[i] & 0xff));
            }
            return sb.toString();
        } catch (Exception e) {
            return null;
        }
    }

    /** Waktu ubah terakhir isi proyek (ms), pengecualian sama seperti hash. */
    public static long waktuProyek(File dirProyek) {
        if (dirProyek == null || !dirProyek.isDirectory()) return 0;
        List<File> berkas = new ArrayList<File>();
        kumpulkan(dirProyek, dirProyek, berkas);
        long maks = 0;
        for (int i = 0; i < berkas.size(); i++) {
            long t = berkas.get(i).lastModified();
            if (t > maks) maks = t;
        }
        return maks;
    }

    /** Nama folder proyek lokal (berisi init.lua), urut abjad. */
    public static List<String> daftarProyekLokal(File dirRoot) {
        List<String> hasil = new ArrayList<String>();
        if (dirRoot == null || !dirRoot.isDirectory()) return hasil;
        File[] anak = dirRoot.listFiles();
        if (anak == null) return hasil;
        for (int i = 0; i < anak.length; i++) {
            if (anak[i].isDirectory() && new File(anak[i], "init.lua").isFile()) {
                hasil.add(anak[i].getName());
            }
        }
        Collections.sort(hasil, String.CASE_INSENSITIVE_ORDER);
        return hasil;
    }

    private static void kumpulkan(File akar, File dir, List<File> keluar) {
        File[] anak = dir.listFiles();
        if (anak == null) return;
        for (int i = 0; i < anak.length; i++) {
            File a = anak[i];
            if (a.isDirectory()) {
                // Folder bin/ tingkat atas proyek = hasil build, tidak ikut.
                if (dir.equals(akar) && "bin".equals(a.getName())) continue;
                kumpulkan(akar, a, keluar);
            } else if (a.isFile() && !a.getName().endsWith(".zip")) {
                keluar.add(a);
            }
        }
    }

    private static String jalurRelatif(File akar, File f) {
        String jalurAkar = akar.getAbsolutePath();
        String jalur = f.getAbsolutePath();
        if (jalur.startsWith(jalurAkar)) {
            jalur = jalur.substring(jalurAkar.length());
        }
        return jalur.replace(File.separatorChar, '/');
    }

    // ------------------------------------------------------- manifest

    /** Manifest menjadi JSON (urutan nama abjad, bentuk tetap). */
    public static String buatManifestJson(Map<String, Entri> manifest) {
        StringBuilder sb = new StringBuilder();
        sb.append("{\"versi\":1,\"proyek\":{");
        Map<String, Entri> urut = new TreeMap<String, Entri>(manifest);
        boolean pertama = true;
        for (Map.Entry<String, Entri> e : urut.entrySet()) {
            if (!pertama) sb.append(',');
            pertama = false;
            Entri entri = e.getValue();
            sb.append(SinkronCloud.jsonKutip(e.getKey())).append(":{");
            sb.append("\"hash\":").append(SinkronCloud.jsonKutip(entri.hash));
            sb.append(",\"waktu\":").append(entri.waktu);
            sb.append(",\"berkas\":").append(SinkronCloud.jsonKutip(entri.berkas));
            sb.append('}');
        }
        sb.append("}}");
        return sb.toString();
    }

    /**
     * Urai manifest JSON. Mengembalikan null bila JSON rusak — pemanggil
     * harus berhenti, bukan menganggap manifest kosong (itu bisa
     * menimpa cadangan perangkat lain).
     */
    public static Map<String, Entri> uraiManifest(String json) {
        try {
            Map<String, Object> akar = JsonMini.sebagaiObjek(JsonMini.urai(json));
            if (akar == null) return null;
            Map<String, Object> proyek = JsonMini.sebagaiObjek(akar.get("proyek"));
            Map<String, Entri> hasil = new LinkedHashMap<String, Entri>();
            if (proyek == null) return hasil;
            for (Map.Entry<String, Object> e : proyek.entrySet()) {
                Map<String, Object> isi = JsonMini.sebagaiObjek(e.getValue());
                if (isi == null) continue;
                hasil.put(e.getKey(), new Entri(
                        JsonMini.ambilString(isi, "hash"),
                        JsonMini.ambilAngka(isi, "waktu", 0),
                        JsonMini.ambilString(isi, "berkas")));
            }
            return hasil;
        } catch (IllegalArgumentException e) {
            return null;
        }
    }

    // ------------------------------------------------------- mesin sinkron

    /**
     * Satu putaran sinkron otomatis. Berjalan sinkron di thread
     * pemanggil (pemanggil wajib memakai thread latar). Keadaan
     * terakhir (waktu/berhasil/pesan) selalu dicatat di akhir, juga
     * saat gagal, supaya layar bisa menampilkan alasan yang jujur.
     */
    public static Hasil jalankan(String token, String apiDasar,
                                 SinkronCloud.PengirimHttp http,
                                 File dirRoot, File dirSementara,
                                 Keadaan keadaan, long sekarangMs) {
        Hasil hasil = new Hasil();
        try {
            jalankanDalam(token, apiDasar, http, dirRoot, dirSementara, keadaan, hasil);
        } catch (Exception e) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Sinkron otomatis gagal: ") + e.getMessage();
        }
        if (keadaan != null) {
            keadaan.tulis(KUNCI_TERAKHIR_WAKTU, String.valueOf(sekarangMs));
            keadaan.tulis(KUNCI_TERAKHIR_BERHASIL, hasil.berhasil ? "1" : "0");
            keadaan.tulis(KUNCI_TERAKHIR_PESAN, hasil.ringkasan);
        }
        return hasil;
    }

    private static void jalankanDalam(String token, String apiDasar,
                                      SinkronCloud.PengirimHttp http,
                                      File dirRoot, File dirSementara,
                                      Keadaan keadaan, Hasil hasil) {
        if (token == null || token.isEmpty()) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Token GitHub belum diisi, sinkron otomatis tidak jalan. ")
                    + TeksUI.t("Isi token di Pengaturan GitHub.");
            return;
        }
        if (http == null || dirRoot == null || dirSementara == null || keadaan == null) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Sinkron otomatis tidak bisa jalan: pengaturan dalam aplikasi belum lengkap.");
            return;
        }
        dirRoot.mkdirs();
        dirSementara.mkdirs();

        // Pemilik repo dari token; galat dibedakan (token/jaringan/batas).
        String pemilik;
        try {
            SinkronCloud.Respon r = http.kirim("GET", apiDasar + "/user", token, null);
            if (r.kode != 200) {
                hasil.berhasil = false;
                hasil.ringkasan = PasarOnline.pesanGalatHttp(r.kode, r.tubuh, null);
                return;
            }
            pemilik = SinkronCloud.ambilString(r.tubuh, "login");
        } catch (IOException e) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Tidak bisa menghubungi GitHub. ")
                    + TeksUI.t("Periksa koneksi internet, lalu coba lagi.");
            return;
        }
        if (pemilik.isEmpty()) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Gagal membaca akun GitHub. Periksa token di Pengaturan GitHub.");
            return;
        }

        // Manifest di repo (404 = belum pernah sinkron, mulai kosong).
        Map<String, Entri> manifest;
        String jalurManifest = SinkronCloud.JALUR_CLOUD + "/" + BERKAS_MANIFEST;
        try {
            SinkronCloud.Respon r = http.kirim("GET",
                    PasarOnline.urlContents(apiDasar, pemilik,
                            SinkronCloud.REPO_CADANGAN, jalurManifest),
                    token, null);
            if (r.kode == 404) {
                manifest = new LinkedHashMap<String, Entri>();
            } else if (r.kode == 200) {
                String isi64 = SinkronCloud.ambilString(r.tubuh, "content")
                        .replaceAll("\\s", "");
                if (isi64.isEmpty()) {
                    hasil.berhasil = false;
                    hasil.ringkasan = TeksUI.t("Manifest sinkron di repo tidak bisa dibaca isinya. Sinkron dihentikan supaya tidak menimpa cadangan.");
                    return;
                }
                String json = new String(Base64.getDecoder().decode(isi64), "UTF-8");
                manifest = uraiManifest(json);
                if (manifest == null) {
                    hasil.berhasil = false;
                    hasil.ringkasan = TeksUI.t("Manifest sinkron di repo rusak. Sinkron dihentikan supaya tidak menimpa cadangan.");
                    return;
                }
            } else {
                hasil.berhasil = false;
                hasil.ringkasan = PasarOnline.pesanGalatHttp(r.kode, r.tubuh,
                        new PasarOnline.RepoPasar(pemilik, SinkronCloud.REPO_CADANGAN, ""));
                return;
            }
        } catch (IOException e) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Tidak bisa menghubungi GitHub. ")
                    + TeksUI.t("Periksa koneksi internet, lalu coba lagi.");
            return;
        } catch (Exception e) {
            hasil.berhasil = false;
            hasil.ringkasan = TeksUI.t("Manifest sinkron di repo tidak bisa dibaca: ")
                    + e.getMessage();
            return;
        }

        List<String> lokal = daftarProyekLokal(dirRoot);
        java.util.TreeSet<String> semuaNama = new java.util.TreeSet<String>(
                String.CASE_INSENSITIVE_ORDER);
        semuaNama.addAll(lokal);
        semuaNama.addAll(manifest.keySet());

        boolean manifestBerubah = false;
        Map<String, String> penandaUnggahan = new LinkedHashMap<String, String>();

        for (String nama : semuaNama) {
            if (!ArsipProyek.namaProyekValid(nama)) {
                hasil.gagal++;
                hasil.rincian.add(nama + ": " + TeksUI.t("nama proyek tidak valid, dilewati."));
                continue;
            }
            File dirProyek = new File(dirRoot, nama);
            boolean adaLokal = dirProyek.isDirectory()
                    && new File(dirProyek, "init.lua").isFile();
            Entri entriRepo = manifest.get(nama);
            boolean adaRepo = entriRepo != null && !entriRepo.berkas.isEmpty();
            String hashLokal = adaLokal ? hashProyek(dirProyek) : "";
            if (adaLokal && hashLokal == null) {
                hasil.gagal++;
                hasil.rincian.add(nama + ": "
                        + TeksUI.t("isi proyek tidak bisa dibaca, dilewati."));
                continue;
            }
            String penanda = keadaan.baca(AWALAN_PENANDA + nama);
            Keputusan keputusan = putuskan(adaLokal, hashLokal, adaRepo,
                    adaRepo ? entriRepo.hash : "", penanda);

            if (keputusan == Keputusan.SAMA) {
                hasil.sama++;
                keadaan.tulis(AWALAN_PENANDA + nama, hashLokal);
            } else if (keputusan == Keputusan.UNGGAH) {
                String galat = unggahProyek(token, apiDasar, http, pemilik,
                        dirRoot, nama);
                if (galat == null) {
                    hasil.diunggah++;
                    manifest.put(nama, new Entri(hashLokal, waktuProyek(dirProyek),
                            nama + ".zip"));
                    manifestBerubah = true;
                    penandaUnggahan.put(nama, hashLokal);
                    hasil.rincian.add(nama + ": " + TeksUI.t("diunggah ke GitHub."));
                } else {
                    hasil.gagal++;
                    hasil.rincian.add(nama + ": " + galat);
                }
            } else if (keputusan == Keputusan.UNDUH) {
                String galat = unduhProyek(token, apiDasar, http, pemilik,
                        dirRoot, dirSementara, nama, entriRepo);
                if (galat == null) {
                    hasil.diunduh++;
                    keadaan.tulis(AWALAN_PENANDA + nama, entriRepo.hash);
                    hasil.rincian.add(nama + ": " + TeksUI.t("diunduh dari GitHub."));
                } else {
                    hasil.gagal++;
                    hasil.rincian.add(nama + ": " + galat);
                }
            } else if (keputusan == Keputusan.KONFLIK) {
                hasil.konflik++;
                hasil.rincian.add(nama + ": " + TeksUI.t("berubah di HP ini dan di GitHub sejak sinkron terakhir, jadi tidak ditimpa. ")
                        + TeksUI.t("Salinan GitHub bisa ditarik lewat tombol Unduh dari GitHub (hasilnya folder baru), lalu bandingkan sendiri."));
            }
        }

        // Manifest diunggah terakhir; penanda unggahan baru disimpan
        // sesudahnya berhasil (lihat catatan kelas).
        if (manifestBerubah) {
            String galatManifest = unggahManifest(token, apiDasar, http, pemilik,
                    dirSementara, manifest);
            if (galatManifest == null) {
                for (Map.Entry<String, String> e : penandaUnggahan.entrySet()) {
                    keadaan.tulis(AWALAN_PENANDA + e.getKey(), e.getValue());
                }
            } else {
                hasil.gagal++;
                hasil.rincian.add(TeksUI.t("Manifest sinkron gagal diunggah: ")
                        + galatManifest + " "
                        + TeksUI.t("Proyek yang terunggah akan diunggah ulang pada sinkron berikutnya."));
            }
        }

        hasil.berhasil = hasil.gagal == 0 && hasil.konflik == 0;
        hasil.ringkasan = buatRingkasan(hasil);
    }

    private static String buatRingkasan(Hasil hasil) {
        StringBuilder sb = new StringBuilder();
        if (hasil.berhasil) {
            sb.append(TeksUI.t("Sinkron otomatis berhasil. "));
        } else if (hasil.diunggah + hasil.diunduh + hasil.sama > 0) {
            sb.append(TeksUI.t("Sinkron otomatis selesai sebagian. "));
        } else {
            sb.append(TeksUI.t("Sinkron otomatis belum berhasil. "));
        }
        sb.append(TeksUI.t("Diunggah: ")).append(hasil.diunggah)
                .append(TeksUI.t(", diunduh: ")).append(hasil.diunduh)
                .append(TeksUI.t(", sudah sama: ")).append(hasil.sama)
                .append(TeksUI.t(", konflik: ")).append(hasil.konflik)
                .append(TeksUI.t(", gagal: ")).append(hasil.gagal).append('.');
        for (int i = 0; i < hasil.rincian.size(); i++) {
            sb.append(' ').append(hasil.rincian.get(i));
        }
        return sb.toString();
    }

    /** Unggah ZIP satu proyek ke cadangan/<Nama>.zip. Null bila berhasil. */
    private static String unggahProyek(String token, String apiDasar,
                                       SinkronCloud.PengirimHttp http, String pemilik,
                                       File dirRoot, String nama) {
        File zipHasil = new File(dirRoot, nama + ".zip");
        File zipLama = null;
        if (zipHasil.exists()) {
            // EksporProyek menulis ke <Nama>.zip; berkas ekspor lama
            // pengguna jangan sampai tertimpa lalu terhapus.
            zipLama = new File(dirRoot, nama + ".zip.sinkron-sementara");
            if (!zipHasil.renameTo(zipLama)) zipLama = null;
        }
        try {
            String jalurZip = EksporProyek.ekspor(new File(dirRoot, nama).getAbsolutePath());
            if (jalurZip == null || jalurZip.isEmpty()) {
                return TeksUI.t("gagal membuat ZIP proyek. Periksa izin penyimpanan.");
            }
            File zip = new File(jalurZip);
            try {
                return SinkronCloud.unggah(token, apiDasar, pemilik,
                        SinkronCloud.REPO_CADANGAN,
                        SinkronCloud.JALUR_CLOUD + "/" + nama + ".zip",
                        zip, TeksUI.t("Sinkron otomatis proyek ") + nama, http);
            } finally {
                zip.delete();
            }
        } finally {
            if (zipLama != null && zipLama.exists() && !zipHasil.exists()) {
                zipLama.renameTo(zipHasil);
            }
        }
    }

    /**
     * Tarik satu proyek dari repo: unduh ZIP, ekstrak ke folder
     * sementara, verifikasi hash, baru ganti folder lokal (dengan
     * jalan kembali bila penggantian gagal di tengah).
     */
    private static String unduhProyek(String token, String apiDasar,
                                      SinkronCloud.PengirimHttp http, String pemilik,
                                      File dirRoot, File dirSementara,
                                      String nama, Entri entriRepo) {
        if (entriRepo.berkas.indexOf('/') >= 0
                || entriRepo.berkas.indexOf('\\') >= 0
                || !entriRepo.berkas.toLowerCase(Locale.US).endsWith(".zip")) {
            return TeksUI.t("nama berkas cadangan di manifest tidak valid, unduhan dibatalkan.");
        }
        long stempel = System.currentTimeMillis();
        File zip = new File(dirSementara, "sinkron-unduh-" + stempel + ".zip");
        File masuk = new File(dirSementara, "sinkron-masuk-" + stempel);
        File lama = new File(dirSementara, "sinkron-lama-" + stempel);
        try {
            String galat = PasarOnline.unduhBerkasRepo(token, apiDasar, pemilik,
                    SinkronCloud.REPO_CADANGAN,
                    SinkronCloud.JALUR_CLOUD + "/" + entriRepo.berkas,
                    "", zip, http);
            if (galat != null) return galat;
            String galatEkstrak = ArsipProyek.ekstrakZip(zip, masuk);
            if (galatEkstrak != null) return galatEkstrak;
            if (!entriRepo.hash.isEmpty()) {
                String hashMasuk = hashProyek(masuk);
                if (hashMasuk == null || !hashMasuk.equals(entriRepo.hash)) {
                    return TeksUI.t("isi unduhan tidak cocok dengan manifest, proyek lokal tidak diubah.");
                }
            }
            File tujuan = new File(dirRoot, nama);
            boolean adaLama = tujuan.exists();
            if (adaLama && !tujuan.renameTo(lama)) {
                return TeksUI.t("folder proyek lama tidak bisa dipindahkan, unduhan dibatalkan.");
            }
            if (!masuk.renameTo(tujuan)) {
                if (adaLama) lama.renameTo(tujuan);
                return TeksUI.t("hasil unduhan tidak bisa dipasang, proyek lama dikembalikan.");
            }
            if (adaLama) ArsipProyek.hapusRekursif(lama);
            return null;
        } finally {
            if (zip.exists()) zip.delete();
            if (masuk.exists()) ArsipProyek.hapusRekursif(masuk);
        }
    }

    private static String unggahManifest(String token, String apiDasar,
                                         SinkronCloud.PengirimHttp http, String pemilik,
                                         File dirSementara,
                                         Map<String, Entri> manifest) {
        File berkas = new File(dirSementara, BERKAS_MANIFEST);
        try {
            FileOutputStream keluar = new FileOutputStream(berkas);
            try {
                keluar.write(buatManifestJson(manifest).getBytes("UTF-8"));
            } finally {
                keluar.close();
            }
            return SinkronCloud.unggah(token, apiDasar, pemilik,
                    SinkronCloud.REPO_CADANGAN,
                    SinkronCloud.JALUR_CLOUD + "/" + BERKAS_MANIFEST,
                    berkas, TeksUI.t("Manifest sinkron otomatis"), http);
        } catch (IOException e) {
            return TeksUI.t("gagal menulis manifest: ") + e.getMessage();
        } finally {
            if (berkas.exists()) berkas.delete();
        }
    }

    /**
     * Periksa token + repo cadangan benar-benar ada, sebelum fitur
     * diaktifkan. Null bila siap, pesan alasan bila belum.
     */
    public static String verifikasiSiap(String token, String apiDasar,
                                        SinkronCloud.PengirimHttp http) {
        if (token == null || token.isEmpty()) {
            return TeksUI.t("Token GitHub belum diisi. Isi dulu token di Pengaturan GitHub, baru aktifkan sinkron otomatis.");
        }
        if (http == null) return TeksUI.t("Pengirim HTTP tidak ada.");
        try {
            SinkronCloud.Respon r = http.kirim("GET", apiDasar + "/user", token, null);
            if (r.kode != 200) return PasarOnline.pesanGalatHttp(r.kode, r.tubuh, null);
            String pemilik = SinkronCloud.ambilString(r.tubuh, "login");
            if (pemilik.isEmpty()) {
                return TeksUI.t("Gagal membaca akun GitHub. Periksa token di Pengaturan GitHub.");
            }
            SinkronCloud.Respon r2 = http.kirim("GET",
                    apiDasar + "/repos/" + pemilik + "/" + SinkronCloud.REPO_CADANGAN,
                    token, null);
            if (r2.kode == 200) return null;
            if (r2.kode == 404) {
                return TeksUI.t("Repo cadangan \"") + SinkronCloud.REPO_CADANGAN
                        + TeksUI.t("\" belum ada di akun GitHub-mu. Repo itu dibuat otomatis saat pertama kali bangun online, atau buat sendiri repo privat dengan nama itu di GitHub.");
            }
            return PasarOnline.pesanGalatHttp(r2.kode, r2.tubuh,
                    new PasarOnline.RepoPasar(pemilik, SinkronCloud.REPO_CADANGAN, ""));
        } catch (IOException e) {
            return TeksUI.t("Tidak bisa menghubungi GitHub. ")
                    + TeksUI.t("Periksa koneksi internet, lalu coba lagi.");
        }
    }
}
