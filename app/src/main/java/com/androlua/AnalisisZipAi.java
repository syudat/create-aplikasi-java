package com.androlua;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipOutputStream;

/**
 * Analisis proyek (ZIP) dengan AI (Fitur "Analisis dengan AI",
 * perintah al kautsar 2026-11-30).
 *
 * Alur: ZIP proyek (hasil EksporProyek.ekspor) dibaca sebagai teks,
 * dikirim ke AI (Gemini dulu, lalu lima model gratis OpenRouter
 * sebagai cadangan), jawaban AI diurai menjadi laporan + berkas
 * perbaikan, lalu pengguna bisa menyimpan ZIP perbaikan baru.
 *
 * Kelas ini murni java.io/java.util.zip (tanpa API Android) supaya
 * logikanya bisa diuji ulang di JRE biasa, seperti ArsitekCetakBiru
 * dan ArsipProyek.
 *
 * JANJI KEAMANAN (sesuai perintah pengguna):
 * - ZIP asli TIDAK PERNAH diubah atau dihapus. ZIP perbaikan selalu
 *   berkas BARU; isinya salinan verbatim semua entri ZIP asli, yang
 *   diganti hanya berkas-berkas yang AI kembalikan lengkap.
 * - Kode proyek TIDAK PERNAH dipotong diam-diam. Bila total teks
 *   melebihi BATAS_HURUF_PER_KIRIM, pengiriman DIBAGI per kelompok
 *   berkas (lihat kelompokkan) dan laporan tiap kelompok digabung
 *   — bukan dengan membuang berkas. Satu berkas yang sendirian
 *   melebihi batas tetap dikirim utuh dalam kelompoknya sendiri.
 * - Nilai kunci API tidak pernah dicatat di log, tidak pernah masuk
 *   pesan galat, dan tidak pernah ditampilkan di layar.
 */
public class AnalisisZipAi {

    /** Batas aman huruf teks per satu pengiriman ke AI. */
    public static final int BATAS_HURUF_PER_KIRIM = 350000;

    /** Penanda blok berkas dalam jawaban AI (dan dalam perintah). */
    public static final String PENANDA_BERKAS = "=== FILE: ";

    /** Akhiran penanda blok berkas. */
    public static final String PENANDA_AKHIR = " ===";

    /**
     * Ekstensi berkas yang dibaca sebagai teks. Yang tidak ada di
     * daftar ini dilewati (gambar, .jar, .so, .class, .dex, .apk,
     * .zip, dan semua biner lain). .html/.css/.js/.kts ikut dibaca
     * karena itu juga berkas sumber teks polos (proyek HTML memakai
     * ketiganya); tanpa ketiganya proyek HTML tidak bisa dianalisis.
     */
    private static final String[] EKSTENSI_TEKS = {
        ".java", ".kt", ".kts", ".xml", ".gradle", ".properties",
        ".txt", ".md", ".json", ".html", ".htm", ".css", ".js"};

    /** Satu berkas teks dari ZIP (jalur persis seperti entri ZIP). */
    public static class BerkasTeks {
        public String jalur = "";
        public String isi = "";
    }

    /** Hasil baca ZIP: berkas teks + hitungan. */
    public static class HasilBaca {
        public List<BerkasTeks> berkas = new ArrayList<BerkasTeks>();
        /** Jumlah huruf total semua berkas teks yang dibaca. */
        public int totalHuruf = 0;
        /** Jumlah entri yang dilewati (biner / folder bin, build / bukan teks). */
        public int dilewati = 0;
        /** Pesan galat (kosong bila berhasil). */
        public String galat = "";
    }

    /** Satu berkas perbaikan dari jawaban AI. */
    public static class Perbaikan {
        public String jalur = "";
        public String isi = "";
    }

    /** Hasil urai jawaban AI: laporan + berkas perbaikan. */
    public static class HasilAnalisis {
        /** Teks laporan (bagian LAPORAN jawaban AI). */
        public String laporan = "";
        /** Berkas perbaikan yang dikenali dari penanda "=== FILE: ... ===". */
        public List<Perbaikan> perbaikan = new ArrayList<Perbaikan>();
        /** Jumlah blok berkas yang ditolak karena jalurnya tidak aman. */
        public int blokDitolak = 0;
    }

    // ------------------------------------------------------- baca ZIP

