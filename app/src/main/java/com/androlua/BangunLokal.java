package com.androlua;

import android.content.Context;
import android.os.Handler;
import android.os.Looper;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Enumeration;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Membangun APK sepenuhnya di dalam aplikasi (tanpa internet, tanpa Termux, tanpa GitHub).
 *
 * Alur: init.lua -> manifest dari template -> aapt2 (pustaka native aplikasi ini) mengubahnya
 * menjadi manifest biner -> APK aplikasi ini sendiri dipakai sebagai kerangka (dex, pustaka native,
 * resources.arsc) -> aset diganti dengan berkas proyek -> penjajaran zip -> tanda tangan (apksig).
 */
public class BangunLokal {
    public static final int PROGRESS = 0, SUCCESS = 1, FAILED = 2;

    public interface Listener {
        void onEvent(int type, String msg);
    }

    private static final String PNG_1X1 =
            "iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg==";

    private final Context ctx;
    private final File projectDir;
    private final Listener listener;
    private final boolean langsung;
    private final KeadaanBangun.TokenBatal tokenBatal;
    private final StringBuilder log = new StringBuilder();
    /** Anti tamper proyek ini, diisi buatManifest() dan dipakai jalur
     *  Python bersih untuk menjaga kelas PerisaiAplikasi di R8. */
    private boolean antiTamperProyek = false;
    /** Keputusan anti tamper tunggal dari pemanggil (null = baca lama).
     *  Nilai yang sama dipakai manifest, keep R8, dan Penandatangan
     *  (perisai.dat) supaya manifest dan catatan tidak pernah berbeda. */
    private Boolean antiTamperDiputuskan = null;
    private final Handler main = new Handler(Looper.getMainLooper());

    private BangunLokal(Context ctx, String projectDir, Listener l) {
        this(ctx, projectDir, l, false, null);
    }

    private BangunLokal(Context ctx, String projectDir, Listener l,
                        boolean langsung, KeadaanBangun.TokenBatal tokenBatal) {
        this.ctx = ctx.getApplicationContext();
        this.projectDir = new File(projectDir);
        this.listener = l;
        this.langsung = langsung;
        this.tokenBatal = tokenBatal;
    }

    public static void bangun(final Context ctx, final String projectDir, final Listener l) {
        final BangunLokal b = new BangunLokal(ctx, projectDir, l);
        new Thread(new Runnable() {
            @Override
            public void run() {
                try {
                    String apk = b.jalankanDanCatat();
                    b.kirim(SUCCESS, apk);
                } catch (Throwable e) {
                    b.kirim(FAILED, pesanGagal(e, new File(b.projectDir, "bin")));
                }
            }
        }, "BangunLokal").start();
    }

    /**
     * Jalankan pipeline di thread pemanggil. Dipakai layanan latar depan;
     * kemajuan dikirim langsung di thread build, bukan lewat Activity.
     */
    public static String bangunSinkron(Context ctx, String projectDir, Listener listener,
                                       KeadaanBangun.TokenBatal tokenBatal) throws Exception {
        return bangunSinkron(ctx, projectDir, listener, tokenBatal, null);
    }

    public static String bangunSinkron(Context ctx, String projectDir, Listener listener,
                                       KeadaanBangun.TokenBatal tokenBatal,
                                       Boolean antiTamper) throws Exception {
        BangunLokal b = new BangunLokal(ctx, projectDir, listener, true, tokenBatal);
        b.antiTamperDiputuskan = antiTamper;
        return b.jalankanDanCatat();
    }

    private String jalankanDanCatat() throws Exception {
        File bin = new File(projectDir, "bin");
        try {
            if (tokenBatal != null) tokenBatal.periksa();
            String apk = jalankan();
            if (tokenBatal != null) tokenBatal.periksa();
            simpanLog(bin);
            return apk;
        } catch (KeadaanBangun.DibatalkanException e) {
            log.append("\n").append(TeksUI.t("DIBATALKAN: ")).append(e.getMessage()).append('\n');
            simpanLog(bin);
            throw e;
        } catch (Exception e) {
            catatGagal(bin, e);
            throw e;
        } catch (Error e) {
            catatGagal(bin, e);
            throw e;
        }
    }

    private void catatGagal(File bin, Throwable e) {
        log.append("\n" + TeksUI.t("GAGAL: ")).append(e).append('\n');
        String ringkasan = BangunJava.ringkasanKompilasiTerakhir();
        if (ringkasan != null && ringkasan.length() > 0) log.append(ringkasan);
        tulisRantaiPenyebab(log, e);
        simpanLog(bin);
    }

    private static String pesanGagal(Throwable e, File bin) {
        String pesan = e.getMessage();
        if (pesan == null && e.getCause() != null) pesan = e.getCause().toString();
        if (pesan == null) pesan = e.toString();
        return TeksUI.t("Gagal: ") + pesan + "\n" + "\n" + TeksUI.t("Rincian: ")
                + new File(bin, "log-build.txt");
    }

