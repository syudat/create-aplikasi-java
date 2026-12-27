package com.androlua;

import android.content.Context;
import android.os.Environment;
import android.util.Base64;
import com.androlua.TemplateDasar.Param;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.Charset;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;

/**
 * Pembuat proyek baru.
 * Menghasilkan folder + berkas proyek untuk tipe Java, Kotlin,
 * HTML, Situs Web, Compose, dan Python.
 * Mengembalikan "OK:&lt;folder&gt;" bila berhasil, "GAGAL:&lt;pesan&gt;" bila gagal.
 */
public class BuatProyek {

    /** PNG 1x1 transparan untuk icon.png bawaan. */
    public static final String PNG_1X1_B64 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";

    /** Aksara kata sandi lisensi (tanpa huruf yang mudah tertukar). */
    private static final String AKSARA_SEED =
            "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnopqrstuvwxyz23456789";

    /** Folder proyek bawaan: Download/project (tanpa konteks). */
    public static File folderProyek() {
        return FolderProyek.bawaan();
    }

    /** Folder proyek aktif menurut Pengaturan (bawaan Download/project). */
    public static File folderProyek(Context ctx) {
        return FolderProyek.folder(ctx);
    }

    /** Buat kata sandi proyek acak 16 karakter (lisensi). */
    public static String buatSeed() {
        Random acak = new Random(System.currentTimeMillis());
        StringBuilder b = new StringBuilder(16);
        for (int i = 0; i < 16; i++) {
            b.append(AKSARA_SEED.charAt(acak.nextInt(AKSARA_SEED.length())));
        }
        return b.toString();
    }

    /** Nama paket -> jalur folder (titik jadi garis miring). */
    public static String jalurPaket(String pkg) {
        return pkg.replace(".", "/");
    }

