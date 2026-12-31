package com.androlua;

import com.tencent.mm.resourceproguard.InputParam;
import com.tencent.mm.resourceproguard.Main;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * Acak folder res APK hasil build (perintah Master Kausar
 * 2026-12-31): nama berkas XML/PNG/raw/audio dan nama string
 * values diacak menjadi awalan custom + kode acak berbeda-beda
 * (mis. KausarC3F2.xml, stringKausarF701) memakai AndResGuard
 * 1.2.23 (Apache-2.0, sumbernya dimasukkan terpatch di
 * com.tencent.mm supaya tidak System.exit / menjalankan program
 * luar di HP dan tidak perlu jar commons-io tambahan).
 *
 * Ini pengacakan NAMA, bukan enkripsi isi: isi teks string,
 * gambar, dan audio tetap sama dan tetap bisa dibaca orang yang
 * membongkar APK.
 *
 * Dijalankan Penandatangan sesudah APK rakitan dan sebelum tanda
 * tangan final. Kelas ini murni Java (tanpa Android) supaya bisa
 * diuji di komputer.
 */
public class AcakRes {

    /** Kunci SharedPreferences "pengaturan": acak res nyala/mati. */
    public static final String KUNCI_AKTIF = "acak_res";
    /** Kunci SharedPreferences "pengaturan": awalan nama acak. */
    public static final String KUNCI_NAMA = "acak_res_nama";
    /** Awalan bawaan bila nama kosong. */
    public static final String AWALAN_BAWAAN = "Jepot";

    /**
     * Tipe resource yang namanya dipertahankan: font (diminta
     * whitelist), id/attr/style/styleable (sering dirujuk nama
     * oleh kerangka/library). Berkas font tetap pindah folder
     * acak, nama berkasnya yang dipertahankan.
     */
    static final String[] TIPE_DIPERTAHANKAN = {
            "font", "id", "attr", "style", "styleable"};

    /**
     * Nama resource sistem yang dirujuk nama oleh SDK (selain
     * awalan google_/firebase_/gcm_ yang ditangani di
     * ARSCDecoder).
     */
    static final String[] NAMA_DIPERTAHANKAN = {
            "default_web_client_id", "project_id", "storage_bucket"};