    /** True bila jalur entri berada di dalam folder bin/ atau build/ (segmen mana pun). */
    private static boolean diFolderHasilBuild(String jalur) {
        if (jalur == null) return false;
        String[] bagian = jalur.split("/");
        for (int i = 0; i < bagian.length; i++) {
            if ("bin".equals(bagian[i]) || "build".equals(bagian[i])) return true;
        }
        return false;
    }

    /** True bila nama berkas berakhiran salah satu ekstensi teks. */
    private static boolean ekstensiTeks(String nama) {
        if (nama == null) return false;
        String kecil = nama.toLowerCase();
        for (int i = 0; i < EKSTENSI_TEKS.length; i++) {
            if (kecil.endsWith(EKSTENSI_TEKS[i])) return true;
        }
        return false;
    }

    /** True bila teks mengandung byte NUL (tanda berkas biner yang salah nama). */
    private static boolean mengandungNul(String teks) {
        if (teks == null) return false;
        int batas = teks.length() < 8192 ? teks.length() : 8192;
        for (int i = 0; i < batas; i++) {
            if (teks.charAt(i) == '\0') return true;
        }
        return false;
    }

    /**
     * Baca isi ZIP: hanya berkas teks (lihat EKSTENSI_TEKS).
     * Folder bin/ dan build/ serta semua berkas biner dilewati dan
     * dihitung di dilewati (tidak pernah dibuang diam-diam tanpa
     * jejak: jumlahnya dilaporkan ke pengguna di layar hasil).
     */
    public static HasilBaca bacaZip(File zip) {
        HasilBaca hasil = new HasilBaca();
        if (zip == null || !zip.isFile()) {
            hasil.galat = TeksUI.t("Berkas ZIP tidak ditemukan.");
            return hasil;
        }
        ZipFile zf = null;
        try {
            zf = new ZipFile(zip);
            Enumeration<? extends ZipEntry> semua = zf.entries();
            while (semua.hasMoreElements()) {
                ZipEntry entri = semua.nextElement();
                String nama = entri.getName();
                if (nama == null || nama.isEmpty() || entri.isDirectory()) continue;
                if (diFolderHasilBuild(nama) || !ekstensiTeks(nama)) {
                    hasil.dilewati++;
                    continue;
                }
                InputStream masuk = null;
                try {
                    masuk = new BufferedInputStream(zf.getInputStream(entri));
                    ByteArrayOutputStream buf = new ByteArrayOutputStream();
                    byte[] b = new byte[16384];
                    int n;
                    while ((n = masuk.read(b)) > 0) buf.write(b, 0, n);
                    String isi = new String(buf.toByteArray(), "UTF-8");
                    if (mengandungNul(isi)) {
                        hasil.dilewati++;
                        continue;
                    }
                    BerkasTeks bt = new BerkasTeks();
                    bt.jalur = nama;
                    bt.isi = isi;
                    hasil.berkas.add(bt);
                    hasil.totalHuruf += isi.length();
                } finally {
                    if (masuk != null) {
                        try {
                            masuk.close();
                        } catch (IOException ignored) {
                        }
                    }
                }
            }
        } catch (Exception e) {
            hasil.galat = TeksUI.t("Gagal membaca ZIP: ") + e.getMessage();
        } finally {
            if (zf != null) {
                try {
                    zf.close();
                } catch (IOException ignored) {
                }
            }
        }
        return hasil;
    }

    // ------------------------------------------------------- kelompokkan

    /**
     * Bagi daftar berkas menjadi kelompok-kelompok yang tiap
     * kelompoknya tidak melebihi batasHuruf, supaya satu pengiriman
     * ke AI tetap dalam batas aman.
     *
     * KEAMANAN: pembagian SELALU di batas antar berkas — satu berkas
     * tidak pernah dipotong. Bila satu berkas sendirian melebihi
     * batas, berkas itu tetap dikirim utuh dalam kelompoknya sendiri
     * (kelompok itu boleh melebihi batas). Tidak ada kode yang
     * dibuang diam-diam: semua berkas muncul di tepat satu kelompok.
     */
    public static List<List<BerkasTeks>> kelompokkan(
            List<BerkasTeks> semua, int batasHuruf) {
        List<List<BerkasTeks>> kelompok = new ArrayList<List<BerkasTeks>>();
        if (semua == null) return kelompok;
        List<BerkasTeks> kini = new ArrayList<BerkasTeks>();
        int hurufKini = 0;
        for (int i = 0; i < semua.size(); i++) {
            BerkasTeks b = semua.get(i);
            if (!kini.isEmpty() && hurufKini + b.isi.length() > batasHuruf) {
                kelompok.add(kini);
                kini = new ArrayList<BerkasTeks>();
                hurufKini = 0;
            }
            kini.add(b);
            hurufKini += b.isi.length();
        }
        if (!kini.isEmpty()) kelompok.add(kini);
        return kelompok;
    }

