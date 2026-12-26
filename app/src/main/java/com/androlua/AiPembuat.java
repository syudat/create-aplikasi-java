package com.androlua;

import java.util.Locale;

/**
 * "AI" Pembuat Aplikasi (Tahap 3D) — penganalisis deskripsi lokal.
 *
 * Bukan API berbayar dan bukan internet: deskripsi pengguna dicocokkan
 * dengan pola kata kunci (tanpa memperhatikan huruf besar/kecil) lalu
 * dipetakan ke template siap pakai yang sudah ada (TemplateProyek).
 * Bila tidak ada pola yang cocok, dibuat proyek kosong dan dijelaskan
 * dengan jujur — tidak pernah pura-pura mengerti.
 *
 * Murni Java (tanpa API Android) supaya bisa diuji ulang di JRE.
 * AiActivity memakai hasil analisis untuk benar-benar membuat proyek
 * lewat jembatan buatProyek + TemplateProyek.terapkan().
 *
 * Bagian bawah kelas ini (perintahOnline/uraiHasilOnline) adalah
 * jalur AI online: AiActivity mengirim perintahOnline ke provider
 * terpilih di Pengaturan AI bila kuncinya ada, mengurai jawabannya
 * di sini, lalu membuat proyek Java dan menulis MainActivity.java
 * dari AI. Bila kunci tidak ada, jaringan gagal, atau jawaban tidak
 * bisa dipakai, AiActivity jatuh kembali ke analisis template lokal
 * di atas dengan pesan alasan yang jelas.
 */
public class AiPembuat {

    /** Hasil analisis satu deskripsi. */
    public static class Hasil {
        /** Id template (atau "kosong" bila tidak ada pola yang cocok). */
        public final String templateId;
        /** Nama proyek yang disarankan. */
        public final String namaProyek;
        /** Jenis proyek template ("java", "kotlin", "html", "situs", "compose", "python"). */
        public final String tipe;
        /** Penjelasan untuk pengguna (dibacakan lewat TTS di AiActivity). */
        public final String penjelasan;
        /** true bila tidak ada pola yang cocok (proyek kosong). */
        public final boolean tanpaTemplate;

        public Hasil(String templateId, String namaProyek, String tipe,
                     String penjelasan, boolean tanpaTemplate) {
            this.templateId = templateId;
            this.namaProyek = namaProyek;
            this.tipe = tipe;
            this.penjelasan = penjelasan;
            this.tanpaTemplate = tanpaTemplate;
        }
    }

    /** Contoh deskripsi yang ditampilkan di layar (semuanya berfungsi). */
    public static final String[] CONTOH = {
        "aplikasi kalkulator sederhana",
        TeksUI.t("aplikasi catatan dengan tombol simpan"),
        "daftar tugas harian",
        "kalkulator web",
        "situs profil saya",
        "penghitung angka",
        "aplikasi hitung belanja",
        "jurnal harian saya",
    };

    /** Satu pola: {frasa kunci, id template}. Urutan = prioritas. */
    private static final String[][] POLA = {
        {"kalkulator web", "kalkulator-web"},
        {TeksUI.t("kalkulator di web"), "kalkulator-web"},
        {TeksUI.t("hitung di web"), "kalkulator-web"},
        {"kalkulator", "kalkulator"},
        {"hitung", "kalkulator"},
        {"tambah", "kalkulator"},
        {"kurang", "kalkulator"},
        {"kali", "kalkulator"},
        {"bagi", "kalkulator"},
        {"aritmetika", "kalkulator"},
        {"catatan", "catatan"},
        {"note", "catatan"},
        {"memo", "catatan"},
        {"jurnal", "catatan"},
        {"diari", "catatan"},
        {"tulis", "catatan"},
        {"simpan", "catatan"},
        {TeksUI.t("daftar tugas"), "tugas"},
        {"tugas", "tugas"},
        {"todo", "tugas"},
        {"to do", "tugas"},
        {"jadwal", "tugas"},
        {"pengingat", "tugas"},
        {TeksUI.t("daftar belanja"), "tugas"},
        {"belanja", "tugas"},
        {"penghitung", "penghitung"},
        {"counter", "penghitung"},
        {"hitung mundur", "penghitung"},
        {"profil", "profil"},
        {"portofolio", "profil"},
        {"biodata", "profil"},
        {TeksUI.t("tentang saya"), "profil"},
        {"situs", "profil"},
        {"website", "profil"},
        {"halaman web", "profil"},
        {"web", "profil"},
    };

