package com.androlua;

import android.content.Context;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.util.ArrayList;
import java.util.Enumeration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;

/**
 * R8 bersih untuk APK hasil semua bahasa: shrink + obfuscate menjadi
 * classes.dex (satu dex untuk proyek sederhana), tanpa kerangka Plus.
 * R8 adalah obfuscation dan shrinking, bukan enkripsi penuh; string
 * tetap terbaca. Aturan keep menjaga titik masuk manifest, layout,
 * aksesibilitas, JNI, WebView bridge, Kotlin metadata, Compose
 * consumer rules + META-INF/services, dan Chaquopy.
 */
public class R8Bersih {

    public static class Hasil {
        public final List<byte[]> dex = new ArrayList<byte[]>();
        /** META-INF/services/* dari jar program (mis. coroutines
         *  MainDispatcherFactory) yang harus ikut ke APK hasil. */
        public final Map<String, byte[]> layanan = new LinkedHashMap<String, byte[]>();
    }

    public static class Opsi {
        public File cache;
        public File androidJar;
        public List<File> classFiles;
        public List<File> programJars = new ArrayList<File>();
        /** Jar library R8 (--lib): kelasnya dipakai untuk resolusi
         *  referensi (mis. anotasi compile-time androidx.annotation)
         *  tetapi tidak ikut ke dex hasil. */
        public List<File> libraryJars = new ArrayList<File>();
        public int minApi = 21;
        public String paketProyek;
        public File aturanAapt;
        public File projectDir;
        public boolean antiTamper;
        public boolean kotlin;
        public boolean compose;
        public boolean chaquopy;
    }

    static Hasil jalankan(Context ctx, Opsi o) throws Exception {
        File r8Jar = ekstrak(ctx, "alat/r8-dex.jar", new File(o.cache, "r8-dex.jar"));
        File hostJar = ekstrak(ctx, "alat/host-python.jar", new File(o.cache, "host-python.jar"));
        File odex = new File(o.cache, "odex-r8");
        odex.mkdirs();
        Object r8Cl = buatDexClassLoader(r8Jar, odex, R8Bersih.class.getClassLoader());

        Hasil hasil = new Hasil();
        List<String> keepLayanan = new ArrayList<String>();
        List<File> aturanKonsumen = new ArrayList<File>();
        int nomorAturan = 0;
        for (File jar : o.programJars) {
            if (jar == null || !jar.isFile()) continue;
            ZipFile zf = new ZipFile(jar);
            try {
                Enumeration<? extends ZipEntry> en = zf.entries();
                while (en.hasMoreElements()) {
                    ZipEntry e = en.nextElement();
                    String n = e.getName();
                    if (e.isDirectory()) continue;
                    if (n.startsWith("META-INF/services/")) {
                        byte[] data = baca(zf.getInputStream(e));
                        hasil.layanan.put(n, data);
                        String isi = new String(data, "UTF-8");
                        for (String baris : isi.split("\\r?\\n")) {
                            String kelas = baris.split("#")[0].trim();
                            if (kelas.length() > 0) keepLayanan.add(kelas);
                        }
                    } else if ((n.startsWith("META-INF/proguard/")
                            || n.startsWith("META-INF/com.android.tools/proguard/"))
                            && n.endsWith(".pro")) {
                        File f = new File(o.cache, "konsumen-" + (nomorAturan++) + ".pro");
                        tulis(f, baca(zf.getInputStream(e)));
                        aturanKonsumen.add(f);
                    }
                }
            } finally {
                zf.close();
            }
        }

        File aturan = new File(o.cache, "r8-bersih.pro");
        tulis(aturan, aturanKeep(o, keepLayanan).getBytes("UTF-8"));

        File dexOut = new File(o.cache, "dexout-r8-bersih");
        dexOut.mkdirs();
        List<String> args = new ArrayList<String>();
        args.add("--release");
        args.add("--min-api");
        args.add(String.valueOf(o.minApi));
        args.add("--lib");
        args.add(o.androidJar.getPath());
        for (File jar : o.libraryJars) {
            if (jar != null && jar.isFile()) {
                args.add("--lib");
                args.add(jar.getPath());
            }
        }
        if (o.aturanAapt != null && o.aturanAapt.isFile() && o.aturanAapt.length() > 0) {
            args.add("--pg-conf");
            args.add(o.aturanAapt.getPath());
        }
        for (File f : aturanKonsumen) {
            args.add("--pg-conf");
            args.add(f.getPath());
        }
        args.add("--pg-conf");
        args.add(aturan.getPath());
        if (o.projectDir != null) {
            File aturanProyek = new File(o.projectDir, "app/proguard-rules.pro");
            if (aturanProyek.isFile() && aturanProyek.length() > 0) {
                args.add("--pg-conf");
                args.add(aturanProyek.getPath());
            }
        }
        args.add("--output");
        args.add(dexOut.getPath());
        for (File f : o.classFiles) args.add(f.getPath());
        for (File jar : o.programJars) {
            if (jar != null && jar.isFile()) args.add(jar.getPath());
        }
        args.add(hostJar.getPath());

        Class<?> cR8 = loadClass(r8Cl, "com.android.tools.r8.R8");
        try {
            cR8.getMethod("main", String[].class)
                    .invoke(null, (Object) args.toArray(new String[0]));
        } catch (java.lang.reflect.InvocationTargetException ite) {
            Throwable penyebab = ite.getCause();
            if (penyebab instanceof Exception) throw (Exception) penyebab;
            if (penyebab instanceof Error) throw (Error) penyebab;
            throw ite;
        }
        // classes.dex dulu, lalu classes2.dex dan seterusnya bila
        // proyek memang terlalu besar untuk satu dex.
        for (int i = 1; ; i++) {
            File f = new File(dexOut, i == 1 ? "classes.dex" : "classes" + i + ".dex");
            if (!f.isFile()) break;
            hasil.dex.add(BangunLokal.baca(f));
        }
        if (hasil.dex.isEmpty())
            throw new IOException(TeksUI.t("D8 tidak menghasilkan classes.dex"));
        return hasil;
    }