    // ------------------------------------------------------- perintah AI

    /**
     * Perintah analisis untuk satu kelompok berkas. Instruksi
     * ditulis KUAT dan berulang (sesuai perintah pengguna): AI hanya
     * menganalisis, DILARANG mengubah/menghapus/memotong satu baris
     * kode pun dari proyek asli, dan tiap berkas perbaikan harus
     * ditampilkan LENGKAP dari baris pertama sampai terakhir.
     */
    public static String perintahAnalisis(String namaProyek,
            List<BerkasTeks> kelompok, int nomorKelompok, int jumlahKelompok) {
        StringBuilder s = new StringBuilder();
        s.append("Kamu adalah analis kode aplikasi Android. Analisis proyek aplikasi "
                + "berikut dan beri laporan serta perbaikan.\n\n");
        s.append("ATURAN WAJIB - pelanggaran berarti jawabanmu tidak bisa dipakai:\n");
        s.append("1. Kamu HANYA menganalisis. DILARANG mengubah, menghapus, atau memotong "
                + "satu baris kode pun dari proyek asli. Kode proyek asli harus tetap utuh.\n");
        s.append("2. Bila memberi perbaikan, tampilkan SETIAP berkas yang diperbaiki secara "
                + "LENGKAP, dari baris pertama sampai baris terakhir. JANGAN PERNAH memotong "
                + "isi berkas dengan \"...\", \"dan seterusnya\", \"lanjutan\", atau ringkasan "
                + "apa pun. Satu berkas yang terpotong membuat seluruh jawabanmu tidak bisa dipakai.\n");
        s.append("3. Berkas yang tidak berubah JANGAN ditulis ulang. Cukup sebutkan namanya "
                + "di laporan.\n");
        s.append("4. Jawab seluruhnya dalam Bahasa Indonesia.\n");
        s.append("5. Jawabanmu HARUS memakai format ini, urut:\n");
        s.append("LAPORAN\n");
        s.append("<daftar temuan. Tiap temuan satu baris: nama berkas, nomor baris, "
                + "penjelasan. Bila tidak ada temuan, tulis \"Tidak ada temuan.\">\n");
        s.append("PERBAIKAN\n");
        s.append("<untuk tiap berkas yang diperbaiki, satu blok seperti ini:>\n");
        s.append(PENANDA_BERKAS).append("<jalur berkas persis seperti di bawah> ")
                .append(PENANDA_AKHIR).append("\n");
        s.append("<isi berkas lengkap>\n");
        s.append("6. Jangan menulis apa pun sesudah blok PERBAIKAN terakhir, kecuali satu "
                + "kalimat penutup.\n\n");
        s.append("Proyek: ").append(namaProyek == null ? "" : namaProyek);
        if (jumlahKelompok > 1) {
            s.append(" (bagian ").append(nomorKelompok)
                    .append(TeksUI.t(" dari ")).append(jumlahKelompok).append(")");
        }
        s.append("\n\n");
        if (kelompok != null) {
            for (int i = 0; i < kelompok.size(); i++) {
                BerkasTeks b = kelompok.get(i);
                s.append(PENANDA_BERKAS).append(b.jalur).append(PENANDA_AKHIR).append("\n");
                s.append(b.isi);
                if (!b.isi.endsWith("\n")) s.append("\n");
                s.append("\n");
            }
        }
        return s.toString();
    }

    // ------------------------------------------------------- urai jawaban

    /**
     * Bersihkan jalur berkas dari jawaban AI: garis miring diseragamkan,
     * awalan "./" atau "/" dibuang. Mengembalikan null bila jalurnya
     * tidak aman (kosong, absolut, atau memuat "..").
     */
    public static String jalurAman(String jalur) {
        if (jalur == null) return null;
        String j = jalur.trim().replace('\\', '/');
        while (j.startsWith("./")) j = j.substring(2);
        while (j.startsWith("/")) j = j.substring(1);
        if (j.length() == 0) return null;
        String[] bagian = j.split("/");
        for (int i = 0; i < bagian.length; i++) {
            if ("..".equals(bagian[i])) return null;
        }
        if (j.indexOf(':') >= 0) return null;
        return j;
    }