    /** Kata yang dibuang saat mengambil nama proyek dari deskripsi. */
    private static final String[] KATA_BUANG = {
        "aplikasi", "aplikasi yang", "saya mau", "saya ingin", "buatkan",
        "tolong buatkan", "buatin", "bikin", "buat", "dengan", "tombol",
        "sederhana", "yang", "untuk", "dan", "saya", "aku", "mau", "ingin",
        "di", "ke", "dari", "sebuah", "satu", "punya", "ada",
    };

    /**
     * Menganalisis deskripsi. Tidak pernah mengembalikan null; bila tidak
     * ada pola yang cocok, templateId = "kosong" dan penjelasannya jujur.
     */
    public static Hasil analisis(String deskripsi) {
        String asli = deskripsi == null ? "" : deskripsi;
        String t = " " + normalisasi(asli) + " ";
        String templateId = null;
        for (int i = 0; i < POLA.length; i++) {
            if (t.indexOf(" " + POLA[i][0] + " ") >= 0) {
                templateId = POLA[i][1];
                break;
            }
        }
        if (templateId == null) {
            String nama = ambilNama(asli, null);
            if (nama.isEmpty()) nama = TeksUI.t("Aplikasi Saya");
            return new Hasil("kosong", nama, "java",
                    TeksUI.t("Saya belum punya template untuk \"") + asli.trim()
                    + TeksUI.t("\", jadi saya buatkan proyek kosong. Kamu bisa mengisi ")
                    + TeksUI.t("kodenya sendiri di editor."),
                    true);
        }
        TemplateProyek.Info info = TemplateProyek.cari(templateId);
        String nama = ambilNama(asli, templateId);
        if (nama.isEmpty()) {
            nama = info != null ? info.nama : TeksUI.t("Aplikasi Saya");
        }
        String tipe = info != null && info.tipe != null ? info.tipe : "java";
        String penjelasan = TeksUI.t("Saya buatkan proyek ")
                + (info != null ? info.nama : templateId)
                + " (" + labelTipe(tipe) + TeksUI.t(") dari deskripsimu. Kode awalnya ")
                + TeksUI.t("sudah jadi — tinggal dijalankan atau diubah di editor.");
        return new Hasil(templateId, nama, tipe, penjelasan, false);
    }

    /** Normalisasi: huruf kecil, spasi tunggal. */
    static String normalisasi(String s) {
        if (s == null) return "";
        String t = s.toLowerCase(new Locale("id", "ID")).trim();
        t = t.replaceAll("[\\s]+", " ");
        t = t.replaceAll("[.,!?]+$", "");
        return t;
    }

    /**
     * Mengambil nama proyek dari deskripsi: buang kata kunci template yang
     * cocok + kata umum, sisanya (maks. 3 kata) dijadikan nama.
     */
    private static String ambilNama(String deskripsi, String templateId) {
        String t = " " + normalisasi(deskripsi) + " ";
        // Buang frasa kunci template yang cocok.
        if (templateId != null) {
            for (int i = 0; i < POLA.length; i++) {
                if (templateId.equals(POLA[i][1])) {
                    t = t.replace(" " + POLA[i][0] + " ", " ");
                }
            }
        }
        for (int i = 0; i < KATA_BUANG.length; i++) {
            t = t.replace(" " + KATA_BUANG[i] + " ", " ");
        }
        // Buang kata kunci template lain yang tersisa (mis. "web" di
        // "kalkulator web" bila yang cocok "kalkulator").
        for (int i = 0; i < POLA.length; i++) {
            t = t.replace(" " + POLA[i][0] + " ", " ");
        }
        String[] kata = t.trim().split(" ");
        StringBuilder sb = new StringBuilder();
        int ambil = 0;
        for (int i = 0; i < kata.length && ambil < 3; i++) {
            if (kata[i].isEmpty()) continue;
            if (sb.length() > 0) sb.append(' ');
            sb.append(Character.toUpperCase(kata[i].charAt(0)));
            if (kata[i].length() > 1) sb.append(kata[i].substring(1));
            ambil++;
        }
        return sb.toString();
    }

    // ------------------------------------------------------ AI online
    // Perintah + pengurai hasil AI online (provider dari Pengaturan
    // AI, dipanggil AiActivity lewat ArsitekCetakBiru.
    // tanyaDenganCadangan). Murni Java supaya bisa diuji di JVM
    // dengan contoh teks, tanpa kunci asli.

    /** Hasil terstruktur dari AI online yang siap jadi proyek. */
    public static class HasilOnline {
        /** Nama proyek dari AI (sudah dibersihkan). */
        public final String namaProyek;
        /** Isi lengkap MainActivity.java dari AI. */
        public final String kodeMainActivity;
        /** Penjelasan singkat dari AI (boleh kosong). */
        public final String penjelasan;

