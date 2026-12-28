package com.androlua;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicBoolean;

/**
 * Model keadaan satu build Plus.
 *
 * Kelas ini sengaja tidak bergantung pada Activity. Layanan latar depan
 * memilikinya, layar proses hanya membaca salinannya, dan notifikasi memakai
 * teks yang sama. Tahap di bawah mengikuti pekerjaan pipeline sungguhan;
 * tidak ada persen buatan.
 */
public final class KeadaanBangun {

    public enum Status {
        ANTRE,
        BERJALAN,
        MEMBATALKAN,
        MENUNGGU_TANDA_TANGAN,
        SELESAI,
        GAGAL,
        DIBATALKAN,
        TERPUTUS
    }

    public enum Mode {
        PERANGKAT,
        GITHUB
    }

    /** Token batal yang aman dibagikan antar-thread. */
    public static final class TokenBatal {
        private final AtomicBoolean batal = new AtomicBoolean(false);
        private volatile Process proses;
        private volatile java.net.HttpURLConnection sambungan;

        public boolean dibatalkan() {
            return batal.get();
        }

        public void batalkan() {
            batal.set(true);
            Process p = proses;
            if (p != null) {
                try { p.destroy(); } catch (Throwable ignored) { }
            }
            java.net.HttpURLConnection c = sambungan;
            if (c != null) {
                try { c.disconnect(); } catch (Throwable ignored) { }
            }
        }

        public void catatProses(Process p) {
            proses = p;
            if (batal.get() && p != null) {
                try { p.destroy(); } catch (Throwable ignored) { }
            }
        }

        public void hapusProses(Process p) {
            if (proses == p) proses = null;
        }

        public void catatSambungan(java.net.HttpURLConnection c) {
            sambungan = c;
            if (batal.get() && c != null) {
                try { c.disconnect(); } catch (Throwable ignored) { }
            }
        }

        public void hapusSambungan(java.net.HttpURLConnection c) {
            if (sambungan == c) sambungan = null;
        }

        public void periksa() throws DibatalkanException {
            if (batal.get()) throw new DibatalkanException();
        }
    }

    public static final class DibatalkanException extends Exception {
        public DibatalkanException() {
            super(TeksUI.t("Build dibatalkan."));
        }
    }

    public static final class Tahap {
        public final String id;
        public final String label;

        Tahap(String id, String label) {
            this.id = id;
            this.label = label;
        }
    }

    public final String id;
    public final String dirProyek;
    public final String namaProyek;
    public final String tipe;
    public final Mode mode;
    public final long dibuatPada;
    public final List<Tahap> tahap;

    public volatile Status status = Status.ANTRE;
    public volatile int indeksTahap = 0;
    public volatile String rincian = "";
    public volatile String pesan = "";
    public volatile String logTerakhir = "";
    public volatile String apkMentah = "";
    public volatile String apkHasil = "";
    public volatile long mulaiPada = 0L;
    public volatile long selesaiPada = 0L;
    public volatile long tahapMulaiPada = 0L;
    public volatile int posisiAntre = 0;

    public KeadaanBangun(String id, String dirProyek, String namaProyek,
                         String tipe, Mode mode, long dibuatPada) {
        this.id = id == null ? "" : id;
        this.dirProyek = dirProyek == null ? "" : dirProyek;
        this.namaProyek = namaProyek == null || namaProyek.isEmpty()
                ? new File(this.dirProyek).getName() : namaProyek;
        this.tipe = normalTipe(tipe);
        this.mode = mode == null ? Mode.PERANGKAT : mode;
        this.dibuatPada = dibuatPada;
        this.tahap = Collections.unmodifiableList(daftarTahap(this.tipe, this.mode));
    }

    public static String normalTipe(String tipe) {
        if (tipe == null) return "java";
        String t = tipe.trim().toLowerCase(Locale.US);
        if ("html".equals(t) || "situs".equals(t) || "kotlin".equals(t)
                || "compose".equals(t) || "python".equals(t)) return t;
        return "java";
    }

    public static String labelBahasa(String tipe) {
        String t = normalTipe(tipe);
        if ("html".equals(t)) return "HTML";
        if ("situs".equals(t)) return TeksUI.t("Situs Web");
        if ("kotlin".equals(t)) return "Kotlin";
        if ("compose".equals(t)) return "Compose";
        if ("python".equals(t)) return "Python";
        return "Java";
    }