    private void kirim(final int type, final String msg) {
        log.append("[").append(type).append("] ").append(msg).append('\n');
        // Flush per tahap: bila proses dibunuh sistem di tengah compiler,
        // log-build.txt tetap menunjukkan tahap terakhir, bukan log lama.
        simpanLog(new File(projectDir, "bin"));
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

    private void simpanLog(File bin) {
        try {
            // Log compiler dapat membesar sangat cepat. Simpan awal dan
            // ekornya (error utama biasanya di akhir) agar penulisan per
            // tahap dan pembacaan UI tidak membekukan aplikasi.
            if (log.length() > 1000000) {
                String awal = log.substring(0, 100000);
                String akhir = log.substring(log.length() - 700000);
                log.setLength(0);
                log.append(awal).append("\n").append(TeksUI.t("...(log dipotong)"))
                        .append("\n").append(akhir);
            }
            bin.mkdirs();
            FileOutputStream o = new FileOutputStream(new File(bin, "log-build.txt"));
            o.write(log.toString().getBytes("UTF-8"));
            o.close();
        } catch (Throwable ignored) {
        }
    }

    /** Tulis rantai penyebab (getCause) beserta stack trace tiap penyebab ke
     *  log, dengan pengaman terhadap rantai penyebab yang berputar. */
    private static void tulisRantaiPenyebab(StringBuilder log, Throwable e) {
        Set<Throwable> sudah = new HashSet<Throwable>();
        for (Throwable c = e.getCause(); c != null && sudah.add(c); c = c.getCause()) {
            log.append(TeksUI.t("Disebabkan oleh: ")).append(c).append('\n');
            for (StackTraceElement s : c.getStackTrace()) {
                log.append(TeksUI.t("    di ")).append(s).append('\n');
            }
        }
    }

    // ------------------------------------------------------------------ init.lua

    private static class Info {
        String appname, appver, pkg;
        String tipe = "java"; // "java" | "kotlin" | "html" | "situs" | "compose" | "python"
        int code = 1, min = 21, target = 36;
        List<String> perms = new ArrayList<String>();
        // Komponen tambahan (mis. <service> keyboard) dari AndroidManifest.xml
        // proyek, disisipkan ke template lewat {{EXTRA_COMPONENTS}}.
        String extraComponents = "";
    }

    /** Nama kelas Activity peluncur di dalam manifest, sesuai jenis proyek. */
    static String aktivitasUtama(String tipe, String pkg) {
        // Semua jenis proyek (HTML/Situs Web/Java/Kotlin/Compose) memakai
        // MainActivity di paket proyek.
        // Konvensi V1 proyek Java: kelas "<packagename>.MainActivity" (lihat BangunJava).
        return pkg + ".MainActivity";
    }

    private static String luaStr(String src, String key, String def) {
        Matcher m = Pattern.compile("(?m)^\\s*" + key + "\\s*=\\s*\"((?:[^\"\\\\]|\\\\.)*)\"").matcher(src);
        if (!m.find()) return def;
        return m.group(1).replace("\\n", "\n").replaceAll("\\\\(.)", "$1");
    }

    private static int luaInt(String src, String key, int def) {
        Matcher m = Pattern.compile("(?m)^\\s*" + key + "\\s*=\\s*(\\d+)").matcher(src);
        return m.find() ? Integer.parseInt(m.group(1)) : def;
    }

    private Info bacaInit() throws IOException {
        File f = new File(projectDir, "init.lua");
        if (!f.isFile()) throw new IOException(TeksUI.t("Berkas data proyek tidak ditemukan di ") + projectDir);
        String s = new String(baca(f), "UTF-8").replaceAll("--[^\\n]*", "");
        Info i = new Info();
        i.appname = luaStr(s, "appname", projectDir.getName());
        i.appver = luaStr(s, "appver", "1.0");
        i.pkg = luaStr(s, "packagename", "");
        i.tipe = luaStr(s, "tipe", "java"); // Java IDE: tidak ada lagi proyek Lua; tanpa tipe eksplisit, anggap Java
        i.code = luaInt(s, "appcode", 1);
        i.min = luaInt(s, "appsdk", 21);
        i.target = luaInt(s, "targetsdk", 33);
        Matcher m = Pattern.compile("user_permission\\s*=\\s*\\{(.*?)\\}", Pattern.DOTALL).matcher(s);
        if (m.find()) {
            Matcher q = Pattern.compile("\"([A-Za-z0-9_.]+)\"").matcher(m.group(1));
            while (q.find()) if (!i.perms.contains(q.group(1))) i.perms.add(q.group(1));
        }
        // Izin: untuk Java/HTML/Kotlin dibaca dari AndroidManifest.xml di
        // app/src/main/ (di samping folder java, seperti proyek Android pada
        // umumnya); untuk proyek lama yang manifest-nya masih di root proyek
        // (di samping folder app/), dibaca dari sana; untuk proyek lama tanpa
        // manifest, tetap dari user_permission di init.lua.
        // Nama "android.permission.X" dinormalkan ke "X" supaya buatManifest()
        // (khususnya pengecualian ACCESSIBILITY_SERVICE) tetap seperti semula.
        if (i.tipe.equals("java") || i.tipe.equals("html") || i.tipe.equals("situs") || i.tipe.equals("kotlin")
                || i.tipe.equals("compose") || i.tipe.equals("python")) {
            File dm = new File(projectDir, "app/src/main/AndroidManifest.xml");
            if (!dm.isFile()) dm = new File(projectDir, "AndroidManifest.xml");
            if (dm.isFile()) {
                String xml = new String(baca(dm), "UTF-8");
                Matcher pm = Pattern.compile("<uses-permission\\s+android:name=\"([^\"]+)\"").matcher(xml);
                i.perms.clear();
                while (pm.find()) {
                    String nama = pm.group(1);
                    if (nama.startsWith("android.permission.")) nama = nama.substring("android.permission.".length());
                    if (!i.perms.contains(nama)) i.perms.add(nama);
                }
                // Komponen tambahan: semua blok <service>...</service> dari
                // manifest proyek (mis. layanan keyboard) disisipkan apa adanya
                // ke template lewat {{EXTRA_COMPONENTS}}, dengan saringan
                // layanan aksesibilitas (lihat panenLayanan).
                StringBuilder ec = new StringBuilder();
                String layanan = panenLayanan(xml, i.perms.contains("ACCESSIBILITY_SERVICE"));
                if (layanan.length() > 0) ec.append(layanan);
                // Komponen tambahan: semua blok <activity>...</activity> dari
                // manifest proyek (mis. Pengaturan AI) juga disisipkan, KECUALI
                // activity utama (sudah ada di template lewat {{MAIN_ACTIVITY}}).
                // Tanpa ini, activity pengaturan tidak terdaftar di manifest APK
                // hasil sehingga startActivity() melempar ActivityNotFoundException
                // dan layar nge-blank/macet saat membuka Pengaturan AI.
                String utama = aktivitasUtama(i.tipe, i.pkg);
                Matcher am = Pattern.compile("<activity\\b[^>]*?(?:/\\s*>|>.*?</activity>)", Pattern.DOTALL).matcher(xml);
                while (am.find()) {
                    String blok = am.group();
                    Matcher nm = Pattern.compile("android:name=\"([^\"]+)\"").matcher(blok);
                    if (nm.find()) {
                        String nama = nm.group(1);
                        String penuh = nama.startsWith(".") ? i.pkg + nama
                                : (nama.contains(".") ? nama : i.pkg + "." + nama);
                        if (penuh.equals(utama)) continue;
                    }
                    if (ec.length() > 0) ec.append('\n');
                    ec.append(blok);
                }
                // Komponen tambahan: semua blok <receiver>...</receiver> dan
                // <provider>...</provider> dari manifest proyek juga disisipkan,
                // supaya aplikasi teman yang memakai BroadcastReceiver (mis.
                // BOOT_COMPLETED, alarm, notifikasi) atau ContentProvider tetap
                // jalan. Provider kelas FileProvider dilewati karena template
                // sudah mendeklarasikan FileProvider sendiri.
                Matcher rm = Pattern.compile("<receiver\\b[^>]*?(?:/\\s*>|>.*?</receiver>)", Pattern.DOTALL).matcher(xml);
                while (rm.find()) {
                    if (ec.length() > 0) ec.append('\n');
                    ec.append(rm.group());
                }
                Matcher pv = Pattern.compile("<provider\\b[^>]*?(?:/\\s*>|>.*?</provider>)", Pattern.DOTALL).matcher(xml);
                while (pv.find()) {
                    String blok = pv.group();
                    Matcher nm2 = Pattern.compile("android:name=\"([^\"]+)\"").matcher(blok);
                    if (nm2.find()) {
                        String nama = nm2.group(1);
                        if (nama.equals("android.content.FileProvider")
                                || nama.equals("android.support.v4.content.FileProvider")
                                || nama.equals("androidx.core.content.FileProvider")) continue;
                    }
                    if (ec.length() > 0) ec.append('\n');
                    ec.append(blok);
                }
                i.extraComponents = ec.toString();
            }
        }
        if (!i.pkg.matches("[a-z][a-z0-9_]*(\\.[a-z][a-z0-9_]*)+"))
            throw new IOException(TeksUI.t("Nama paket tidak valid: \"") + i.pkg + TeksUI.t("\" (contoh: com.contoh.aplikasi)"));
        if (i.min < 21) i.min = 21;
        // Python (Chaquopy): SDK minimum 24 (syarat runtime Chaquopy).
        // Bila init.lua proyek Python masih 21-23, naikkan diam-diam ke 24
        // (CreateProjectActivity sudah menolak <24 saat proyek dibuat).
        if ("python".equals(i.tipe) && i.min < BangunPython.MIN_SDK) i.min = BangunPython.MIN_SDK;
        if (i.target > 36) i.target = 36;
        if (i.target < i.min) i.target = i.min;
        return i;
    }

    /** True bila blok <service> ini mendeklarasikan layanan aksesibilitas. */
    static boolean layananAksesibilitas(String blok) {
        return blok.contains("android.accessibilityservice.AccessibilityService")
                || blok.contains("BIND_ACCESSIBILITY_SERVICE");
    }

    /**
     * Panen blok <service> dari manifest proyek untuk {{EXTRA_COMPONENTS}}.
     * Perbaikan bug (perintah al kautsar 2026-11-23): blok layanan
     * aksesibilitas dibuang bila izin ACCESSIBILITY_SERVICE tidak dicentang
     * di proyek, supaya aplikasi hasil tidak muncul di Pengaturan
     * Aksesibilitas HP pengguna; bila dicentang, bloknya dipertahankan.
     */
    static String panenLayanan(String xml, boolean izinAksesibilitas) {
        Matcher sm = Pattern.compile("<service\\b[^>]*?(?:/\\s*>|>.*?</service>)", Pattern.DOTALL).matcher(xml);
        StringBuilder ec = new StringBuilder();
        while (sm.find()) {
            String blok = sm.group();
            if (!izinAksesibilitas && layananAksesibilitas(blok)) continue;
            if (ec.length() > 0) ec.append('\n');
            ec.append(blok);
        }
        return ec.toString();
    }

    private static String xml(String s) {
        return s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;");
    }

    private String buatManifest(Info i) throws IOException {
        String t = new String(bacaAset("alat/AndroidManifest.template.xml"), "UTF-8");
        StringBuilder p = new StringBuilder();
        for (String name : i.perms) {
            if (name.equals("ACCESSIBILITY_SERVICE")) continue; // bukan uses-permission; layanannya disaring di readInfo
            String full = name.contains(".") ? name : "android.permission." + name;
            if (p.length() > 0) p.append('\n');
            p.append("    <uses-permission android:name=\"").append(xml(full)).append("\" />");
        }
        String hasil = t.replace("{{PACKAGE}}", i.pkg)
                .replace("{{VERSION_CODE}}", String.valueOf(i.code))
                .replace("{{VERSION_NAME}}", xml(i.appver))
                .replace("{{LABEL}}", xml(i.appname))
                .replace("{{MIN_SDK}}", String.valueOf(i.min))
                .replace("{{TARGET_SDK}}", String.valueOf(i.target))
                .replace("{{MAIN_ACTIVITY}}", aktivitasUtama(i.tipe, i.pkg))
                .replace("{{PERMISSIONS}}", p.toString())
                .replace("{{EXTRA_COMPONENTS}}", i.extraComponents == null ? "" : i.extraComponents);
        antiTamperProyek = antiTamperAktif();
        // Manifest bersih semua bahasa: template tidak membawa kelas
        // Application kerangka Plus, intent .alp, atau atribut IDE.
        // Ikon mipmap dan tema Theme.App proyek dipakai bila ada.
        if (new File(projectDir,
                "app/src/main/res/mipmap-xxxhdpi/ic_launcher.png").isFile()) {
            hasil = hasil.replace("android:icon=\"@drawable/icon\"",
                    "android:icon=\"@mipmap/ic_launcher\"");
        }
        File temaProyek = new File(projectDir,
                "app/src/main/res/values/themes.xml");
        if (temaProyek.isFile()) {
            try {
                String isiTema = new String(baca(temaProyek), "UTF-8");
                if (isiTema.contains("name=\"Theme.App\"")) {
                    hasil = hasil.replace("android:theme=\"@style/app_theme\"",
                            "android:theme=\"@style/Theme.App\"");
                }
            } catch (Throwable ignored) {
            }
        }
        if (antiTamperProyek) {
            // Kelas anti tamper varian host bernama netral, bukan
            // kerangka Plus; catatan perisai.dat ditulis Penandatangan.
            hasil = hasil.replace("    <application\n",
                    "    <application\n        android:name=\"app.perisai.PerisaiAplikasi\"\n");
            // Launcher menjadi layar gerbang Perisai: bila pemeriksaan
            // gagal, sebabnya tampil di layar, bukan proses dibunuh
            // diam-diam. Activity utama proyek jadi tidak exported.
            hasil = hasil.replaceFirst("(?s)\\s*<intent-filter>.*?</intent-filter>", "");
            hasil = hasil.replaceFirst("android:exported=\"true\"",
                    "android:exported=\"false\"");
            String gerbang = "        <activity\n"
                    + "            android:name=\"app.perisai.LayarPerisaiActivity\"\n"
                    + "            android:label=\"" + xml(i.appname) + "\"\n"
                    + "            android:exported=\"true\">\n"
                    + "            <intent-filter>\n"
                    + "                <action android:name=\"android.intent.action.MAIN\" />\n"
                    + "                <category android:name=\"android.intent.category.LAUNCHER\" />\n"
                    + "            </intent-filter>\n"
                    + "            <meta-data android:name=\"app.perisai.activity_utama\"\n"
                    + "                android:value=\"" + aktivitasUtama(i.tipe, i.pkg) + "\" />\n"
                    + "        </activity>\n";
            hasil = hasil.replace("{{EXTRA_COMPONENTS}}", gerbang + "{{EXTRA_COMPONENTS}}")
                    .replace("    </application>", gerbang + "    </application>");
            log.append(TeksUI.t("Anti tamper aktif untuk proyek ini.") + "\n");
        }
        if (!proyekMemakaiFileProvider()) {
            // Provider diinisialisasi sebelum Activity; proyek yang
            // tidak memakainya tidak boleh membawa titik crash itu.
            hasil = hasil.replaceAll(
                    "(?s)\\s*<provider\\b[^>]*android:name=\"android\\.content\\.FileProvider\"[^>]*(?:/>|>.*?</provider>)",
                    "");
        }
        return hasil;
    }

    /** true bila manifest/kode proyek merujuk FileProvider. */
    private boolean proyekMemakaiFileProvider() {
        try {
            java.util.List<File> berkas = new java.util.ArrayList<File>();
            kumpulBerkasTeks(new File(projectDir, "app/src/main"), berkas);
            for (File f : berkas) {
                String isi = new String(baca(f), "UTF-8");
                if (isi.contains("FileProvider")) return true;
            }
        } catch (Throwable ignored) {
        }
        return false;
    }

    private static void kumpulBerkasTeks(File dir, java.util.List<File> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) {
                kumpulBerkasTeks(f, out);
            } else {
                String n = f.getName().toLowerCase(java.util.Locale.ROOT);
                if (n.endsWith(".java") || n.endsWith(".kt") || n.endsWith(".py")
                        || n.endsWith(".xml")) {
                    out.add(f);
                }
            }
        }
    }

    /** Anti tamper untuk proyek ini? settings.gradle proyek menang atas bawaan Pengaturan. */
    private boolean antiTamperAktif() {
        if (antiTamperDiputuskan != null) return antiTamperDiputuskan.booleanValue();
        try {
            SetelanProyek.Setelan s = SetelanProyek.baca(projectDir);
            if (s.adaAntiTamper) return s.antiTamper;
        } catch (Throwable ignored) {
        }
        try {
            return PengaturanActivity.antiTamperBawaan(ctx);
        } catch (Throwable ignored) {
            return false;
        }
    }

    // ------------------------------------------------------------------ alur utama

    private String jalankan() throws Exception {
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Membaca data proyek: ") + hitungBerkasProyek(projectDir)
                + TeksUI.t(" berkas..."));
        Info info = bacaInit();
        log.append(TeksUI.t("Aplikasi ")).append(info.appname).append(" | ").append(info.pkg).append(TeksUI.t(" | SDK "))
                .append(info.min).append('/').append(info.target).append(TeksUI.t(" | izin ")).append(info.perms).append('\n');

        File lib = new File(ctx.getApplicationInfo().nativeLibraryDir);
        File aapt2 = new File(lib, "libaapt2.so");
        if (!aapt2.isFile())
            throw new IOException(TeksUI.t("aapt2 tidak ada di aplikasi (") + aapt2 + TeksUI.t("). Alat bangun tersedia untuk arm64-v8a dan armeabi-v7a (HP ARM 64-bit dan 32-bit)."));

        File work = new File(ctx.getCacheDir(), "bangun-lokal");
        hapus(work);
        File res = new File(work, "res");
        res.mkdirs();

        // 1) resource contoh + id yang sama dengan resources.arsc aplikasi ini
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Menyiapkan manifest dan resource XML..."));
        tulis(new File(res, "drawable/icon.png"), android.util.Base64.decode(PNG_1X1, 0));
        tulis(new File(res, "xml/accessibility_service_config.xml"),
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<accessibility-service xmlns:android=\"http://schemas.android.com/apk/res/android\"/>\n");
        tulis(new File(res, "xml/file_paths.xml"),
                "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<paths xmlns:android=\"http://schemas.android.com/apk/res/android\"><files-path name=\"files\" path=\".\"/><cache-path name=\"cache\" path=\".\"/><external-files-path name=\"external\" path=\".\"/><external-cache-path name=\"external_cache\" path=\".\"/></paths>\n");
        // Stub lama hanya bila manifest proyek lama masih merujuknya.
        if (info.extraComponents != null
                && info.extraComponents.contains("androlua_filepaths")) {
            tulis(new File(res, "xml/androlua_filepaths.xml"),
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<paths xmlns:android=\"http://schemas.android.com/apk/res/android\"><files-path name=\"files\" path=\".\"/><cache-path name=\"cache\" path=\".\"/><external-files-path name=\"external\" path=\".\"/></paths>\n");
        }

        // Resource milik proyek (app/src/main/res/: layout, values/strings.xml,
        // values/styles.xml, dst.) digabung ke atas resource bawaan di atas,
        // supaya aapt2 mengompilasinya dan R.layout / R.string bisa dipakai.
        // Berkas proyek menang bila namanya sama (mis. values/styles.xml).
        salinRes(new File(projectDir, "app/src/main/res"), res);
        if (!adaStyleAppTheme(res)) {
            tulis(new File(res, "values/app_theme_stub.xml"),
                    "<?xml version=\"1.0\" encoding=\"utf-8\"?>\n<resources><style name=\"app_theme\" parent=\"android:style/Theme.Material.Light.NoActionBar\"/></resources>\n");
        }
        kirim(PROGRESS, TeksUI.t("Menyiapkan manifest dan resource XML: ")
                + hitungBerkas(res) + TeksUI.t(" berkas resource..."));

        tulis(new File(work, "AndroidManifest.xml"), buatManifest(info));
        File androidJar = new File(work, "android-min.jar");
        tulis(androidJar, bacaAset("alat/android-min.jar"));

        // 2) aapt2 compile + link. --custom-package menentukan package
        // R.java: proyek Python bersih memakai package proyek sendiri
        // (struktur Lite, MainActivity tanpa import R kerangka), tipe
        // lain tetap com.androlua seperti semula supaya compiler
        // Java/Kotlin/Compose yang sedang menunggu uji tidak berubah.
        // --stable-ids tidak terpengaruh (hanya ID resource).
        File javaDir = new File(work, "java");
        File flat = new File(work, "compiled.zip");
        File base = new File(work, "base.apk");
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Mengompilasi XML dan resource: ")
                + hitungBerkas(res) + TeksUI.t(" berkas (aapt2)..."));
        jalankanAapt2(lib, aapt2, "compile", "--dir", res.getPath(), "-o", flat.getPath());
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Menghubungkan manifest dan resource (aapt2)..."));
        // Argumen link dibangun dinamis: proyek Compose menambah -R + --extra-packages
        // untuk tiap pustaka Compose (lihat siapkanResCompose), supaya aapt2
        // membuat R.java pustaka (androidx.compose.ui.R, dst.) dengan ID yang
        // cocok dengan resources.arsc.
        List<String> linkArgs = new ArrayList<String>();
        linkArgs.add("link");
        linkArgs.add("-I"); linkArgs.add(androidJar.getPath());
        linkArgs.add("--manifest"); linkArgs.add(new File(work, "AndroidManifest.xml").getPath());
        linkArgs.add("--custom-package");
        linkArgs.add(info.pkg);
        linkArgs.add("-R"); linkArgs.add(flat.getPath());
        if ("compose".equals(info.tipe)) {
            linkArgs.addAll(siapkanResCompose(lib, aapt2, work));
        }
        File aturanAapt = new File(work, "aapt-rules.pro");
        // Aturan keep dari aapt2 (komponen manifest + layout) untuk R8
        // bersih semua bahasa, sama seperti Lite.
        linkArgs.add("--proguard"); linkArgs.add(aturanAapt.getPath());
        linkArgs.add("--auto-add-overlay");
        linkArgs.add("--java"); linkArgs.add(javaDir.getPath());
        linkArgs.add("-o"); linkArgs.add(base.getPath());
        jalankanAapt2(lib, aapt2, linkArgs.toArray(new String[0]));
        byte[] manifest = bacaDariZip(base, "AndroidManifest.xml");
        if (manifest == null) throw new IOException(TeksUI.t("aapt2 tidak menghasilkan AndroidManifest.xml"));

        // 2b) proyek Java/HTML/Situs Web/Kotlin/Python/Compose: kompilasi .java/.kt -> dex
        // (ECJ + D8 untuk Java; proyek HTML/Situs Web kini punya MainActivity.java
        // sendiri sehingga dikompilasi sama seperti Java; ECJ + kotlinc + D8
        // untuk Kotlin; ECJ + R8 bersih + kelas Chaquopy untuk Python —
        // lihat BangunPython, TIDAK digabung ke kerangka Plus; ECJ +
        // kotlinc + plugin Compose + D8 untuk Compose — lihat
        // BangunCompose), tipe selain Python digabung ke kerangka pada rakit().
        // dexProyek berupa daftar (bisa lebih dari satu): proyek Compose
        // menghasilkan beberapa classes.dex karena runtime Compose besar.
        R8Bersih.Hasil hasilDex = null;
        File dirPython = null;
        List<File> rJava = new ArrayList<File>();
        kumpulBerakhiran(javaDir, ".java", rJava);
        // Proyek lama mengimpor com.androlua.R: alias R dibuat di folder
        // kerja saja, berkas pengguna tidak diubah, dan R8 membuang
        // alias itu sesudah konstanta R di-inline compiler.
        File aliasR = buatAliasRLama(javaDir, info.pkg);
        if (aliasR != null) rJava.add(aliasR);
        if ("java".equals(info.tipe) || "html".equals(info.tipe) || "situs".equals(info.tipe)) {
            kirim(PROGRESS, TeksUI.t("Menyiapkan compiler Java (ECJ + D8)..."));
            hasilDex = BangunJava.kompilasiBersih(ctx, projectDir, rJava, info.pkg,
                    aturanAapt, antiTamperProyek, info.min, pendengarJava(), tokenBatal);
            log.append(BangunJava.ringkasanKompilasiTerakhir());
        } else if ("kotlin".equals(info.tipe)) {
            kirim(PROGRESS, TeksUI.t("Menyiapkan compiler Kotlin (kotlinc 1.9.24 + ECJ + D8)..."));
            hasilDex = BangunKotlin.kompilasiBersih(ctx, projectDir, rJava, info.pkg,
                    aturanAapt, antiTamperProyek, info.min, pendengarKotlin(), tokenBatal);
            log.append(BangunKotlin.ringkasanKompilasiTerakhir());
        } else if ("python".equals(info.tipe)) {
            kirim(PROGRESS, TeksUI.t("Menyiapkan compiler Java (ECJ + D8)..."));
            File kerjaPython = new File(work, "python");
            kerjaPython.mkdirs();
            hasilDex = BangunPython.kompilasiUntukRakit(
                    ctx, projectDir, rJava, kerjaPython, info.pkg, aturanAapt,
                    antiTamperProyek, pendengarJava(), tokenBatal);
            log.append(BangunJava.ringkasanKompilasiTerakhir());
            if (tokenBatal != null) tokenBatal.periksa();
            kirim(PROGRESS, TeksUI.t("Menyiapkan runtime Python (Chaquopy)..."));
            dirPython = BangunPython.siapkanRuntime(ctx, projectDir, kerjaPython);
            if (tokenBatal != null) tokenBatal.periksa();
            log.append(TeksUI.t("Runtime Python (Chaquopy ")).append(BangunPython.CHAQUOPY_VERSION)
                    .append(TeksUI.t(" + Python ")).append(BangunPython.PYTHON_VERSION)
                    .append(TeksUI.t(") disiapkan di ")).append(dirPython.getPath()).append('\n');
        } else if ("compose".equals(info.tipe)) {
            kirim(PROGRESS, TeksUI.t("Menyiapkan compiler Kotlin + plugin Compose (kotlinc 1.9.24 + Compose 1.5.14)..."));
            hasilDex = BangunCompose.kompilasiBersih(ctx, projectDir, rJava, info.pkg,
                    aturanAapt, antiTamperProyek, info.min, pendengarCompose(), tokenBatal);
            log.append(BangunCompose.ringkasanKompilasiTerakhir());
        }
        if (hasilDex == null)
            throw new IOException(TeksUI.t("D8 tidak menghasilkan classes.dex"));

        // 3) rakit APK bersih: manifest + dex R8 + resource/aset proyek
        // + runtime bahasa yang memang diperlukan. APK Plus tidak
        // dibuka sebagai kerangka sama sekali.
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Merakit APK..."));
        File unsigned = new File(work, "unsigned.apk");
        rakit(manifest, unsigned, hasilDex, base, dirPython);

        // 4) simpan APK yang belum ditandatangani (tanda tangan dilakukan terpisah: lihat Penandatangan)
        if (tokenBatal != null) tokenBatal.periksa();
        kirim(PROGRESS, TeksUI.t("Menyimpan APK..."));
        File bin = new File(projectDir, "bin");
        bin.mkdirs();
        File out = new File(bin, info.pkg + "-belum-ditandatangani.apk");
        if (out.exists()) out.delete();
        salinBerkas(unsigned, out);

        hapus(work);
        return out.getPath();
    }

    private BangunJava.Listener pendengarJava() {
        return new BangunJava.Listener() {
            @Override public void onEvent(int type, String msg) {
                if (type == BangunJava.PROGRESS) kirim(PROGRESS, msg);
            }
        };
    }

    private BangunKotlin.Listener pendengarKotlin() {
        return new BangunKotlin.Listener() {
            @Override public void onEvent(int type, String msg) {
                if (type == BangunKotlin.PROGRESS) kirim(PROGRESS, msg);
            }
        };
    }

    private BangunCompose.Listener pendengarCompose() {
        return new BangunCompose.Listener() {
            @Override public void onEvent(int type, String msg) {
                if (type == BangunCompose.PROGRESS) kirim(PROGRESS, msg);
            }
        };
    }

    private static int hitungBerkas(File dir) {
        if (dir == null || !dir.exists()) return 0;
        if (dir.isFile()) return 1;
        File[] isi = dir.listFiles();
        if (isi == null) return 0;
        int jumlah = 0;
        for (File f : isi) jumlah += hitungBerkas(f);
        return jumlah;
    }

    private static int hitungBerkasProyek(File dir) {
        if (dir == null || !dir.exists()) return 0;
        if (dir.isFile()) return 1;
        File[] isi = dir.listFiles();
        if (isi == null) return 0;
        int jumlah = 0;
        for (File f : isi) {
            String nama = f.getName();
            if (f.isDirectory() && ("bin".equals(nama) || "build".equals(nama)
                    || ".git".equals(nama) || ".gradle".equals(nama))) continue;
            jumlah += hitungBerkasProyek(f);
        }
        return jumlah;
    }

    /**
     * Alias R lama untuk proyek Python lama: bila ada berkas .java
     * proyek yang mengimpor com.androlua.R, buat salinan R.java hasil
     * aapt2 dengan package com.androlua di folder kerja. Mengembalikan
     * berkas alias, atau null bila tidak dibutuhkan/gagal dibuat.
     */
    private static boolean adaStyleAppTheme(File res) {
        File values = new File(res, "values");
        File[] fs = values.listFiles();
        if (fs == null) return false;
        for (File f : fs) {
            if (!f.isFile() || !f.getName().endsWith(".xml")) continue;
            try {
                String isi = new String(baca(f), "UTF-8");
                if (isi.contains("name=\"app_theme\"")) return true;
            } catch (Throwable ignored) {
            }
        }
        return false;
    }

    private File buatAliasRLama(File javaDir, String pkg) {
        try {
            List<File> sumber = new ArrayList<File>();
            kumpulBerakhiran(projectDir, ".java", sumber);
            kumpulBerakhiran(projectDir, ".kt", sumber);
            boolean perlu = false;
            for (File f : sumber) {
                String isi = new String(baca(f), "UTF-8");
                if (isi.contains("com.androlua.R")) { perlu = true; break; }
            }
            if (!perlu) return null;
            File rProyek = new File(javaDir,
                    pkg.replace('.', '/') + "/R.java");
            if (!rProyek.isFile()) return null;
            String isi = new String(baca(rProyek), "UTF-8");
            isi = isi.replaceFirst("(?m)^package\\s+" + Pattern.quote(pkg)
                    + "\\s*;", "package com.androlua;");
            File alias = new File(javaDir, "com/androlua/R.java");
            tulis(alias, isi.getBytes("UTF-8"));
            return alias;
        } catch (Throwable t) {
            return null;
        }
    }

    private void jalankanAapt2(File lib, File aapt2, String... args) throws Exception {
        if (tokenBatal != null) tokenBatal.periksa();
        List<String> cmd = new ArrayList<String>();
        cmd.add(aapt2.getPath());
        Collections.addAll(cmd, args);
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.environment().put("LD_LIBRARY_PATH", lib.getPath());
        pb.directory(ctx.getCacheDir());
        pb.redirectErrorStream(true);
        log.append("$ ").append(cmd.get(1)).append(' ');
        for (int i = 2; i < cmd.size(); i++) log.append(cmd.get(i)).append(' ');
        log.append('\n');
        Process p = pb.start();
        try { p.getOutputStream().close(); } catch (Throwable ignored) { }
        if (tokenBatal != null) tokenBatal.catatProses(p);
        StringBuilder o = new StringBuilder();
        int code;
        try {
            BufferedReader r = new BufferedReader(new InputStreamReader(p.getInputStream(), "UTF-8"));
            String line;
            while ((line = r.readLine()) != null) o.append(line).append('\n');
            code = p.waitFor();
        } finally {
            if (tokenBatal != null) tokenBatal.hapusProses(p);
        }
        if (tokenBatal != null) tokenBatal.periksa();
        log.append(o).append(TeksUI.t("keluar: ")).append(code).append('\n');
        // Output mentah lengkap sudah dicatat di log (log-build.txt); pesan
        // yang dilempar ke pengguna hanya SATU baris pertama yang relevan,
        // diterjemahkan ke Bahasa Indonesia (lihat terjemahkanAapt2), supaya
        // dialog "Build gagal" tidak menampilkan seluruh log mentah aapt2.
        if (code != 0)
            throw new IOException("aapt2 " + cmd.get(1) + TeksUI.t(" gagal (kode ") + code + "). "
                    + terjemahkanAapt2(o.toString(), cmd.get(1)));
    }

    /** Menerjemahkan baris error pertama yang relevan dari output aapt2 ke
     *  Bahasa Indonesia (nama berkas + sebab + perbaikan). Dipakai untuk
     *  compile (--dir res: nama berkas ilegal, gambar rusak, XML rusak)
     *  maupun link (resource tidak ditemukan, resource duplikat).
     *  Bila tidak ada pola yang dikenali, kembalikan baris "error" pertama
     *  apa adanya (dipotong); output mentah lengkap tetap ada di log. */
    private static String terjemahkanAapt2(String mentah, String sub) {
        if (mentah == null || mentah.trim().length() == 0)
            return TeksUI.t("Tidak ada rincian dari aapt2. Lihat log-build.txt.");
        String[] baris = mentah.split("\n");
        for (String b : baris) {
            String kecil = b.toLowerCase(java.util.Locale.ROOT);
            if (kecil.indexOf("error") < 0 && kecil.indexOf("libpng") < 0
                    && kecil.indexOf("failed") < 0) continue;
            String berkas = ambilBerkasAapt2(b);
            String barisNo = ambilNomorBaris(b);
            String di = berkas == null ? "" : TeksUI.t(" di ") + berkas + barisNo;
            if (kecil.contains("invalid file name"))
                return TeksUI.t("Nama berkas resource tidak valid") + di
                        + TeksUI.t(". Nama berkas di folder res hanya boleh huruf kecil (a-z), angka, garis bawah (_), dan titik. Ganti nama berkasnya, mis. \"IconKu.png\" menjadi \"icon_ku.png\".");
            if (kecil.contains("failed to crunch") || kecil.contains("libpng error")
                    || kecil.contains("not a png") || kecil.contains("failed to read png"))
                return TeksUI.t("Gambar rusak atau bukan PNG yang valid") + di
                        + TeksUI.t(". Simpan ulang gambar itu sebagai PNG yang benar (atau hapus bila tidak dipakai).");
            if (kecil.contains("duplicate resource"))
                return TeksUI.t("Resource duplikat") + di
                        + TeksUI.t(". Ada dua resource dengan nama yang sama; hapus salah satunya.");
            if (kecil.contains("not found") || kecil.contains("no resource found"))
                return TeksUI.t("Resource tidak ditemukan") + di
                        + TeksUI.t(". Periksa rujukan @drawable/@layout/@string/@color di berkas itu - nama resource yang dirujuk harus ada di folder res.");
            if (kecil.contains("failed to parse") || kecil.contains("failed parsing")
                    || kecil.contains("not well-formed") || kecil.contains("error parsing xml"))
                return TeksUI.t("Berkas XML rusak") + di
                        + TeksUI.t(". Periksa tanda kurung/tag yang belum ditutup di berkas itu.");
            // Pola tidak dikenal: pakai baris error ini apa adanya (dipotong).
            return potongPesan("aapt2 " + sub + ": " + b.trim());
        }
        // Tidak ada baris error sama sekali: ringkas baris terakhir yang tidak kosong.
        for (int i = baris.length - 1; i >= 0; i--) {
            if (baris[i].trim().length() > 0) return potongPesan("aapt2 " + sub + ": " + baris[i].trim());
        }
        return "aapt2 " + sub + TeksUI.t(" gagal tanpa rincian. Lihat log-build.txt.");
    }

    /** Ambil jalur res/... dari satu baris error aapt2 (bila ada), mis.
     *  "res/layout/activity_main.xml" dari
     *  "/data/.../cache/bangun-lokal/res/layout/activity_main.xml:10: error: ...".
     *  Bila tidak ada awalan res/, kembalikan null. */
    private static String ambilBerkasAapt2(String baris) {
        int i = baris.indexOf("res/");
        if (i < 0) return null;
        int j = i;
        while (j < baris.length()) {
            char c = baris.charAt(j);
            if (c == ' ' || c == '\t' || c == ':' || c == '\'' || c == '"' || c == '(') break;
            j++;
        }
        if (j <= i + 4) return null;
        return baris.substring(i, j);
    }

    /** Ambil nomor baris dari "res/.../nama.xml:12: error: ..." (bila ada). */
    private static String ambilNomorBaris(String baris) {
        Matcher m = Pattern.compile("res/[^ :]+:(\\d+):").matcher(baris);
        if (m.find()) return TeksUI.t(" (baris ") + m.group(1) + ")";
        return "";
    }

    private static String potongPesan(String s) {
        if (s.length() > 240) return s.substring(0, 240) + "...";
        return s;
    }

    // ------------------------------------------------------------------ resource pustaka Compose

    /**
     * Menyiapkan resource pustaka Jetpack Compose untuk aapt2 link (hanya
     * untuk proyek Compose). Mengembalikan argumen tambahan untuk perintah
     * link: untuk tiap pustaka, "-R <flat>" dan "--extra-packages <paket>".
     *
     * Isi: aset alat/compose/compose-res.zip diekstrak ke work/compose-res/
     * (satu folder per paket Android, mis. androidx.compose.ui/res/ ...),
     * lalu tiap folder res/ dikompilasi aapt2 menjadi flat zip. Perintah
     * link yang memakai flat-flat itu + --extra-packages membuat aapt2
     * menghasilkan R.java untuk tiap paket pustaka (androidx.compose.ui.R,
     * androidx.compose.material3.R, androidx.core.R, ...) dengan ID yang
     * cocok dengan resources.arsc di base.apk. Tanpa ini, bytecode pustaka
     * yang merujuk R$id / R$string pustaka akan gagal dimuat (kelas R
     * tidak ada) atau membaca string yang salah.
     *
     * Catatan: aapt2 compile TIDAK bisa menerima banyak --dir sekaligus
     * (hanya --dir terakhir yang dipakai), jadi tiap pustaka dikompilasi
     * terpisah. Pustaka yang res-nya hanya values.xml kosong tetap ikut,
     * supaya R.java-nya tetap dibuat bila bytecode merujuknya.
     */
    private List<String> siapkanResCompose(File lib, File aapt2, File work) throws Exception {
        File dirRes = new File(work, "compose-res");
        hapus(dirRes);
        dirRes.mkdirs();
        ekstrakZipAset("alat/compose/compose-res.zip", dirRes);
        File[] paket = dirRes.listFiles();
        if (paket == null || paket.length == 0)
            throw new IOException(TeksUI.t("Resource pustaka Compose tidak ditemukan (alat/compose/compose-res.zip kosong). Coba pasang ulang aplikasi Kautsar Builder."));
        java.util.Arrays.sort(paket);
        List<String> tambahan = new ArrayList<String>();
        int totalPaket = 0;
        for (File p : paket) {
            if (p.isDirectory() && new File(p, "res").isDirectory()) totalPaket++;
        }
        int dihitung = 0;
        for (File p : paket) {
            if (!p.isDirectory()) continue;
            File resDir = new File(p, "res");
            if (!resDir.isDirectory()) continue;
            if (tokenBatal != null) tokenBatal.periksa();
            kirim(PROGRESS, TeksUI.t("Menghubungkan manifest dan resource Compose ")
                    + (dihitung + 1) + "/" + totalPaket + ": " + p.getName()
                    + " (" + hitungBerkas(resDir)
                    + TeksUI.t(" berkas resource)..."));
            File flat = new File(work, "compose-" + p.getName() + ".zip");
            jalankanAapt2(lib, aapt2, "compile", "--dir", resDir.getPath(), "-o", flat.getPath());
            tambahan.add("-R");
            tambahan.add(flat.getPath());
            tambahan.add("--extra-packages");
            tambahan.add(p.getName());
            dihitung++;
        }
        if (dihitung == 0)
            throw new IOException(TeksUI.t("Resource pustaka Compose tidak ditemukan (alat/compose/compose-res.zip tidak berisi folder paket). Coba pasang ulang aplikasi Kautsar Builder."));
        log.append(TeksUI.t("Resource pustaka Compose: ")).append(dihitung).append(TeksUI.t(" paket digabung ke aapt2 link.") + "\n");
        return tambahan;
    }

    /** Mengekstrak satu aset zip (dari assets aplikasi) ke folder tujuan. */
    private void ekstrakZipAset(String namaAset, File tujuan) throws IOException {
        InputStream in = ctx.getAssets().open(namaAset);
        try {
            ZipInputStream zin = new ZipInputStream(in);
            byte[] buf = new byte[65536];
            ZipEntry e;
            while ((e = zin.getNextEntry()) != null) {
                File f = new File(tujuan, e.getName());
                if (e.isDirectory()) {
                    f.mkdirs();
                } else {
                    f.getParentFile().mkdirs();
                    FileOutputStream o = new FileOutputStream(f);
                    try {
                        int n;
                        while ((n = zin.read(buf)) != -1) o.write(buf, 0, n);
                    } finally {
                        o.close();
                    }
                }
                zin.closeEntry();
            }
            zin.close();
        } finally {
            in.close();
        }
    }

    // ------------------------------------------------------------------ rakit zip

    /**
     * Rakit APK hasil bersih semua bahasa: manifest proyek, classes.dex
     * hasil R8, resource proyek dari base.apk aapt2, aset proyek, dan
     * runtime bahasa yang memang diperlukan (Chaquopy untuk Python,
     * META-INF/services untuk Compose/coroutines). APK Plus tidak
     * dibuka sebagai kerangka; tidak ada panduan, kuncilua, init.lua,
     * alat build, android.jar, atau dex kerangka yang ikut.
     */
    private void rakit(byte[] manifest, File out, R8Bersih.Hasil hasilDex,
                       File baseApk, File dirPython) throws Exception {
        Count cnt = new Count(new java.io.BufferedOutputStream(new FileOutputStream(out), 65536));
        ZipOutputStream zos = new ZipOutputStream(cnt);
        Set<String> ditulis = new HashSet<String>();
        try {
            tambah(zos, cnt, "AndroidManifest.xml", manifest, false);
            ditulis.add("AndroidManifest.xml");

            for (int i = 0; i < hasilDex.dex.size(); i++) {
                String nama = i == 0 ? "classes.dex" : "classes" + (i + 1) + ".dex";
                tambah(zos, cnt, nama, hasilDex.dex.get(i), false);
                ditulis.add(nama);
            }
            for (Map.Entry<String, byte[]> e : hasilDex.layanan.entrySet()) {
                if (!ditulis.add(e.getKey())) continue;
                tambah(zos, cnt, e.getKey(), e.getValue(), true);
            }

            // Aset proyek: app/src/main/assets/* -> assets/*, ditambah
            // berkas root legacy yang memang aset pengguna. Berkas IDE
            // dan struktur Gradle tidak ikut.
            Map<String, File> jniLibsProyek = new LinkedHashMap<String, File>();
            Map<String, File> proyek = new LinkedHashMap<String, File>();
            kumpul(projectDir, "", proyek);
            for (Map.Entry<String, File> e : proyek.entrySet()) {
                String kunciRel = e.getKey();
                if (kunciRel.equals("app/src/main/AndroidManifest.xml")
                        || kunciRel.equals("AndroidManifest.xml")
                        || kunciRel.equals("init.lua")
                        || kunciRel.equals("settings.gradle")
                        || kunciRel.equals("build.gradle")
                        || kunciRel.equals("gradle.properties")
                        || kunciRel.equals("local.properties")
                        || kunciRel.equals("README.txt")
                        || kunciRel.equals("README.md")
                        || kunciRel.startsWith(".github/")
                        || kunciRel.startsWith("tanda-tangan-bawaan/")
                        || kunciRel.startsWith("app/src/main/java/")
                        || kunciRel.startsWith("app/src/main/kotlin/")
                        || kunciRel.startsWith("app/src/main/python/")
                        || kunciRel.startsWith("app/src/main/res/")
                        || kunciRel.endsWith(".java") || kunciRel.endsWith(".kt")
                        || kunciRel.endsWith(".py")) continue;
                if (kunciRel.startsWith("app/src/main/jniLibs/")
                        && kunciRel.endsWith(".so")) {
                    jniLibsProyek.put("lib/" + kunciRel.substring("app/src/main/jniLibs/".length()),
                            e.getValue());
                    continue;
                }
                String name;
                String awalanAset = "app/src/main/assets/";
                if (kunciRel.startsWith(awalanAset)) {
                    name = "assets/" + kunciRel.substring(awalanAset.length());
                } else if (kunciRel.startsWith("app/")) {
                    continue;
                } else {
                    name = "assets/" + kunciRel;
                }
                // Namespace assets/chaquopy/ milik runtime Python: aset
                // proyek di sana (mis. sisa salinan manual) tidak boleh
                // menimpa runtime yang ditulis sesudahnya lewat dedup,
                // apalagi terkompres DEFLATED sampai AssetFinder gagal
                // membukanya (galat requirements 2026-12-31).
                if (dirPython != null && name.startsWith("assets/chaquopy/")) {
                    log.append(TeksUI.t("Aset proyek dilewati (namespace runtime Python): "))
                            .append(name).append('\n');
                    continue;
                }
                if (!ditulis.add(name)) continue;
                byte[] data = baca(e.getValue());
                boolean audio = name.endsWith(".mp3") || name.endsWith(".ogg") || name.endsWith(".wav")
                        || name.endsWith(".flac") || name.endsWith(".m4a") || name.endsWith(".aac")
                        || name.endsWith(".mid") || name.endsWith(".amr") || name.endsWith(".opus")
                        || name.endsWith(".imy");
                tambah(zos, cnt, name, data, !audio);
            }

            // Runtime Chaquopy Python: aset .imy STORED, .so/.pem kompres.
            if (dirPython != null) {
                File dirChaquopy = new File(dirPython, "chaquopy");
                int asetChaquopy = 0;
                for (String rel : BangunPython.daftarBerkas(dirChaquopy, "")) {
                    String name = "assets/chaquopy/" + rel;
                    if (!ditulis.add(name)) {
                        log.append(TeksUI.t("Aset runtime Python terlewat (nama sudah ada): "))
                                .append(name).append('\n');
                        continue;
                    }
                    tambah(zos, cnt, name, baca(new File(dirChaquopy, rel)),
                            rel.endsWith(".so") || rel.endsWith(".pem"));
                    asetChaquopy++;
                }
                File dirLibPy = new File(dirPython, "lib");
                int libChaquopy = 0;
                for (String rel : BangunPython.daftarBerkas(dirLibPy, "")) {
                    String name = "lib/" + rel;
                    if (!ditulis.add(name)) continue;
                    tambah(zos, cnt, name, baca(new File(dirLibPy, rel)), true);
                    libChaquopy++;
                }
                log.append(TeksUI.t("Runtime Python disalin ke APK: "))
                        .append(asetChaquopy)
                        .append(TeksUI.t(" aset chaquopy + "))
                        .append(libChaquopy)
                        .append(TeksUI.t(" pustaka native") + "\n");
            }
            for (Map.Entry<String, File> e : jniLibsProyek.entrySet()) {
                if (!ditulis.add(e.getKey())) continue;
                tambah(zos, cnt, e.getKey(), baca(e.getValue()), true);
            }

            // resources.arsc + res/ proyek dari base.apk hasil aapt2.
            if (baseApk != null && baseApk.isFile()) {
                ZipFile bf = new ZipFile(baseApk);
                try {
                    Enumeration<? extends ZipEntry> be = bf.entries();
                    while (be.hasMoreElements()) {
                        ZipEntry e = be.nextElement();
                        String n = e.getName();
                        if (e.isDirectory()) continue;
                        if (!n.equals("resources.arsc") && !n.startsWith("res/")) continue;
                        if (!ditulis.add(n)) continue;
                        InputStream in = bf.getInputStream(e);
                        byte[] data = bacaStream(in);
                        in.close();
                        boolean simpan = e.getMethod() == ZipEntry.STORED;
                        tambah(zos, cnt, n, data, !simpan);
                    }
                } finally {
                    bf.close();
                }
            }
        } finally {
            zos.close();
        }
        log.append(TeksUI.t("Rakit selesai: ")).append(ditulis.size()).append(TeksUI.t(" entri, ")).append(out.length()).append(TeksUI.t(" bita") + "\n");
    }

    private void kumpul(File dir, String prefix, Map<String, File> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            String rel = prefix.length() == 0 ? f.getName() : prefix + "/" + f.getName();
            if (f.isDirectory()) {
                if (prefix.length() == 0 && f.getName().equals("bin")) continue;
                kumpul(f, rel, out);
            } else {
                out.put(rel, f);
            }
        }
    }

    /** Menyalin seluruh isi folder res proyek ke folder res build (rekursif,
     *  menimpa berkas bawaan yang namanya sama). Folder proyek yang tidak ada
     *  dibiarkan begitu saja. */
    private static void salinRes(File asal, File tujuan) throws IOException {
        File[] fs = asal.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            File t = new File(tujuan, f.getName());
            if (f.isDirectory()) {
                t.mkdirs();
                salinRes(f, t);
            } else {
                salinBerkas(f, t);
            }
        }
    }

    /** Mengumpulkan berkas berakhiran tertentu dari sebuah folder (rekursif). */
    private static void kumpulBerakhiran(File dir, String akhiran, List<File> out) {
        File[] fs = dir.listFiles();
        if (fs == null) return;
        for (File f : fs) {
            if (f.isDirectory()) kumpulBerakhiran(f, akhiran, out);
            else if (f.getName().endsWith(akhiran)) out.add(f);
        }
    }

    /** Menulis satu entri; entri STORED dijajarkan ke 4 bita (syarat resources.arsc pada targetSdk 30+). */
    static void tambah(ZipOutputStream zos, Count cnt, String name, byte[] data, boolean kompres)
            throws IOException {
        zos.closeEntry();
        ZipEntry e = new ZipEntry(name);
        if (kompres) {
            e.setMethod(ZipEntry.DEFLATED);
        } else {
            e.setMethod(ZipEntry.STORED);
            e.setSize(data.length);
            e.setCompressedSize(data.length);
            CRC32 c = new CRC32();
            c.update(data);
            e.setCrc(c.getValue());
            long header = 30 + name.getBytes("UTF-8").length;
            // Extra field alignment yang sah: header ID 0xd935 +
            // ukuran + byte nol, total dipilih agar data STORED
            // mulai pada kelipatan 4. Bukan byte nol mentah.
            int sisa = (int) ((cnt.n + header) % 4);
            int totalExtra = (4 - sisa) % 4;
            if (totalExtra < 4) totalExtra += 4;
            byte[] extra = new byte[totalExtra];
            extra[0] = 0x35;
            extra[1] = (byte) 0xd9;
            extra[2] = (byte) (totalExtra - 4);
            extra[3] = 0;
            e.setExtra(extra);
        }
        zos.putNextEntry(e);
        zos.write(data);
        zos.closeEntry();
    }

    static class Count extends FilterOutputStream {
        long n;

        Count(OutputStream o) {
            super(o);
        }

        @Override
        public void write(int b) throws IOException {
            out.write(b);
            n++;
        }

        @Override
        public void write(byte[] b, int off, int len) throws IOException {
            out.write(b, off, len);
            n += len;
        }
    }

    static void salinBerkas(File from, File to) throws IOException {
        tulis(to, baca(from));
    }

    // ------------------------------------------------------------------ utilitas

    private static byte[] bacaDariZip(File zip, String name) throws IOException {
        ZipFile z = new ZipFile(zip);
        try {
            ZipEntry e = z.getEntry(name);
            if (e == null) return null;
            InputStream in = z.getInputStream(e);
            byte[] d = bacaStream(in);
            in.close();
            return d;
        } finally {
            z.close();
        }
    }

    private byte[] bacaAset(String name) throws IOException {
        InputStream in = ctx.getAssets().open(name);
        try {
            return bacaStream(in);
        } finally {
            in.close();
        }
    }

    static byte[] baca(File f) throws IOException {
        FileInputStream in = new FileInputStream(f);
        try {
            return bacaStream(in);
        } finally {
            in.close();
        }
    }

    static byte[] bacaStream(InputStream in) throws IOException {
        ByteArrayOutputStream o = new ByteArrayOutputStream();
        byte[] b = new byte[16384];
        int n;
        while ((n = in.read(b)) > 0) o.write(b, 0, n);
        return o.toByteArray();
    }

    private static void tulis(File f, String s) throws IOException {
        tulis(f, s.getBytes("UTF-8"));
    }

    static void tulis(File f, byte[] d) throws IOException {
        File p = f.getParentFile();
        if (p != null) p.mkdirs();
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(d);
        } finally {
            o.close();
        }
    }

    static void hapus(File f) {
        File[] fs = f.listFiles();
        if (fs != null) for (File c : fs) hapus(c);
        f.delete();
    }
}