    /**
     * Bersihkan awalan dari setelan pengguna: hanya huruf/angka,
     * diawali huruf, maksimal 20 aksara. Kosong/tidak sah
     * menjadi "Jepot".
     */
    public static String awalanBersih(String nama) {
        if (nama == null) return AWALAN_BAWAAN;
        StringBuilder b = new StringBuilder();
        for (int i = 0; i < nama.length() && b.length() < 20; i++) {
            char c = nama.charAt(i);
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')
                    || (b.length() > 0 && c >= '0' && c <= '9')) {
                b.append(c);
            }
        }
        return b.length() == 0 ? AWALAN_BAWAAN : b.toString();
    }

    /**
     * Acak nama resource APK belum-ditandatangani {@code masuk}
     * menjadi {@code keluar} (juga belum ditandatangani).
     * Melempar IOException dengan pesan jelas bila gagal; APK
     * masuk tidak diubah.
     */
    public static void proses(File masuk, File keluar, String awalan,
                              int minSdk) throws IOException {
        if (masuk == null || !masuk.isFile() || masuk.length() == 0) {
            throw new IOException("APK rakitan untuk diacak res-nya tidak ditemukan.");
        }
        String awalanPakai = awalanBersih(awalan);
        Map<String, Integer> entriMasuk = daftarEntri(masuk);
        if (!entriMasuk.containsKey("resources.arsc")) {
            throw new IOException("APK rakitan tidak punya resources.arsc, acak res dibatalkan.");
        }
        int dexMasuk = hitungDex(entriMasuk);

        File induk = keluar.getAbsoluteFile().getParentFile();
        if (induk != null) induk.mkdirs();
        File kerja = new File(induk, ".acak-res-kerja-"
                + Long.toHexString(System.nanoTime()));
        File folderKeluar = new File(kerja, "keluar");
        folderKeluar.mkdirs();
        try {
            File masukan = new File(kerja, "masukan.apk");
            salin(masuk, masukan);

            HashSet<String> dipertahankan = namaLiteralDex(masuk);
            for (String n : NAMA_DIPERTAHANKAN) dipertahankan.add(n);
            HashSet<String> tipe = new HashSet<String>();
            for (String t : TIPE_DIPERTAHANKAN) tipe.add(t);

            // Tanpa 7zip, tanpa tanda tangan alat ini (Penandatangan
            // menandatangani v1+v2 sesudahnya), tanpa compress
            // pattern: metode STORED/DEFLATED tiap entri dipertahankan
            // apa adanya, jadi .imy Chaquopy tetap STORED dan
            // resources.arsc tetap tidak terkompres.
            InputParam param = new InputParam.Builder()
                    .setUse7zip(false)
                    .setUseSign(false)
                    .setKeepRoot(false)
                    .setMergeDuplicatedRes(false)
                    .setWhiteList(new ArrayList<String>())
                    .setCompressFilePattern(new ArrayList<String>())
                    .setApkPath(masukan.getAbsolutePath())
                    .setOutBuilder(folderKeluar.getAbsolutePath())
                    .setMetaName("META-INF")
                    .setDigestAlg("SHA-256")
                    .setMinSDKVersion(minSdk)
                    .setTargetSDKVersion(36)
                    .setAwalanAcak(awalanPakai)
                    .setNamaDipertahankan(dipertahankan)
                    .setTipeDipertahankan(tipe)
                    .create();
            try {
                Main.gradleRun(param);
            } catch (Throwable e) {
                throw new IOException("Acak res gagal: " + pesan(e), e);
            }

            File hasil = new File(folderKeluar, "masukan_unsigned.apk");
            if (!hasil.isFile() || hasil.length() == 0) {
                throw new IOException("Acak res tidak menghasilkan APK.");
            }
            periksaHasil(hasil, entriMasuk, dexMasuk);
            salin(hasil, keluar);
        } finally {
            hapusRekursif(kerja);
        }
    }

    /**
     * Periksa APK hasil acak sebelum boleh ditandatangani:
     * manifest/arsc/dex lengkap, jumlah dex sama (satu dex bersih
     * tetap satu), dan aset Chaquopy .imy tetap STORED.
     */
    static void periksaHasil(File hasil, Map<String, Integer> entriMasuk,
                             int dexMasuk) throws IOException {
        Map<String, Integer> entri = daftarEntri(hasil);
        if (!entri.containsKey("AndroidManifest.xml")
                || !entri.containsKey("resources.arsc")
                || !entri.containsKey("classes.dex")) {
            throw new IOException("Hasil acak res tidak lengkap (manifest/arsc/dex).");
        }
        if (hitungDex(entri) != dexMasuk) {
            throw new IOException("Hasil acak res mengubah jumlah dex: "
                    + dexMasuk + " menjadi " + hitungDex(entri) + ".");
        }
        for (Map.Entry<String, Integer> e : entriMasuk.entrySet()) {
            String nama = e.getKey();
            if (nama.startsWith("assets/chaquopy/") && nama.endsWith(".imy")) {
                Integer metode = entri.get(nama);
                if (metode == null) {
                    throw new IOException("Hasil acak res menghilangkan " + nama + ".");
                }
                if (metode.intValue() != ZipEntry.STORED) {
                    throw new IOException("Hasil acak res mengompres " + nama
                            + ", harus STORED untuk Chaquopy.");
                }
            }
        }
    }

    static Map<String, Integer> daftarEntri(File apk) throws IOException {
        Map<String, Integer> hasil = new LinkedHashMap<String, Integer>();
        ZipFile zf = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.isDirectory()) hasil.put(e.getName(), e.getMethod());
            }
        } finally {
            zf.close();
        }
        return hasil;
    }

    static int hitungDex(Map<String, Integer> entri) {
        int n = 0;
        for (String nama : entri.keySet()) {
            if (nama.matches("classes[0-9]*\\.dex")) n++;
        }
        return n;
    }

    /**
     * Kumpulkan nama yang muncul sebagai literal teks di dex:
     * kode yang memakai getIdentifier("nama", "string", paket)
     * atau merujuk nama resource lewat teks akan tetap bekerja
     * karena nama itu dipertahankan. Nama yang disusun dinamis
     * (dipotong/digabung saat jalan) tidak terdeteksi.
     */
    static HashSet<String> namaLiteralDex(File apk) throws IOException {
        HashSet<String> hasil = new HashSet<String>();
        ZipFile zf = new ZipFile(apk);
        try {
            Enumeration<? extends ZipEntry> en = zf.entries();
            while (en.hasMoreElements()) {
                ZipEntry e = en.nextElement();
                if (!e.getName().matches("classes[0-9]*\\.dex")) continue;
                InputStream in = zf.getInputStream(e);
                byte[] data;
                try {
                    data = bacaSemua(in);
                } finally {
                    in.close();
                }
                kumpulLiteral(data, hasil);
            }
        } finally {
            zf.close();
        }
        return hasil;
    }

    /**
     * Kumpulkan string yang benar-benar dipakai sebagai literal
     * teks di kode dex (instruksi const-string/const-string/jumbo),
     * bukan nama field/kelas: tabel string dex juga berisi nama
     * field R (mis. activity_main) dan itu tidak boleh membuat
     * semua nama resource dipertahankan. Yang dipertahankan hanya
     * nama yang muncul sebagai teks, mis. argumen getIdentifier.
     * Pemindaian pola opcode bisa sesekali salah positif pada data
     * operand; akibatnya hanya satu nama ekstra dipertahankan.
     */
    static void kumpulLiteral(byte[] data, HashSet<String> hasil) {
        if (data.length < 0x40) return;
        int jumlah = bacaIntLE(data, 0x38);
        int offsetTabel = bacaIntLE(data, 0x3c);
        if (jumlah < 0 || offsetTabel < 0
                || offsetTabel + jumlah * 4 > data.length) return;
        String[] semua = new String[jumlah];
        for (int i = 0; i < jumlah; i++) {
            int pos = bacaIntLE(data, offsetTabel + i * 4);
            if (pos < 0 || pos >= data.length) continue;
            while (pos < data.length && (data[pos] & 0x80) != 0) pos++;
            pos++;
            StringBuilder teks = new StringBuilder();
            while (pos < data.length && data[pos] != 0) {
                teks.append((char) (data[pos] & 0xff));
                pos++;
            }
            semua[i] = teks.toString();
        }
        for (int pos = 0; pos + 4 <= data.length; pos += 2) {
            int unit = (data[pos] & 0xff) | ((data[pos + 1] & 0xff) << 8);
            int indeks = -1;
            if ((unit & 0xff) == 0x1a) {   // const-string (byte atas = register)
                indeks = (data[pos + 2] & 0xff) | ((data[pos + 3] & 0xff) << 8);
            } else if ((unit & 0xff) == 0x1b && pos + 6 <= data.length) { // jumbo
                indeks = bacaIntLE(data, pos + 2);
            }
            if (indeks >= 0 && indeks < jumlah && semua[indeks] != null) {
                kumpulToken(semua[indeks], hasil);
            }
        }
    }

    private static int bacaIntLE(byte[] d, int pos) {
        return (d[pos] & 0xff) | ((d[pos + 1] & 0xff) << 8)
                | ((d[pos + 2] & 0xff) << 16) | ((d[pos + 3] & 0xff) << 24);
    }

    static void kumpulToken(String teks, HashSet<String> hasil) {
        StringBuilder token = new StringBuilder();
        for (int i = 0; i <= teks.length(); i++) {
            char c = i < teks.length() ? teks.charAt(i) : 0;
            boolean aksaraNama = (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '_' || c == '.';
            if (aksaraNama) {
                token.append(c);
            } else {
                if (token.length() >= 2 && token.length() <= 80) {
                    String t = token.toString();
                    char awal = t.charAt(0);
                    if (awal >= 'a' && awal <= 'z') {
                        hasil.add(t);
                        hasil.add(t.replace('.', '_'));
                        int titik = t.lastIndexOf('.');
                        if (titik > 0 && titik < t.length() - 1) {
                            hasil.add(t.substring(titik + 1));
                        }
                    }
                }
                token.setLength(0);
            }
        }
    }

    private static String pesan(Throwable e) {
        String m = e.getMessage();
        if (m == null || m.length() == 0) m = e.getClass().getSimpleName();
        Throwable sebab = e.getCause();
        if (sebab != null && sebab.getMessage() != null
                && !m.contains(sebab.getMessage())) {
            m += " (" + sebab.getMessage() + ")";
        }
        return m;
    }

    private static byte[] bacaSemua(InputStream in) throws IOException {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        byte[] buf = new byte[16384];
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static void salin(File dari, File ke) throws IOException {
        File induk = ke.getAbsoluteFile().getParentFile();
        if (induk != null) induk.mkdirs();
        FileInputStream in = new FileInputStream(dari);
        try {
            FileOutputStream out = new FileOutputStream(ke);
            try {
                byte[] buf = new byte[65536];
                int n;
                while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            } finally {
                out.close();
            }
        } finally {
            in.close();
        }
    }

    private static void hapusRekursif(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] isi = f.listFiles();
            if (isi != null) {
                for (File anak : isi) hapusRekursif(anak);
            }
        }
        f.delete();
    }

    /** Ringkasan awalan untuk log, mis. untuk laporan build. */
    public static String ringkasan(String awalan) {
        return String.format(Locale.US, "acak res awalan %s", awalanBersih(awalan));
    }
}