    public static List<Tahap> daftarTahap(String tipe, Mode mode) {
        String t = normalTipe(tipe);
        List<Tahap> hasil = new ArrayList<Tahap>();
        if (mode == Mode.GITHUB) {
            hasil.add(new Tahap("github-akun", TeksUI.t("Memeriksa akun GitHub...")));
            hasil.add(new Tahap("github-repo", TeksUI.t("Membaca isi repo...")));
            hasil.add(new Tahap("github-workflow", TeksUI.t("Memeriksa workflow dan mesin build...")));
            hasil.add(new Tahap("github-unggah", TeksUI.t("Mengunggah berkas proyek...")));
            hasil.add(new Tahap("github-mulai", TeksUI.t("Memulai build di GitHub Actions...")));
            hasil.add(new Tahap("github-tunggu", TeksUI.t("Menunggu build di GitHub Actions...")));
            hasil.add(new Tahap("github-unduh", TeksUI.t("Mengunduh APK...")));
            hasil.add(new Tahap("tanda-tangan", TeksUI.t("Menandatangani APK...")));
            hasil.add(new Tahap("selesai", TeksUI.t("Build selesai.")));
            return hasil;
        }

        hasil.add(new Tahap("baca-proyek", TeksUI.t("Membaca data proyek...")));
        hasil.add(new Tahap("siapkan-resource", TeksUI.t("Menyiapkan manifest dan resource XML...")));
        hasil.add(new Tahap("kompilasi-xml", TeksUI.t("Mengompilasi XML dan resource...")));
        hasil.add(new Tahap("hubungkan-resource", TeksUI.t("Menghubungkan manifest dan resource...")));

        if ("kotlin".equals(t)) {
            hasil.add(new Tahap("siapkan-compiler", TeksUI.t("Menyiapkan compiler Kotlin (kotlinc 1.9.24 + ECJ + D8)...")));
            hasil.add(new Tahap("kompilasi-java", TeksUI.t("Mengompilasi kode Java pendukung...")));
            hasil.add(new Tahap("kompilasi-kode", TeksUI.t("Mengompilasi kode Kotlin...")));
            hasil.add(new Tahap("dex", TeksUI.t("Mengompilasi DEX (R8)...")));
        } else if ("compose".equals(t)) {
            hasil.add(new Tahap("siapkan-compiler", TeksUI.t("Menyiapkan compiler Kotlin + plugin Compose (kotlinc 1.9.24 + Compose 1.5.14)...")));
            hasil.add(new Tahap("kompilasi-java", TeksUI.t("Mengompilasi kode Java pendukung...")));
            hasil.add(new Tahap("kompilasi-kode", TeksUI.t("Mengompilasi kode Compose...")));
            hasil.add(new Tahap("dex", TeksUI.t("Mengompilasi DEX (R8)...")));
        } else if ("python".equals(t)) {
            hasil.add(new Tahap("siapkan-compiler", TeksUI.t("Menyiapkan compiler Java (ECJ + D8)...")));
            hasil.add(new Tahap("kompilasi-kode", TeksUI.t("Mengompilasi kode host Python...")));
            hasil.add(new Tahap("dex", TeksUI.t("Mengompilasi DEX (R8)...")));
            hasil.add(new Tahap("runtime-python", TeksUI.t("Menyiapkan runtime Python (Chaquopy)...")));
        } else {
            hasil.add(new Tahap("siapkan-compiler", TeksUI.t("Menyiapkan compiler Java (ECJ + D8)...")));
            String label = "html".equals(t)
                    ? TeksUI.t("Mengompilasi kode HTML...")
                    : "situs".equals(t)
                    ? TeksUI.t("Mengompilasi kode Situs Web...")
                    : TeksUI.t("Mengompilasi kode Java...");
            hasil.add(new Tahap("kompilasi-kode", label));
            hasil.add(new Tahap("dex", TeksUI.t("Mengompilasi DEX (R8)...")));
        }

        hasil.add(new Tahap("rakit", TeksUI.t("Merakit APK...")));
        hasil.add(new Tahap("simpan", TeksUI.t("Menyimpan APK...")));
        hasil.add(new Tahap("tanda-tangan", TeksUI.t("Menandatangani APK...")));
        hasil.add(new Tahap("selesai", TeksUI.t("Build selesai.")));
        return hasil;
    }

