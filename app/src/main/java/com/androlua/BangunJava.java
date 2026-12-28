package com.androlua;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.lang.reflect.Method;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

/**
 * Mengompilasi proyek jenis "java" di perangkat (offline), tanpa Termux/JDK luar:
 * ECJ (Eclipse Compiler for Java) mengompilasi .java -> .class, lalu R8/D8 mengemasnya
 * menjadi classes.dex tambahan, yang kemudian digabung ke dalam APK kerangka oleh
 * BangunLokal (lihat parameter dexTambahan pada rakit()/jalankan()).
 *
 * ECJ dan D8 TIDAK dijadikan dependensi Gradle aplikasi ini (supaya tidak ikut
 * membengkakkan classes.dex milik aplikasi ini sendiri, yang dipakai ulang sebagai
 * kerangka APK hasil build). Keduanya disimpan sebagai aset biasa yang SUDAH di-dex
 * sebelumnya (assets/alat/ecj-dex.jar, assets/alat/r8-dex.jar) dan dimuat saat
 * dibutuhkan saja memakai DexClassLoader, dipanggil lewat refleksi.
 *
 * Konvensi V1: proyek Java harus punya persis satu kelas yang menjadi Activity
 * peluncur, bernama "<packagename>.MainActivity", turunan android.app.Activity.
 */
public class BangunJava {

    public interface Listener {
        void onEvent(int type, String msg);
    }

    public static final int PROGRESS = 0, SUCCESS = 1, FAILED = 2;

    private final Context ctx;
    private final File projectDir;
    /** Berkas .java tambahan untuk ECJ (mis. R.java hasil aapt2, lihat BangunLokal);
     *  tidak disimpan di folder proyek, jadi tidak ikut terkumpul oleh kumpulJava. */
    private final List<File> sumberTambahan;
    /** Jar tambahan di classpath ECJ (mis. chaquopy_java.jar untuk proyek Python)
     *  dan sebagai masukan program D8 (kelas-kelasnya ikut di-dex). Null = tidak ada. */
    private final List<File> pustakaTambahan;
    /** Mode R8 bersih untuk proyek Python (struktur Lite): ECJ .class ->
     *  R8 --release menjadi satu classes.dex, tanpa digabung ke dex
     *  kerangka Plus. Null/false = jalur D8 lama untuk tipe lain. */
    private final boolean modeR8Python;
    private final String paketProyek;
    private final File aturanAapt;
    private final boolean antiTamper;
    private final int minApi;
    private final Listener listener;
    private final boolean langsung;
    private final KeadaanBangun.TokenBatal tokenBatal;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final StringBuilder log = new StringBuilder();

    /** Ringkasan kompilasi terakhir (daftar berkas .java yang dikompilasi ECJ),
     *  supaya BangunLokal bisa menulisnya ke log-build.txt dan pengguna bisa
     *  memastikan semua berkas di paketnya ikut di-build, bukan hanya
     *  MainActivity. */
    private static volatile String ringkasanTerakhir = "";

    static String ringkasanKompilasiTerakhir() {
        return ringkasanTerakhir;
    }

    private BangunJava(Context ctx, File projectDir, Listener l) {
        this(ctx, projectDir, l, null, null, false, null, null, false, false, null, 21);
    }

    private BangunJava(Context ctx, File projectDir, Listener l,
                       boolean langsung, KeadaanBangun.TokenBatal tokenBatal) {
        this(ctx, projectDir, l, null, null, false, null, null, false, langsung, tokenBatal, 21);
    }

    private BangunJava(Context ctx, File projectDir, Listener l, List<File> sumberTambahan,
                       boolean langsung, KeadaanBangun.TokenBatal tokenBatal) {
        this(ctx, projectDir, l, sumberTambahan, null, false, null, null, false, langsung, tokenBatal, 21);
    }

    private BangunJava(Context ctx, File projectDir, Listener l, List<File> sumberTambahan,
                       List<File> pustakaTambahan, boolean modeR8Python, String paketProyek,
                       File aturanAapt, boolean antiTamper, boolean langsung,
                       KeadaanBangun.TokenBatal tokenBatal, int minApi) {
        this.ctx = ctx.getApplicationContext();
        this.projectDir = projectDir;
        this.listener = l;
        this.langsung = langsung;
        this.tokenBatal = tokenBatal;
        this.sumberTambahan = sumberTambahan;
        this.pustakaTambahan = pustakaTambahan;
        this.modeR8Python = modeR8Python;
        this.paketProyek = paketProyek;
        this.aturanAapt = aturanAapt;
        this.antiTamper = antiTamper;
        this.minApi = minApi;
    }