        public HasilOnline(String namaProyek, String kodeMainActivity,
                           String penjelasan) {
            this.namaProyek = namaProyek;
            this.kodeMainActivity = kodeMainActivity;
            this.penjelasan = penjelasan == null ? "" : penjelasan;
        }
    }

    /**
     * Perintah ke AI online: minta nama proyek, penjelasan singkat,
     * dan satu berkas MainActivity.java lengkap dalam blok kode.
     * Batasan kode disesuaikan dengan proyek Java yang dibuat
     * BuatProyekHelper: satu Activity, antarmuka dibuat dari kode
     * (tanpa berkas layout/R), hanya android.* bawaan (tanpa
     * AndroidX dan pustaka luar), teks bahasa Indonesia, dan
     * contentDescription supaya terbaca TalkBack.
     */
    public static String perintahOnline(String deskripsi) {
        String d = deskripsi == null ? "" : deskripsi.trim();
        if (d.length() > 1000) d = d.substring(0, 1000);
        return "Buatkan aplikasi Android sederhana dari deskripsi berikut: " + d + "\n"
                + "Jawab HANYA dengan format berikut, tanpa penjelasan lain di luar format:\n"
                + "NAMA: <nama proyek singkat, maksimal 4 kata>\n"
                + "PENJELASAN: <satu kalimat bahasa Indonesia tentang aplikasi ini>\n"
                + "```java\n"
                + "<isi lengkap MainActivity.java>\n"
                + "```\n"
                + "Aturan kode MainActivity.java:\n"
                + "- Baris pertama: package com.buat.aplikasi;\n"
                + "- Satu kelas public class MainActivity extends android.app.Activity.\n"
                + "- Antarmuka dibuat seluruhnya dari kode di onCreate (LinearLayout, "
                + "TextView, Button, EditText, ScrollView seperlunya); jangan memakai "
                + "R.layout atau berkas sumber daya apa pun.\n"
                + "- Hanya memakai kelas android.* dan java.* bawaan; jangan memakai "
                + "AndroidX, AppCompat, atau pustaka luar.\n"
                + "- Semua teks antarmuka bahasa Indonesia dan tiap tombol/kotak edit "
                + "diberi contentDescription supaya terbaca pembaca layar TalkBack.\n"
                + "- Bila perlu menyimpan data, pakai SharedPreferences.\n"
                + "- Kode harus lengkap dan bisa dikompilasi apa adanya, tanpa potongan "
                + "yang dihilangkan.";
    }

    /**
     * Mengurai jawaban AI online menjadi nama proyek + kode
     * MainActivity.java. Mengembalikan null bila jawaban tidak bisa
     * dipakai (tidak ada blok kode berisi MainActivity yang utuh),
     * supaya pemanggil jatuh kembali ke template lokal dengan pesan
     * jujur. Nama cadangan dipakai bila AI tidak memberi nama.
     */
    public static HasilOnline uraiHasilOnline(String teks, String namaCadangan) {
        if (teks == null || teks.trim().isEmpty()) return null;
        String kode = ambilBlokKode(teks);
        if (kode == null) return null;
        kode = kode.trim();
        if (!kodeLayak(kode)) return null;
        String nama = bersihNamaProyek(ambilBarisBerawalan(teks, "NAMA:"));
        if (nama.isEmpty()) nama = bersihNamaProyek(namaCadangan);
        if (nama.isEmpty()) nama = TeksUI.t("Aplikasi Saya");
        String penjelasan = ambilBarisBerawalan(teks, "PENJELASAN:");
        penjelasan = penjelasan == null ? "" : penjelasan.trim();
        if (penjelasan.length() > 500) penjelasan = penjelasan.substring(0, 500);
        return new HasilOnline(nama, kode + "\n", penjelasan);
    }

    /**
     * Menyesuaikan baris package kode AI dengan paket proyek yang
     * benar-benar dibuat (diturunkan dari nama proyek unik).
     */
    public static String sesuaikanPaket(String kode, String paket) {
        if (kode == null) return "";
        if (paket == null || paket.trim().isEmpty()) return kode;
        String barisPaket = "package " + paket.trim() + ";";
        String hasil = kode.replaceFirst("(?m)^[ \\t]*package[ \\t]+[\\w.]+[ \\t]*;",
                java.util.regex.Matcher.quoteReplacement(barisPaket));
        if (hasil.equals(kode)) {
            hasil = barisPaket + "\n\n" + kode;
        }
        return hasil;
    }