    public synchronized boolean pindahTahap(String idTahap, String rincianBaru, long sekarang) {
        int tujuan = -1;
        for (int i = 0; i < tahap.size(); i++) {
            if (tahap.get(i).id.equals(idTahap)) {
                tujuan = i;
                break;
            }
        }
        if (tujuan < 0) return false;
        boolean berubah = tujuan != indeksTahap;
        if (tujuan >= indeksTahap) indeksTahap = tujuan;
        if (rincianBaru != null) rincian = potongTengah(rincianBaru, 1000);
        if (berubah || tahapMulaiPada == 0L) tahapMulaiPada = sekarang;
        if (status == Status.ANTRE) status = Status.BERJALAN;
        return berubah;
    }

    public synchronized boolean terimaKemajuan(String teks, long sekarang) {
        if (teks == null) return false;
        String s = teks.trim();
        if (s.isEmpty()) return false;
        logTerakhir = potongTengah(s, 2000);
        String idTahap = petakanPesan(s, tipe, mode);
        if (idTahap == null) {
            rincian = potongTengah(s, 1000);
            return false;
        }
        return pindahTahap(idTahap, s, sekarang);
    }

    /**
     * Petakan pesan kemajuan lama ke tahap sungguhan. Pesan hitungan berkas
     * dipertahankan sebagai rincian, bukan diganti persen.
     */
    public static String petakanPesan(String teks, String tipe, Mode mode) {
        if (teks == null) return null;
        String s = teks.trim();
        String kecil = s.toLowerCase(Locale.US);
        if (mode == Mode.GITHUB) {
            if (kecil.contains("memeriksa akun github") || kecil.contains("membuat repo privat")) return "github-akun";
            if (kecil.contains("membaca isi repo")) return "github-repo";
            if (kecil.contains("workflow dan mesin")) return "github-workflow";
            if (kecil.contains("mengunggah") || kecil.contains("menghapus ") || kecil.contains("unggah selesai")) return "github-unggah";
            if (kecil.contains("memulai build di github")) return "github-mulai";
            if (kecil.contains("menunggu github") || kecil.contains("build antre") || kecil.contains("build sedang berjalan")
                    || kecil.contains("build selesai, memeriksa") || kecil.contains("build gagal, mengambil log")) return "github-tunggu";
            if (kecil.contains("mengunduh apk")) return "github-unduh";
            if (kecil.contains("menandatangani") || kecil.contains("menyusun apk")
                    || kecil.contains("memverifikasi tanda tangan")
                    || kecil.contains("tanda tangan apk terverifikasi")) return "tanda-tangan";
            return null;
        }

        if (kecil.contains("membaca data proyek")) return "baca-proyek";
        if (kecil.contains("menyiapkan manifest")) return "siapkan-resource";
        if (kecil.contains("mengompilasi xml") || kecil.contains("mengompilasi resource")) return "kompilasi-xml";
        if (kecil.contains("menghubungkan manifest") || kecil.contains("mengompilasi manifest (aapt2)")) return "hubungkan-resource";
        if (kecil.contains("menyiapkan compiler")) return "siapkan-compiler";
        if (kecil.contains("menyiapkan runtime python")) return "runtime-python";
        if (kecil.contains("mengemas bytecode") || kecil.contains("mengompilasi dex")
                || kecil.contains("kompilasi java selesai") || kecil.contains("kompilasi kotlin selesai")
                || kecil.contains("kompilasi compose selesai")) return "dex";
        if (kecil.contains("berkas .kt") || kecil.contains("mengompilasi proyek kotlin")
                || kecil.contains("mengompilasi proyek compose") || kecil.contains("mengompilasi kode kotlin")
                || kecil.contains("mengompilasi kode compose")) return "kompilasi-kode";
        if (kecil.contains("berkas .java")) {
            return ("kotlin".equals(normalTipe(tipe)) || "compose".equals(normalTipe(tipe)))
                    ? "kompilasi-java" : "kompilasi-kode";
        }
        if (kecil.contains("mengompilasi proyek java") || kecil.contains("mengompilasi proyek python")
                || kecil.contains("mengompilasi kode java") || kecil.contains("mengompilasi kode html")
                || kecil.contains("mengompilasi kode situs") || kecil.contains("mengompilasi kode host python")) {
            return "kompilasi-kode";
        }
        if (kecil.contains("merakit apk")) return "rakit";
        if (kecil.contains("menyimpan apk")) return "simpan";
        if (kecil.contains("menandatangani") || kecil.contains("menyusun apk")
                    || kecil.contains("memverifikasi tanda tangan")
                    || kecil.contains("tanda tangan apk terverifikasi")) return "tanda-tangan";
        return null;
    }