    private BangunJava(Context ctx, File projectDir, Listener l, List<File> sumberTambahan) {
        this(ctx, projectDir, l, sumberTambahan, null);
    }

    private BangunJava(Context ctx, File projectDir, Listener l, List<File> sumberTambahan,
                       List<File> pustakaTambahan) {
        this(ctx, projectDir, l, sumberTambahan, pustakaTambahan, false, null, null, false);
    }

    private BangunJava(Context ctx, File projectDir, Listener l, List<File> sumberTambahan,
                       List<File> pustakaTambahan, boolean modeR8Python, String paketProyek,
                       File aturanAapt, boolean antiTamper) {
        this(ctx, projectDir, l, sumberTambahan, pustakaTambahan, modeR8Python,
                paketProyek, aturanAapt, antiTamper, false, null, 21);
    }

    public static void bangun(final Context ctx, final String projectDir, final Listener l) {
        final BangunJava b = new BangunJava(ctx, new File(projectDir), l);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    R8Bersih.Hasil dex = b.jalankan();
                    b.kirimDex(dex.dex.get(0));
                } catch (Throwable e) {
                    String pesan = e.getMessage();
                    if (pesan == null && e.getCause() != null) pesan = e.getCause().toString();
                    b.kirim(FAILED, TeksUI.t("Gagal: ") + pesan);
                }
            }
        }, "BangunJava").start();
    }

    /** Dipakai BangunLokal (sinkron, di thread sendiri): kompilasi .java -> dex tanpa UI progress. */
    static R8Bersih.Hasil kompilasiUntukRakit(Context ctx, File projectDir) throws Exception {
        return new BangunJava(ctx, projectDir, null).jalankan();
    }

    /** Sama seperti di atas, ditambah berkas .java hasil aapt2 (R.java) supaya
     *  kode proyek yang memakai R.layout / R.string bisa dikompilasi ECJ. */
    static R8Bersih.Hasil kompilasiUntukRakit(Context ctx, File projectDir, List<File> sumberTambahan) throws Exception {
        return new BangunJava(ctx, projectDir, null, sumberTambahan).jalankan();
    }

    static R8Bersih.Hasil kompilasiUntukRakit(Context ctx, File projectDir, List<File> sumberTambahan,
                                      Listener listener, KeadaanBangun.TokenBatal tokenBatal)
            throws Exception {
        return new BangunJava(ctx, projectDir, listener, sumberTambahan, true, tokenBatal).jalankan();
    }

    /** Kompilasi bersih semua tipe Java/HTML/Situs Web: ECJ lalu R8
     *  shrink/obfuscate satu classes.dex, tanpa kerangka Plus. */
    static R8Bersih.Hasil kompilasiBersih(Context ctx, File projectDir, List<File> sumberTambahan,
                                          String paketProyek, File aturanAapt, boolean antiTamper,
                                          int minApi, Listener listener,
                                          KeadaanBangun.TokenBatal tokenBatal) throws Exception {
        return new BangunJava(ctx, projectDir, listener, sumberTambahan, null,
                false, paketProyek, aturanAapt, antiTamper, true, tokenBatal, minApi).jalankan();
    }

    /** Kompilasi proyek Python (Chaquopy): seperti kompilasiUntukRakit, tapi
     *  pustakaTambahan (mis. chaquopy_java.jar) ikut di classpath ECJ — supaya
     *  host MainActivity yang mengimpor com.chaquo.python.* bisa dikompilasi —
     *  dan kelas-kelasnya ikut di-dex oleh D8, supaya runtime Chaquopy ada di
     *  APK hasil. Dipakai BangunPython (lihat BangunLokal.java). */
    static R8Bersih.Hasil kompilasiUntukRakitPython(Context ctx, File projectDir, List<File> sumberTambahan,
                                            List<File> pustakaTambahan, String paketProyek,
                                            File aturanAapt, boolean antiTamper) throws Exception {
        return new BangunJava(ctx, projectDir, null, sumberTambahan, pustakaTambahan,
                true, paketProyek, aturanAapt, antiTamper, false, null, 24).jalankan();
    }

    static R8Bersih.Hasil kompilasiUntukRakitPython(Context ctx, File projectDir, List<File> sumberTambahan,
                                            List<File> pustakaTambahan, String paketProyek,
                                            File aturanAapt, boolean antiTamper,
                                            Listener listener, KeadaanBangun.TokenBatal tokenBatal)
            throws Exception {
        return new BangunJava(ctx, projectDir, listener, sumberTambahan, pustakaTambahan,
                true, paketProyek, aturanAapt, antiTamper, true, tokenBatal, 24).jalankan();
    }

    private void kirim(final int type, final String msg) {
        if (listener == null) return;
        if (langsung) {
            listener.onEvent(type, msg);
            return;
        }
        main.post(new Runnable() {
            @Override
            public void run() {
                listener.onEvent(type, msg);
            }
        });
    }

    // Build dex berhasil: BangunLokal yang akan merakit APK-nya.
    private File hasilDex;

    private void kirimDex(byte[] dex) throws IOException {
        File f = new File(ctx.getCacheDir(), "bangun-java/hasil.dex");
        f.getParentFile().mkdirs();
        FileOutputStream o = new FileOutputStream(f);
        o.write(dex);
        o.close();
        hasilDex = f;
        kirim(SUCCESS, f.getPath());
    }

    // ------------------------------------------------------------------ alur utama

    private R8Bersih.Hasil jalankan() throws Exception {
        if (tokenBatal != null) tokenBatal.periksa();
        if (!new File(ctx.getApplicationInfo().nativeLibraryDir).isDirectory())
            throw new IOException(TeksUI.t("Direktori native tidak ditemukan"));

        kirim(PROGRESS, TeksUI.t("Menyiapkan compiler Java (ECJ + D8)..."));
        File cache = new File(ctx.getCacheDir(), "bangun-java");
        hapus(cache);
        cache.mkdirs();
        File odex = new File(cache, "odex");
        odex.mkdirs();

        File ecjJar = ekstrakAset("alat/ecj-dex.jar", new File(cache, "ecj-dex.jar"));
        File stubJar = ekstrakAset("alat/javax-stub-dex.jar", new File(cache, "javax-stub-dex.jar"));
        File r8Jar = ekstrakAset("alat/r8-dex.jar", new File(cache, "r8-dex.jar"));
        File androidJar = ekstrakAset("alat/android-full.jar", new File(cache, "android-full.jar"));

        ClassLoader induk = BangunJava.class.getClassLoader();
        // ECJ butuh javax.lang.model.SourceVersion yang tidak ada di Android;
        // stub minimalnya ada di javax-stub-dex.jar, dimuat bersama ecj-dex.jar.
        Object eclCl = buatDexClassLoader(ecjJar.getPath() + File.pathSeparator + stubJar.getPath(), odex, induk);

        // 1) kumpulkan berkas .java proyek (SEMUA .java di seluruh folder
        // proyek, bukan hanya MainActivity: kumpulJava menelusuri rekursif
        // dan hanya melewati folder bin/)
        List<File> javaFiles = new ArrayList<File>();
        ringkasanTerakhir = "";
        kumpulJava(projectDir, javaFiles);
        // Perbaikan otomatis proyek game lama: template kuis/tebak
        // angka pernah diterjemahkan sampai nama variabelnya ikut
        // berubah (ANSWER/button/questions) padahal field-nya tetap
        // Indonesia, sehingga ECJ gagal. Berkas proyek Master tidak
        // diubah; salinan sementara di cache yang diperbaiki.
        for (int i = 0; i < javaFiles.size(); i++) {
            File f = javaFiles.get(i);
            try {
                String isi = new String(bacaBerkas(f), "UTF-8");
                if (isi.contains("JAWABAN") && isi.contains("ANSWER[")) {
                    String perbaiki = isi
                            .replace("ANSWER[number - 1]", "JAWABAN[nomor - 1]")
                            .replace("button[i].setText(\"Play Again\")",
                                    "tombol[i].setText(\"Main Lagi\")")
                            .replace("questions.setText(\"Quiz finished. Your score \" + score + \" from \" + NUMBER_QUESTIONS",
                                    "soal.setText(\"Kuis selesai. Skormu \" + skor + \" dari \" + JUMLAH_SOAL")
                            .replace("status.setText(\"Incorrect. Correct answer: \"",
                                    "status.setText(\"Salah. Jawaban benar: \"");
                    File salinan = new File(cache, "perbaikan-" + f.getName());
                    tulisBerkas(salinan, perbaiki.getBytes("UTF-8"));
                    javaFiles.set(i, salinan);
                }
            } catch (Throwable ignored) {
            }
        }
        int jumlahR = sumberTambahan == null ? 0 : sumberTambahan.size();
        if (sumberTambahan != null) javaFiles.addAll(sumberTambahan);
        if (javaFiles.isEmpty())
            throw new IOException(TeksUI.t("Tidak ada berkas .java di proyek ini"));

        // Catat daftar berkas proyek yang dikompilasi supaya BangunLokal bisa
        // menulisnya ke log-build.txt (pengguna bisa memastikan berkas di
        // samping MainActivity ikut di-build).
        int jumlahProyek = javaFiles.size() - jumlahR;
        StringBuilder ringkasan = new StringBuilder();
        ringkasan.append(TeksUI.t("Berkas .java proyek yang dikompilasi ECJ (")).append(jumlahProyek).append(")");
        if (jumlahR > 0) ringkasan.append(" + ").append(jumlahR).append(TeksUI.t(" R.java hasil aapt2"));
        ringkasan.append(":\n");
        String akar = projectDir.getAbsolutePath();
        for (int i = 0; i < jumlahProyek; i++) {
            String p = javaFiles.get(i).getAbsolutePath();
            if (p.startsWith(akar)) p = p.substring(akar.length() + 1);
            ringkasan.append("  - ").append(p).append('\n');
        }
        ringkasanTerakhir = ringkasan.toString();

        File classesOut = new File(cache, "classes");
        classesOut.mkdirs();

        // 2) kompilasi dengan ECJ
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Mengompilasi ") + javaFiles.size() + TeksUI.t(" berkas .java (ECJ)..."));
        List<String> args = new ArrayList<String>();
        args.add("-nowarn");
        // -proc:none: matikan annotation processing. Tanpa ini ECJ memuat
        // javax.annotation.processing.* (RoundEnvironment dll.) yang juga
        // tidak ada di Android, dan kompilasi gagal sebelum mulai.
        args.add("-proc:none");
        args.add("-source");
        args.add("1.8");
        args.add("-target");
        args.add("1.8");
        args.add("-cp");
        // Classpath ECJ: android.jar + pustaka tambahan (mis. chaquopy_java.jar
        // untuk proyek Python, supaya impor com.chaquo.python.* teratasi).
        StringBuilder cp = new StringBuilder(androidJar.getPath());
        if (pustakaTambahan != null) {
            for (File lib : pustakaTambahan) {
                if (lib != null && lib.isFile()) cp.append(File.pathSeparator).append(lib.getPath());
            }
        }
        // Host minimal Python bersih (FileProvider + Perisai anti tamper):
        // ikut classpath ECJ dan masukan program R8, supaya manifest hasil
        // tidak mereferensi kelas kerangka Plus yang tidak ikut.
        File hostJar = ekstrakAset("alat/host-python.jar", new File(cache, "host-python.jar"));
        cp.append(File.pathSeparator).append(hostJar.getPath());
        args.add(cp.toString());
        args.add("-d");
        args.add(classesOut.getPath());
        for (File f : javaFiles) args.add(f.getPath());

        Class<?> cBatch = loadClass(eclCl, "org.eclipse.jdt.core.compiler.batch.BatchCompiler");
        Class<?> cProgress = loadClass(eclCl, "org.eclipse.jdt.core.compiler.CompilationProgress");
        Method mCompile = cBatch.getMethod("compile", String[].class, PrintWriter.class, PrintWriter.class, cProgress);
        StringWriter outSw = new StringWriter(), errSw = new StringWriter();
        PrintWriter outPw = new PrintWriter(outSw), errPw = new PrintWriter(errSw);
        boolean ok;
        try {
            ok = (Boolean) mCompile.invoke(null, (Object) args.toArray(new String[0]), outPw, errPw, null);
        } catch (java.lang.reflect.InvocationTargetException ite) {
            // mCompile.invoke membungkus error ECJ di InvocationTargetException;
            // lempar penyebab aslinya supaya BangunLokal mencatatnya di
            // log-build.txt (lihat tulisRantaiPenyebab di BangunLokal).
            Throwable penyebab = ite.getCause();
            if (penyebab != null) {
                log.append(TeksUI.t("Disebabkan oleh: ")).append(penyebab).append('\n');
                for (StackTraceElement s : penyebab.getStackTrace()) {
                    log.append(TeksUI.t("    di ")).append(s).append('\n');
                }
                if (penyebab instanceof Exception) throw (Exception) penyebab;
                if (penyebab instanceof Error) throw (Error) penyebab;
            }
            throw ite;
        }
        outPw.flush();
        errPw.flush();
        log.append(outSw).append(errSw);
        if (!ok)
            throw new IOException(TeksUI.t("Kompilasi Java gagal:") + "\n" + errSw + (outSw.getBuffer().length() > 0 ? "\n" + outSw : ""));

        // 3) R8 bersih untuk semua tipe: shrink + obfuscate menjadi
        // classes.dex, tanpa digabung ke kerangka Plus. R proyek ikut
        // R8 dan ter-shrink sendiri (konstanta sudah di-inline ECJ).
        List<File> classFiles = new ArrayList<File>();
        kumpulBerakhiran(classesOut, ".class", classFiles);
        if (classFiles.isEmpty()) throw new IOException(TeksUI.t("ECJ tidak menghasilkan berkas .class"));
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Mengompilasi DEX (R8) dari ") + classFiles.size()
                + TeksUI.t(" berkas .class..."));
        R8Bersih.Opsi opsi = new R8Bersih.Opsi();
        opsi.cache = cache;
        opsi.androidJar = androidJar;
        opsi.classFiles = classFiles;
        if (pustakaTambahan != null) opsi.programJars.addAll(pustakaTambahan);
        opsi.minApi = minApi;
        opsi.paketProyek = paketProyek;
        opsi.aturanAapt = aturanAapt;
        opsi.projectDir = projectDir;
        opsi.antiTamper = antiTamper;
        opsi.chaquopy = modeR8Python;
        R8Bersih.Hasil hasil = R8Bersih.jalankan(ctx, opsi);
        if (tokenBatal != null) tokenBatal.periksa();
        long totalDex = 0;
        for (byte[] d : hasil.dex) totalDex += d.length;
        kirim(PROGRESS, TeksUI.t("Kompilasi Java selesai (") + totalDex + TeksUI.t(" bita dex)."));
        return hasil;
    }

    // ------------------------------------------------------------------ util

    private static Object buatDexClassLoader(File jar, File odex, ClassLoader induk) throws Exception {
        return buatDexClassLoader(jar.getPath(), odex, induk);
    }

    private static Object buatDexClassLoader(String dexPath, File odex, ClassLoader induk) throws Exception {
        Class<?> c = Class.forName("dalvik.system.DexClassLoader");
        return c.getConstructor(String.class, String.class, String.class, ClassLoader.class)
                .newInstance(dexPath, odex.getPath(), null, induk);
    }

    private static Class<?> loadClass(Object dexClassLoader, String nama) throws Exception {
        Method m = dexClassLoader.getClass().getMethod("loadClass", String.class);
        return (Class<?>) m.invoke(dexClassLoader, nama);
    }

    private static void kumpulJava(File dir, List<File> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) {
                if (f.getName().equals("bin")) continue;
                kumpulJava(f, out);
            } else if (f.getName().endsWith(".java")) {
                out.add(f);
            }
        }
    }

    private static void kumpulBerakhiran(File dir, String akhiran, List<File> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) kumpulBerakhiran(f, akhiran, out);
            else if (f.getName().endsWith(akhiran)) out.add(f);
        }
    }

    private static byte[] bacaBerkas(File f) throws IOException {
        java.io.FileInputStream in = new java.io.FileInputStream(f);
        try {
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
            return out.toByteArray();
        } finally {
            in.close();
        }
    }

    private static void tulisBerkas(File f, byte[] data) throws IOException {
        java.io.FileOutputStream o = new java.io.FileOutputStream(f);
        try {
            o.write(data);
        } finally {
            o.close();
        }
    }

    private File ekstrakAset(String nama, File tujuan) throws IOException {
        if (tujuan.isFile()) return tujuan; // sudah diekstrak sebelumnya di sesi/cache ini
        InputStream in = ctx.getAssets().open(nama);
        FileOutputStream o = new FileOutputStream(tujuan);
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) != -1) o.write(buf, 0, n);
        o.close();
        in.close();
        return tujuan;
    }

    private static void hapus(File f) {
        if (f == null || !f.exists()) return;
        if (f.isDirectory()) {
            File[] fs = f.listFiles();
            if (fs != null) for (File c : fs) hapus(c);
        }
        //noinspection ResultOfMethodCallIgnored
        f.delete();
    }
}