    /** Blok kode ```java ... ``` pertama yang memuat MainActivity. */
    private static String ambilBlokKode(String teks) {
        int pos = 0;
        while (true) {
            int buka = teks.indexOf("```", pos);
            if (buka < 0) break;
            int awalBaris = teks.indexOf('\n', buka);
            if (awalBaris < 0) break;
            int tutup = teks.indexOf("```", awalBaris + 1);
            if (tutup < 0) break;
            String isi = teks.substring(awalBaris + 1, tutup);
            if (isi.contains("class MainActivity")) return isi;
            pos = tutup + 3;
        }
        // Tanpa blok kode: terima teks mentah yang jelas berisi kode.
        if (teks.contains("class MainActivity")) {
            int awal = teks.indexOf("package ");
            if (awal < 0) awal = teks.indexOf("import ");
            if (awal < 0) awal = teks.indexOf("public class MainActivity");
            if (awal >= 0) return teks.substring(awal);
        }
        return null;
    }

    /** Nilai baris "AWALAN: nilai" pertama (tidak peka huruf besar). */
    private static String ambilBarisBerawalan(String teks, String awalan) {
        String[] baris = teks.split("\n");
        for (int i = 0; i < baris.length; i++) {
            String b = baris[i].trim();
            if (b.length() >= awalan.length()
                    && b.substring(0, awalan.length()).equalsIgnoreCase(awalan)) {
                return b.substring(awalan.length()).trim();
            }
        }
        return null;
    }

    /** Nama proyek aman untuk nama folder: tanpa pemisah jalur. */
    private static String bersihNamaProyek(String nama) {
        if (nama == null) return "";
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < nama.length(); i++) {
            char c = nama.charAt(i);
            if (c == '/' || c == '\\' || c == ':' || c == '*' || c == '?'
                    || c == '"' || c == '<' || c == '>' || c == '|'
                    || Character.isISOControl(c)) {
                sb.append(' ');
            } else {
                sb.append(c);
            }
        }
        String hasil = sb.toString().replaceAll("[\\s]+", " ").trim();
        while (hasil.startsWith(".")) hasil = hasil.substring(1).trim();
        while (hasil.endsWith(".")) hasil = hasil.substring(0, hasil.length() - 1).trim();
        if (hasil.length() > 60) hasil = hasil.substring(0, 60).trim();
        return hasil;
    }

    /**
     * Kode layak jadi MainActivity.java proyek: memuat kelas
     * MainActivity yang mewarisi Activity bawaan (bukan AppCompat),
     * kurung kurawal seimbang di luar string/komentar, ukuran wajar.
     */
    private static boolean kodeLayak(String kode) {
        if (kode.length() < 100 || kode.length() > 120000) return false;
        if (!kode.contains("class MainActivity")) return false;
        if (kode.contains("AppCompatActivity")) return false;
        if (!kode.contains("extends Activity")
                && !kode.contains("extends android.app.Activity")) return false;
        int seimbang = 0;
        boolean dalamString = false;
        boolean dalamChar = false;
        boolean dalamKomentarBaris = false;
        boolean dalamKomentarBlok = false;
        for (int i = 0; i < kode.length(); i++) {
            char c = kode.charAt(i);
            char berikut = i + 1 < kode.length() ? kode.charAt(i + 1) : '\0';
            if (dalamKomentarBaris) {
                if (c == '\n') dalamKomentarBaris = false;
                continue;
            }
            if (dalamKomentarBlok) {
                if (c == '*' && berikut == '/') {
                    dalamKomentarBlok = false;
                    i++;
                }
                continue;
            }
            if (dalamString) {
                if (c == '\\') i++;
                else if (c == '"') dalamString = false;
                continue;
            }
            if (dalamChar) {
                if (c == '\\') i++;
                else if (c == '\'') dalamChar = false;
                continue;
            }
            if (c == '/' && berikut == '/') {
                dalamKomentarBaris = true;
                i++;
            } else if (c == '/' && berikut == '*') {
                dalamKomentarBlok = true;
                i++;
            } else if (c == '"') {
                dalamString = true;
            } else if (c == '\'') {
                dalamChar = true;
            } else if (c == '{') {
                seimbang++;
            } else if (c == '}') {
                seimbang--;
                if (seimbang < 0) return false;
            }
        }
        return seimbang == 0 && !dalamString && !dalamKomentarBlok;
    }

    private static String labelTipe(String tipe) {
        if ("html".equals(tipe)) return "HTML";
        if ("situs".equals(tipe)) return TeksUI.t("Situs Web");
        if ("java".equals(tipe)) return "Java";
        if ("kotlin".equals(tipe)) return "Kotlin";
        if ("compose".equals(tipe)) return "Compose";
        if ("python".equals(tipe)) return "Python";
        return tipe;
    }
}