    /** Tulis berkas teks (UTF-8), buat folder induk bila perlu. */
    private static boolean tulisTeks(File dasar, String rel, String isi, StringBuilder galat) {
        File f = new File(dasar, rel);
        File induk = f.getParentFile();
        if (induk != null && !induk.exists() && !induk.mkdirs()) {
            galat.append(TeksUI.t("gagal membuat folder ")).append(induk.getAbsolutePath());
            return false;
        }
        Writer w = null;
        try {
            w = new OutputStreamWriter(new FileOutputStream(f), Charset.forName("UTF-8"));
            w.write(isi);
            w.flush();
            return true;
        } catch (Throwable t) {
            galat.append(t.getMessage());
            return false;
        } finally {
            if (w != null) {
                try { w.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /** Tulis berkas biner, buat folder induk bila perlu. */
    private static boolean tulisBiner(File dasar, String rel, byte[] isi, StringBuilder galat) {
        File f = new File(dasar, rel);
        File induk = f.getParentFile();
        if (induk != null && !induk.exists() && !induk.mkdirs()) {
            galat.append(TeksUI.t("gagal membuat folder ")).append(induk.getAbsolutePath());
            return false;
        }
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(f);
            out.write(isi);
            out.flush();
            return true;
        } catch (Throwable t) {
            galat.append(t.getMessage());
            return false;
        } finally {
            if (out != null) {
                try { out.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /** Satu berkas proyek: jalur relatif + isi (teks atau biner). */
    private static class Berkas {
        final String rel;
        final String teks;
        final byte[] biner;
        Berkas(String rel, String teks) { this.rel = rel; this.teks = teks; this.biner = null; }
        Berkas(String rel, byte[] biner) { this.rel = rel; this.teks = null; this.biner = biner; }
    }

    /**
     * Buat proyek baru dari parameter. Tipe harus java/kotlin/html/situs/
     * compose/python. Kembalikan "OK:&lt;folder&gt;" atau "GAGAL:&lt;pesan&gt;".
     */
    public static String buat(Param p, File akar) {
        return buat(p, akar, null, null);
    }

    /**
     * Buat proyek baru; fontTemplate/ikonTemplate adalah berkas template
     * Lite (assets/alat/template_font.ttf dan template_icon.png) untuk
     * struktur proyek Python bersih. Boleh null (tanpa konteks Android):
     * proyek Python tetap dibuat, hanya tanpa font dan ikon 1x1.
     */
    public static String buat(Param p, File akar, byte[] fontTemplate,
                              byte[] ikonTemplate) {
        File dir = new File(akar, p.name);
        if (dir.exists()) {
            return TeksUI.t("GAGAL:Proyek dengan nama \"") + p.name + TeksUI.t("\" sudah ada.");
        }
        if (!dir.mkdirs()) {
            return TeksUI.t("GAGAL:Gagal membuat folder. Pastikan izin penyimpanan sudah aktif.");
        }
        // Lisensi: buat kata sandi proyek acak SEBELUM templateInit dipanggil.
        if (p.lisensi) {
            p.seed = buatSeed();
        }
        String tipe = p.tipe != null ? p.tipe : "java";
        String pkgPath = jalurPaket(p.packageName);
        List<Berkas> files = new ArrayList<Berkas>();
        files.add(new Berkas("init.lua", TemplateDasar.templateInit(p)));
        // Berkas res standar, sama untuk HTML/Situs Web/Java/Kotlin/Compose.
        List<Berkas> resFiles = new ArrayList<Berkas>();
        resFiles.add(new Berkas("app/src/main/res/layout/activity_main.xml",
                TemplateDasar.templateResLayout(p)));
        resFiles.add(new Berkas("app/src/main/res/values/strings.xml",
                TemplateDasar.templateResStrings(p)));
        resFiles.add(new Berkas("app/src/main/res/values/styles.xml",
                TemplateDasar.templateResStyles(p)));
        byte[] ikon = Base64.decode(PNG_1X1_B64, Base64.DEFAULT);
        resFiles.add(new Berkas("app/src/main/res/drawable/icon.png", ikon));
        // Skrip HTML kustom dari formulir (hanya HTML/Situs Web).
        String skripHtml = null;
        if (p.skripHtml != null && !p.skripHtml.trim().isEmpty()) {
            skripHtml = p.skripHtml;
        }
        String manifest = TemplateDasar.templateAndroidManifest(p, p.packageName + ".MainActivity");
        if ("html".equals(tipe)) {
            files.add(new Berkas("app/src/main/AndroidManifest.xml", manifest));
            files.addAll(resFiles);
            if (p.lisensi) {
                files.add(new Berkas("app/src/main/java/" + pkgPath + "/Lisensi.java",
                        TemplateDasar.templateLisensiJava(p)));
            }
            files.add(new Berkas("app/src/main/java/" + pkgPath + "/MainActivity.java",
                    TemplateDasar.templateHtmlMain(p)));
            files.add(new Berkas("app/src/main/assets/index.html",
                    skripHtml != null ? skripHtml : TemplateDasar.templateHtmlIndex(p)));
            files.add(new Berkas("app/src/main/assets/style.css",
                    TemplateDasar.templateHtmlCss(p)));
            files.add(new Berkas("app/src/main/assets/script.js",
                    TemplateDasar.templateHtmlJs(p)));
        } else if ("situs".equals(tipe)) {
            files.add(new Berkas("app/src/main/AndroidManifest.xml", manifest));
            files.addAll(resFiles);
            if (p.lisensi) {
                files.add(new Berkas("app/src/main/java/" + pkgPath + "/Lisensi.java",
                        TemplateDasar.templateLisensiJava(p)));
            }
            files.add(new Berkas("app/src/main/java/" + pkgPath + "/MainActivity.java",
                    TemplateDasar.templateHtmlMain(p)));
            files.add(new Berkas("app/src/main/assets/index.html",
                    skripHtml != null ? skripHtml : TemplateDasar.templateSitusIndex(p)));
            files.add(new Berkas("app/src/main/assets/tentang.html",
                    TemplateDasar.templateSitusTentang(p)));
            files.add(new Berkas("app/src/main/assets/kontak.html",
                    TemplateDasar.templateSitusKontak(p)));
            files.add(new Berkas("app/src/main/assets/style.css",
                    TemplateDasar.templateSitusCss(p)));
            files.add(new Berkas("app/src/main/assets/script.js",
                    TemplateDasar.templateSitusJs(p)));
        } else if ("java".equals(tipe)) {
            files.add(new Berkas("app/src/main/AndroidManifest.xml", manifest));
            files.addAll(resFiles);
            if (p.lisensi) {
                files.add(new Berkas("app/src/main/java/" + pkgPath + "/Lisensi.java",
                        TemplateDasar.templateLisensiJava(p)));
            }
            files.add(new Berkas("app/src/main/java/" + pkgPath + "/MainActivity.java",
                    TemplateDasar.templateJavaMain(p)));
        } else if ("kotlin".equals(tipe)) {
            files.add(new Berkas("app/src/main/AndroidManifest.xml", manifest));
            files.addAll(resFiles);
            if (p.lisensi) {
                files.add(new Berkas("app/src/main/java/" + pkgPath + TeksUI.t("/Lisensi.kt"),
                        TemplateDasar.templateLisensiKotlin(p)));
            }
            files.add(new Berkas("app/src/main/java/" + pkgPath + "/MainActivity.kt",
                    TemplateDasar.templateKotlinMain(p)));
        } else if ("compose".equals(tipe)) {
            files.add(new Berkas("app/src/main/AndroidManifest.xml", manifest));
            files.addAll(resFiles);
            if (p.lisensi) {
                files.add(new Berkas("app/src/main/java/" + pkgPath + TeksUI.t("/Lisensi.kt"),
                        TemplateDasar.templateLisensiKotlin(p)));
            }
            files.add(new Berkas("app/src/main/java/" + pkgPath + "/MainActivity.kt",
                    TemplateDasar.templateComposeMain(p)));
        } else if ("python".equals(tipe)) {
            // Python (Chaquopy 17.2.0 + Python 3.11): struktur proyek
            // bersih mengikuti Kausar APK Builder Lite (perintah Master
            // Kausar 2026-12-27). MainActivity di package proyek memakai
            // R package proyek sendiri, XML/manifest sederhana, ada
            // settings.gradle/build.gradle/workflow/proguard/README ala
            // Lite, ditambah hanya main.py + konfigurasi Chaquopy.
            // init.lua tetap ada sebagai data internal Plus (daftar
            // proyek/editor/build membacanya); berkas itu tidak masuk
            // APK hasil Python bersih.
            files.add(new Berkas("settings.gradle",
                    TemplateDasar.templatePythonSettings(p)));
            files.add(new Berkas("build.gradle",
                    TemplateDasar.templatePythonRootGradle(p)));
            files.add(new Berkas(".github/workflows/build.yml",
                    TemplateDasar.templatePythonWorkflow(p)));
            files.add(new Berkas("app/build.gradle",
                    TemplateDasar.templatePythonAppGradle(p)));
            files.add(new Berkas("app/proguard-rules.pro",
                    TemplateDasar.templatePythonProguard(p)));
            files.add(new Berkas("app/src/main/AndroidManifest.xml",
                    TemplateDasar.templatePythonManifest(p)));
            files.add(new Berkas("app/src/main/res/layout/activity_main.xml",
                    TemplateDasar.templatePythonLayout(p)));
            files.add(new Berkas("app/src/main/res/values/strings.xml",
                    TemplateDasar.templateResStrings(p)));
            files.add(new Berkas("app/src/main/res/values/colors.xml",
                    TemplateDasar.templatePythonColors(p)));
            files.add(new Berkas("app/src/main/res/values/themes.xml",
                    TemplateDasar.templatePythonThemes(p, fontTemplate != null)));
            if (fontTemplate != null) {
                files.add(new Berkas("app/src/main/res/font/font_main.ttf",
                        fontTemplate));
            }
            files.add(new Berkas("app/src/main/res/mipmap-xxxhdpi/ic_launcher.png",
                    ikonTemplate != null ? ikonTemplate : ikon));
            if (p.lisensi) {
                files.add(new Berkas("app/src/main/java/" + pkgPath + "/Lisensi.java",
                        TemplateDasar.templateLisensiJava(p)));
            }
            files.add(new Berkas("app/src/main/java/" + pkgPath + "/MainActivity.java",
                    TemplateDasar.templatePythonMain(p)));
            files.add(new Berkas("app/src/main/python/main.py",
                    TemplateDasar.templatePythonPy(p)));
            files.add(new Berkas("README.txt",
                    TemplateDasar.templatePythonReadme(p)));
        } else {
            return TeksUI.t("GAGAL:Jenis proyek tidak dikenal: ") + tipe;
        }
        for (Berkas f : files) {
            StringBuilder galat = new StringBuilder();
            boolean ok;
            if (f.biner != null) {
                ok = tulisBiner(dir, f.rel, f.biner, galat);
            } else {
                ok = tulisTeks(dir, f.rel, f.teks, galat);
            }
            if (!ok) {
                return TeksUI.t("GAGAL:Gagal menulis ") + f.rel + ": " + galat.toString();
            }
        }
        if ("python".equals(tipe)) {
            // Folder audio ala Lite (boleh kosong).
            new File(dir, "app/src/main/res/raw").mkdirs();
        }
        // Setelan proyek tersimpan di dalam proyek itu sendiri
        // (settings.gradle, seperti proyek GitHub/Gradle): centang
        // arsitektur terpisah + tanda tangan pribadi dari layar Buat
        // Proyek ikut tersimpan dan terbaca lagi saat proyek dibangun.
        // Kunci antiTamper belum ditulis di sini — nilai bawaannya dari
        // Pengaturan, dan nilai efektifnya ditulis BangunProyek sesudah
        // build pertama berhasil.
        try {
            SetelanProyek.Setelan sp = new SetelanProyek.Setelan();
            sp.arsitekturTerpisah = p.split;
            sp.tandaTanganPribadi = p.signing;
            sp.appsdk = p.min;
            SetelanProyek.tulis(dir, sp, false);
        } catch (Throwable ignored) {
        }
        return "OK:" + dir.getAbsolutePath();
    }

    /**
     * Buat proyek di folder proyek aktif menurut Pengaturan
     * (dipakai layar Buat Proyek).
     */
    public static String buat(Param p, Context ctx) {
        byte[] font = null;
        byte[] ikon = null;
        if ("python".equals(p.tipe)) {
            font = bacaAset(ctx, "alat/template_font.ttf");
            ikon = bacaAset(ctx, "alat/template_icon.png");
        }
        return buat(p, folderProyek(ctx), font, ikon);
    }

    /** Baca satu aset aplikasi; null bila tidak ada/gagal. */
    private static byte[] bacaAset(Context ctx, String nama) {
        java.io.InputStream in = null;
        try {
            in = ctx.getAssets().open(nama);
            java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[16384];
            int n;
            while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
            return out.toByteArray();
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) {
                try { in.close(); } catch (Throwable ignored) { }
            }
        }
    }

    /**
     * Buat proyek di folder bawaan Download/project. Hanya untuk
     * pemanggil lama tanpa konteks; layar baru memakai buat(Param, Context)
     * supaya folder proyek kustom dihormati.
     */
    public static String buat(Param p) {
        return buat(p, folderProyek());
    }
}