    /**
     * Urai jawaban AI: semua yang sebelum penanda berkas pertama
     * adalah laporan; tiap blok "=== FILE: <jalur> ===" sampai penanda
     * berikutnya (atau akhir) adalah satu berkas perbaikan.
     * Baris "PERBAIKAN" di akhir laporan dibuang supaya laporan
     * bersih. Blok berkas yang dibungkus pagar kode (```...```)
     * dibuka pagarnya. Blok dengan jalur tidak aman ditolak dan
     * dihitung di blokDitolak.
     */
    public static HasilAnalisis uraiJawaban(String jawaban) {
        HasilAnalisis hasil = new HasilAnalisis();
        if (jawaban == null) return hasil;
        String[] baris = jawaban.split("\n", -1);
        List<Integer> penanda = new ArrayList<Integer>();
        List<String> jalurPenanda = new ArrayList<String>();
        for (int i = 0; i < baris.length; i++) {
            String t = baris[i].trim();
            if (t.startsWith(PENANDA_BERKAS) && t.endsWith(PENANDA_AKHIR)
                    && t.length() > PENANDA_BERKAS.length() + PENANDA_AKHIR.length()) {
                String jalur = t.substring(PENANDA_BERKAS.length(),
                        t.length() - PENANDA_AKHIR.length()).trim();
                penanda.add(i);
                jalurPenanda.add(jalur);
            }
        }
        int akhirLaporan = penanda.isEmpty() ? baris.length : penanda.get(0);
        StringBuilder laporan = new StringBuilder();
        for (int i = 0; i < akhirLaporan; i++) {
            if (i > 0) laporan.append("\n");
            laporan.append(baris[i]);
        }
        // Buang baris "PERBAIKAN" yang menutup laporan.
        String lap = laporan.toString().trim();
        if (lap.toUpperCase().endsWith("PERBAIKAN")) {
            int p = lap.toUpperCase().lastIndexOf("PERBAIKAN");
            lap = lap.substring(0, p).trim();
        }
        hasil.laporan = lap;
        for (int k = 0; k < penanda.size(); k++) {
            int mulai = penanda.get(k) + 1;
            int akhir = k + 1 < penanda.size() ? penanda.get(k + 1) : baris.length;
            String jalur = jalurAman(jalurPenanda.get(k));
            if (jalur == null) {
                hasil.blokDitolak++;
                continue;
            }
            // Kumpulkan isi blok, buang pagar kode pembungkus bila ada.
            List<String> isiBaris = new ArrayList<String>();
            for (int i = mulai; i < akhir; i++) isiBaris.add(baris[i]);
            while (!isiBaris.isEmpty()
                    && isiBaris.get(0).trim().length() == 0) {
                isiBaris.remove(0);
            }
            while (!isiBaris.isEmpty()
                    && isiBaris.get(isiBaris.size() - 1).trim().length() == 0) {
                isiBaris.remove(isiBaris.size() - 1);
            }
            if (isiBaris.size() >= 2
                    && isiBaris.get(0).trim().startsWith("```")
                    && isiBaris.get(isiBaris.size() - 1).trim().equals("```")) {
                isiBaris.remove(0);
                isiBaris.remove(isiBaris.size() - 1);
            }
            StringBuilder isi = new StringBuilder();
            for (int i = 0; i < isiBaris.size(); i++) {
                if (i > 0) isi.append("\n");
                isi.append(isiBaris.get(i));
            }
            isi.append("\n");
            Perbaikan pb = new Perbaikan();
            pb.jalur = jalur;
            pb.isi = isi.toString();
            hasil.perbaikan.add(pb);
        }
        return hasil;
    }