    private static String aturanKeep(Opsi o, List<String> keepLayanan) {
        StringBuilder r = new StringBuilder();
        if (o.paketProyek != null && o.paketProyek.length() > 0) {
            r.append("-keep class ").append(o.paketProyek).append(".MainActivity { <init>(); }\n");
        }
        // Kelas host yang disebut manifest hasil dijaga penuh, bukan
        // hanya constructor: method override/refleksi tidak boleh
        // ter-shrink sampai aplikasi hasil crash sebelum Activity.
        r.append("-keep class android.content.FileProvider { *; }\n");
        r.append("-keep class android.content.FileProvider$* { *; }\n");
        if (o.antiTamper) {
            r.append("-keep class app.perisai.PerisaiAplikasi { *; }\n");
            r.append("-keep class app.perisai.Perisai { *; }\n");
            r.append("-keep class app.perisai.Perisai$* { *; }\n");
            r.append("-keep class app.perisai.LayarPerisaiActivity { *; }\n");
        }
        r.append("-keep class * extends android.app.Application { <init>(); }\n");
        r.append("-keep class * extends android.app.Activity { <init>(); }\n");
        r.append("-keep class * extends android.app.Service { <init>(); }\n");
        r.append("-keep class * extends android.content.BroadcastReceiver { <init>(); }\n");
        r.append("-keep class * extends android.content.ContentProvider { <init>(); }\n");
        r.append("-keep class * extends android.accessibilityservice.AccessibilityService { <init>(); }\n");
        r.append("-keep class * extends android.view.View { <init>(android.content.Context); <init>(android.content.Context, android.util.AttributeSet); <init>(android.content.Context, android.util.AttributeSet, int); }\n");
        r.append("-keepclassmembers class * { public void *(android.view.View); }\n");
        r.append("-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }\n");
        r.append("-keepclasseswithmembernames class * { native <methods>; }\n");
        r.append("-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }\n");
        r.append("-keep class * implements android.os.Parcelable { public static final android.os.Parcelable$Creator *; }\n");
        r.append("-keepclassmembers class * implements java.io.Serializable { static final long serialVersionUID; private static final java.io.ObjectStreamField[] serialPersistentFields; !static !transient <fields>; private void writeObject(java.io.ObjectOutputStream); private void readObject(java.io.ObjectInputStream); java.lang.Object writeReplace(); java.lang.Object readResolve(); }\n");
        r.append("-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault\n");
        r.append("-keepclassmembers class **.R$* { public static <fields>; }\n");
        r.append("-dontwarn org.jetbrains.annotations.**\n");
        if (o.kotlin || o.compose) {
            r.append("-keep class kotlin.Metadata { *; }\n");
            r.append("-keepclassmembers class **$WhenMappings { <fields>; }\n");
            r.append("-dontwarn kotlin.**\n");
        }
        if (o.compose) {
            // Consumer rules resmi AAR Compose ui/runtime 1.4.3 dan
            // lifecycle-runtime 2.6.1 (tidak ikut di jar gabungan).
            r.append("-dontwarn android.view.RenderNode\n");
            r.append("-dontwarn android.view.DisplayListCanvas\n");
            r.append("-keepclassmembers class androidx.compose.ui.platform.ViewLayerContainer { protected void dispatchGetDisplayList(); }\n");
            r.append("-keepclassmembers class androidx.compose.ui.platform.AndroidComposeView { android.view.View findViewByAccessibilityIdTraversal(int); }\n");
            r.append("-keep,allowshrinking class * extends androidx.compose.ui.node.ModifierNodeElement\n");
            r.append("-assumenosideeffects public class androidx.compose.runtime.ComposerKt { void sourceInformation(androidx.compose.runtime.Composer,java.lang.String); void sourceInformationMarkerStart(androidx.compose.runtime.Composer,int,java.lang.String); void sourceInformationMarkerEnd(androidx.compose.runtime.Composer); }\n");
            r.append("-keepclassmembers enum androidx.lifecycle.Lifecycle$Event { <fields>; }\n");
            r.append("-keep !interface * implements androidx.lifecycle.LifecycleObserver { }\n");
            r.append("-keep class * implements androidx.lifecycle.GeneratedAdapter { <init>(...); }\n");
            r.append("-keepclassmembers class ** { @androidx.lifecycle.OnLifecycleEvent *; }\n");
            r.append("-keepclassmembers class androidx.lifecycle.ReportFragment$LifecycleCallbacks { *; }\n");
        }
        if (o.chaquopy) {
            r.append("-keep class com.chaquo.python.** { *; }\n");
        }
        for (String kelas : keepLayanan) {
            r.append("-keep class ").append(kelas).append(" { <init>(); }\n");
        }
        return r.toString();
    }