    public int nomorLangkah() {
        return Math.min(tahap.size(), Math.max(1, indeksTahap + 1));
    }

    public int totalLangkah() {
        return tahap.size();
    }

    public String labelTahap() {
        if (tahap.isEmpty()) return "";
        return tahap.get(Math.min(indeksTahap, tahap.size() - 1)).label;
    }

    public String teksLangkah() {
        return TeksUI.t("Langkah ") + nomorLangkah() + TeksUI.t(" dari ")
                + totalLangkah() + ": " + labelTahap();
    }

    public String teksStatus() {
        switch (status) {
            case ANTRE:
                return posisiAntre > 0
                        ? TeksUI.t("Menunggu giliran build. Posisi antre ") + posisiAntre + "."
                        : TeksUI.t("Menunggu giliran build.");
            case BERJALAN:
                return teksLangkah();
            case MEMBATALKAN:
                return TeksUI.t("Membatalkan build. Menunggu tahap sekarang berhenti dengan aman.");
            case MENUNGGU_TANDA_TANGAN:
                return TeksUI.t("APK sudah dirakit. Menunggu pilihan tanda tangan.");
            case SELESAI:
                return TeksUI.t("Build selesai.");
            case GAGAL:
                return TeksUI.t("Build gagal.");
            case DIBATALKAN:
                return TeksUI.t("Build dibatalkan.");
            case TERPUTUS:
            default:
                return TeksUI.t("Proses build terputus karena aplikasi berhenti.");
        }
    }

    public boolean aktif() {
        return status == Status.ANTRE || status == Status.BERJALAN
                || status == Status.MEMBATALKAN
                || status == Status.MENUNGGU_TANDA_TANGAN;
    }

    public long lamaBerjalan(long sekarang) {
        if (mulaiPada <= 0L) return 0L;
        long akhir = selesaiPada > 0L ? selesaiPada : sekarang;
        return Math.max(0L, akhir - mulaiPada);
    }

    public long lamaTahap(long sekarang) {
        if (tahapMulaiPada <= 0L) return 0L;
        long akhir = selesaiPada > 0L ? selesaiPada : sekarang;
        return Math.max(0L, akhir - tahapMulaiPada);
    }

    public static String potongTengah(String teks, int maksimum) {
        if (teks == null) return "";
        if (maksimum < 100 || teks.length() <= maksimum) return teks;
        int separuh = (maksimum - 40) / 2;
        return teks.substring(0, separuh) + "\n" + TeksUI.t("...(log dipotong)")
                + "\n" + teks.substring(teks.length() - separuh);
    }

    public static String formatLama(long milidetik) {
        long detik = Math.max(0L, milidetik / 1000L);
        long jam = detik / 3600L;
        long menit = (detik % 3600L) / 60L;
        long sisaDetik = detik % 60L;
        if (jam > 0L) {
            return jam + TeksUI.t(" jam ") + menit + TeksUI.t(" menit ")
                    + sisaDetik + TeksUI.t(" detik");
        }
        if (menit > 0L) {
            return menit + TeksUI.t(" menit ") + sisaDetik + TeksUI.t(" detik");
        }
        return sisaDetik + TeksUI.t(" detik");
    }

    public String ringkasan(long sekarang) {
        StringBuilder sb = new StringBuilder();
        sb.append(namaProyek).append(" (").append(labelBahasa(tipe)).append(")\n");
        sb.append(teksStatus());
        if (rincian != null && !rincian.isEmpty() && !rincian.equals(labelTahap())) {
            sb.append('\n').append(potongTengah(rincian, 1000));
        }
        if (mulaiPada > 0L) {
            sb.append('\n').append(TeksUI.t("Waktu berjalan: "))
                    .append(formatLama(lamaBerjalan(sekarang)));
            if (aktif() && tahapMulaiPada > 0L) {
                sb.append('\n').append(TeksUI.t("Waktu di tahap ini: "))
                        .append(formatLama(lamaTahap(sekarang)));
            }
        }
        if (pesan != null && !pesan.isEmpty()) sb.append("\n\n").append(potongTengah(pesan, 4000));
        if (apkHasil != null && !apkHasil.isEmpty()) {
            sb.append('\n').append(TeksUI.t("APK hasil: ")).append(apkHasil);
        } else if (apkMentah != null && !apkMentah.isEmpty()
                && status == Status.MENUNGGU_TANDA_TANGAN) {
            sb.append('\n').append(TeksUI.t("APK belum ditandatangani: ")).append(apkMentah);
        }
        return sb.toString();
    }
}