    /**
     * Gabungkan hasil analisis beberapa kelompok (bila proyek dibagi
     * karena melebihi batas huruf). Laporan digabung dengan kepala
     * "Bagian X dari Y"; berkas perbaikan digabung, bila satu jalur
     * muncul dua kali yang terakhir dipakai.
     */
    public static HasilAnalisis gabungkan(List<HasilAnalisis> bagian) {
        HasilAnalisis hasil = new HasilAnalisis();
        if (bagian == null) return hasil;
        StringBuilder laporan = new StringBuilder();
        Map<String, Perbaikan> perbaikan = new LinkedHashMap<String, Perbaikan>();
        for (int i = 0; i < bagian.size(); i++) {
            HasilAnalisis b = bagian.get(i);
            if (b == null) continue;
            if (b.laporan != null && b.laporan.trim().length() > 0) {
                if (laporan.length() > 0) laporan.append("\n\n");
                if (bagian.size() > 1) {
                    laporan.append("--- Bagian ").append(i + 1)
                            .append(TeksUI.t(" dari ")).append(bagian.size()).append(" ---\n");
                }
                laporan.append(b.laporan.trim());
            }
            if (b.perbaikan != null) {
                for (int j = 0; j < b.perbaikan.size(); j++) {
                    Perbaikan pb = b.perbaikan.get(j);
                    perbaikan.put(pb.jalur, pb);
                }
            }
            hasil.blokDitolak += b.blokDitolak;
        }
        hasil.laporan = laporan.toString();
        hasil.perbaikan.addAll(perbaikan.values());
        return hasil;
    }

    // ------------------------------------------------------- panggil AI

    /**
     * Tanya analisis ke AI: Gemini dulu (rantai biasa provider
     * Gemini, kunci dari Pengaturan AI), bila gagal lalu OpenRouter
     * dengan lima model gratis (PenyediaAi.MODEL_GRATIS_OPENROUTER).
     * Mengembalikan jawaban pertama yang berhasil; bila semua gagal,
     * dariAi false dan galat berisi alasan terakhir (tanpa nilai kunci).
     */
    public static ArsitekCetakBiru.JawabanAi tanyaAnalisis(
            KunciApi.Penyimpanan simpan, boolean beralihModel,
            String perintah, ArsitekCetakBiru.PabrikPemanggil pabrik) {
        ArsitekCetakBiru.JawabanAi jawaban = ArsitekCetakBiru.tanyaDenganCadangan(
                simpan, "gemini", beralihModel, perintah, pabrik);
        if (jawaban.dariAi) return jawaban;
        ArsitekCetakBiru.JawabanAi cadangan =
                ArsitekCetakBiru.tanyaDenganCadangan(simpan, "openrouter",
                        true, perintah, pabrik,
                        PenyediaAi.MODEL_GRATIS_OPENROUTER);
        if (cadangan.dariAi) return cadangan;
        // Bila keduanya gagal, kembalikan galat yang paling jelas.
        ArsitekCetakBiru.JawabanAi gabung = new ArsitekCetakBiru.JawabanAi();
        gabung.galat = "Gemini: " + jawaban.galat + ". OpenRouter: " + cadangan.galat;
        return gabung;
    }

    // ------------------------------------------------------- tulis ZIP

    /**
     * Selesaikan jalur berkas perbaikan terhadap entri ZIP asli:
     * cocok persis -> ganti entri itu; cocok sebagai akhiran setelah
     * folder pembungkus ("NamaProyek/app/...") -> ganti entri itu;
     * bila tidak ada yang cocok -> berkas BARU di bawah folder
     * pembungkus (atau di tingkat atas bila ZIP tanpa pembungkus).
     */
    private static String selesaikanJalur(String jalur,
            Map<String, Boolean> entriAsli, String pembungkus) {
        if (entriAsli.containsKey(jalur)) return jalur;
        if (pembungkus != null && pembungkus.length() > 0) {
            String denganPembungkus = pembungkus + "/" + jalur;
            if (entriAsli.containsKey(denganPembungkus)) return denganPembungkus;
            return denganPembungkus; // berkas baru di dalam folder proyek
        }
        return jalur;
    }