    private static File ekstrak(Context ctx, String nama, File tujuan) throws IOException {
        // Selalu ekstrak ulang: cache lama tidak boleh menyisakan
        // R8 versi lama sesudah Plus diperbarui.
        if (tujuan.isFile()) tujuan.delete();
        InputStream in = ctx.getAssets().open(nama);
        try {
            tulis(tujuan, baca(in));
        } finally {
            in.close();
        }
        return tujuan;
    }

    private static byte[] baca(InputStream in) throws IOException {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buf = new byte[65536];
        int n;
        while ((n = in.read(buf)) != -1) out.write(buf, 0, n);
        return out.toByteArray();
    }

    private static void tulis(File f, byte[] data) throws IOException {
        if (f.getParentFile() != null) f.getParentFile().mkdirs();
        FileOutputStream o = new FileOutputStream(f);
        try {
            o.write(data);
        } finally {
            o.close();
        }
    }

    private static Object buatDexClassLoader(File jar, File odex, ClassLoader induk) throws Exception {
        Class<?> c = Class.forName("dalvik.system.DexClassLoader");
        return c.getConstructor(String.class, String.class, String.class, ClassLoader.class)
                .newInstance(jar.getPath(), odex.getPath(), null, induk);
    }

    private static Class<?> loadClass(Object dexClassLoader, String nama) throws Exception {
        Method m = dexClassLoader.getClass().getMethod("loadClass", String.class);
        return (Class<?>) m.invoke(dexClassLoader, nama);
    }
}