    /**
     * Tulis ZIP perbaikan BARU dari ZIP asli: salin SEMUA entri ZIP
     * asli kata-per-kata (isi byte sama persis, urutan sama), ganti
     * HANYA berkas-berkas yang AI kembalikan (isi lengkap), tambah
     * berkas baru bila AI mengembalikan jalur yang belum ada.
     * ZIP asli tidak pernah diubah atau dihapus. Mengembalikan null
     * bila berhasil, atau pesan galat bila gagal (berkas tujuan
     * yang setengah jadi dihapus).
     */
    public static String tulisZipPerbaikan(File zipAsli,
            List<Perbaikan> perbaikan, File tujuan) {
        if (zipAsli == null || !zipAsli.isFile()) {
            return TeksUI.t("Berkas ZIP asli tidak ditemukan.");
        }
        if (perbaikan == null || perbaikan.isEmpty()) {
            return TeksUI.t("Tidak ada berkas perbaikan untuk disimpan.");
        }
        if (tujuan == null) return TeksUI.t("Tujuan ZIP perbaikan tidak ditentukan.");
        try {
            // Pengaman: tujuan tidak boleh berkas yang sama dengan ZIP asli.
            if (zipAsli.getCanonicalPath().equals(tujuan.getCanonicalPath())) {
                return TeksUI.t("Tujuan ZIP perbaikan sama dengan ZIP asli.");
            }
        } catch (IOException ignored) {
        }
        Map<String, String> ganti = new LinkedHashMap<String, String>();
        for (int i = 0; i < perbaikan.size(); i++) {
            Perbaikan pb = perbaikan.get(i);
            String jalur = jalurAman(pb.jalur);
            if (jalur == null) continue;
            ganti.put(jalur, pb.isi);
        }
        if (ganti.isEmpty()) return TeksUI.t("Tidak ada berkas perbaikan yang aman untuk disimpan.");
        ZipFile zf = null;
        ZipOutputStream zos = null;
        boolean berhasil = false;
        try {
            if (tujuan.getParentFile() != null) tujuan.getParentFile().mkdirs();
            zf = new ZipFile(zipAsli);
            // Folder pembungkus paling atas (mis. "NamaProyek"), bila semua
            // entri berada di dalam satu folder (format Ekspor ZIP).
            String pembungkus = ArsipProyek.namaProyekDariIsi(zipAsli);
            Map<String, Boolean> entriAsli = new HashMap<String, Boolean>();
            Enumeration<? extends ZipEntry> semua = zf.entries();
            while (semua.hasMoreElements()) {
                entriAsli.put(semua.nextElement().getName(), Boolean.TRUE);
            }
            // Selesaikan tiap jalur perbaikan ke entri tujuan.
            Map<String, String> isiBaru = new LinkedHashMap<String, String>();
            for (Map.Entry<String, String> e : ganti.entrySet()) {
                isiBaru.put(selesaikanJalur(e.getKey(), entriAsli, pembungkus),
                        e.getValue());
            }
            zos = new ZipOutputStream(new BufferedOutputStream(
                    new FileOutputStream(tujuan)));
            Enumeration<? extends ZipEntry> entri = zf.entries();
            byte[] buf = new byte[16384];
            while (entri.hasMoreElements()) {
                ZipEntry lama = entri.nextElement();
                String nama = lama.getName();
                ZipEntry baru = new ZipEntry(nama);
                zos.putNextEntry(baru);
                if (isiBaru.containsKey(nama)) {
                    // Berkas yang AI perbaiki: tulis isi lengkap yang baru.
                    byte[] isi = isiBaru.get(nama).getBytes("UTF-8");
                    zos.write(isi, 0, isi.length);
                } else {
                    // Entri lain: salin byte demi byte, verbatim.
                    InputStream masuk = null;
                    try {
                        masuk = new BufferedInputStream(zf.getInputStream(lama));
                        int n;
                        while ((n = masuk.read(buf)) > 0) zos.write(buf, 0, n);
                    } finally {
                        if (masuk != null) masuk.close();
                    }
                }
                zos.closeEntry();
            }
            // Berkas baru dari AI (jalur yang belum ada di ZIP asli).
            for (Map.Entry<String, String> e : isiBaru.entrySet()) {
                if (entriAsli.containsKey(e.getKey())) continue;
                ZipEntry baru = new ZipEntry(e.getKey());
                zos.putNextEntry(baru);
                byte[] isi = e.getValue().getBytes("UTF-8");
                zos.write(isi, 0, isi.length);
                zos.closeEntry();
            }
            zos.finish();
            zos.close();
            zos = null;
            zf.close();
            zf = null;
            if (!tujuan.isFile() || tujuan.length() == 0) {
                return TeksUI.t("ZIP perbaikan gagal dibuat (berkas kosong).");
            }
            berhasil = true;
            return null;
        } catch (Exception e) {
            return TeksUI.t("Gagal menulis ZIP perbaikan: ") + e.getMessage();
        } finally {
            if (zos != null) {
                try {
                    zos.close();
                } catch (IOException ignored) {
                }
            }
            if (zf != null) {
                try {
                    zf.close();
                } catch (IOException ignored) {
                }
            }
            // Bila gagal di tengah jalan, jangan sisakan ZIP setengah jadi.
            if (!berhasil && tujuan != null && tujuan.exists()) tujuan.delete();
        }
    }
}
