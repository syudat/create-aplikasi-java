package com.androlua;

import android.content.Context;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;

/**
 * Alat "Bangun di Terminal" untuk Terminal Kausar.
 *
 * Memasang skrip POSIX sh {@code kausar-bangun} ke $PREFIX/bin.
 * Skrip itu (dijalankan lewat {@code sh "$PREFIX/bin/kausar-bangun"
 * '<folder proyek>'}, jadi tidak bergantung izin exec berkas) akan:
 *  1. memeriksa folder proyek punya berkas Gradle
 *     (settings.gradle(.kts) / build.gradle(.kts));
 *  2. memastikan JDK ada (bila belum: pkg install openjdk-17 dari
 *     repository resmi Termux, cadangan openjdk-21);
 *  3. memastikan Gradle 8.7 ada di ~/.gradle-dist/gradle-8.7
 *     (bila belum: unduh gradle-8.7-bin.zip dari services.gradle.org;
 *     TIDAK memakai gradlew/wrapper proyek dan TIDAK memakai paket
 *     gradle Termux yang versinya tidak terkendali);
 *  4. memastikan Android SDK ada di ~/android-sdk (bila belum: unduh
 *     cmdline-tools resmi Google, lalu sdkmanager memasang
 *     platform-tools, platforms;android-<compileSdk proyek>, dan
 *     build-tools;34.0.0), plus aapt2 ARM dari pkg Termux yang
 *     diarahkan lewat android.aapt2FromMavenOverride karena aapt2
 *     bawaan SDK Google adalah biner x86_64;
 *  5. mendeteksi kebutuhan NDK (externalNativeBuild / src/main/cpp):
 *     bila ~/android-ndk ada dipakai, bila belum ada dipasang
 *     clang/cmake/ninja/make lewat pkg lalu berhenti dengan pesan
 *     jujur — NDK penuh TIDAK diklaim tersedia sebelum terbukti;
 *  6. menulis sdk.dir (dan ndk.dir bila ada) ke local.properties
 *     proyek tanpa menghapus baris lain, lalu menjalankan
 *     gradle assembleDebug --no-daemon di folder proyek.
 *
 * Setiap tahap mencetak kemajuan dan galat yang jelas di terminal.
 * Bila semua alat sudah ada, langsung bangun tanpa unduhan.
 */
public class AlatBangunTerminal {
    private AlatBangunTerminal() {
    }

    /** Nama skrip bangun di $PREFIX/bin. */
    public static final String NAMA_SKRIP = "kausar-bangun";
    /** Versi Gradle yang dipakai bangun di terminal (tanpa wrapper). */
    public static final String VERSI_GRADLE = "8.7";

    /**
     * Pasang/perbarui skrip kausar-bangun di $PREFIX/bin.
     * Idempoten: berkas hanya ditulis ulang bila isinya berubah.
     * Mengembalikan berkas skrip, atau null bila gagal menulis.
     */
    public static File pasangSkrip(Context ctx) {
        try {
            File bin = new File(BootstrapTermux.prefixAplikasi(ctx), "bin");
            bin.mkdirs();
            File skrip = new File(bin, NAMA_SKRIP);
            String isi = isiSkrip();
            if (skrip.isFile() && isi.equals(bacaTeks(skrip))) {
                skrip.setExecutable(true, false);
                return skrip;
            }
            FileOutputStream out = new FileOutputStream(skrip);
            try {
                out.write(isi.getBytes("UTF-8"));
                out.flush();
            } finally {
                out.close();
            }
            skrip.setExecutable(true, false);
            return skrip;
        } catch (Throwable t) {
            return null;
        }
    }

    /** true bila JDK terpasang di prefix (openjdk-17 atau openjdk-21). */
    public static boolean adaJdk(Context ctx) {
        File jvm = new File(BootstrapTermux.prefixAplikasi(ctx), "lib/jvm");
        return new File(jvm, "java-17-openjdk/bin/java").isFile()
                || new File(jvm, "java-21-openjdk/bin/java").isFile()
                || new File(BootstrapTermux.prefixAplikasi(ctx), "bin/java").exists();
    }

    /** true bila Gradle 8.7 sudah terunduh di ~/.gradle-dist. */
    public static boolean adaGradle87(Context ctx) {
        return new File(homeAplikasi(ctx),
                ".gradle-dist/gradle-" + VERSI_GRADLE + "/bin/gradle").isFile();
    }

    /** true bila Android SDK (platform) sudah ada di ~/android-sdk. */
    public static boolean adaSdk(Context ctx) {
        File platforms = new File(homeAplikasi(ctx), "android-sdk/platforms");
        String[] isi = platforms.list();
        return isi != null && isi.length > 0;
    }

    /** true bila NDK penuh ada di ~/android-ndk (belum tentu terbukti jalan). */
    public static boolean adaNdk(Context ctx) {
        return new File(homeAplikasi(ctx), "android-ndk/source.properties").isFile();
    }

    static File homeAplikasi(Context ctx) {
        return new File(ctx.getFilesDir(), "home");
    }

    private static String bacaTeks(File f) {
        try {
            FileInputStream in = new FileInputStream(f);
            try {
                byte[] buf = new byte[(int) Math.min(f.length(), 262144)];
                int total = 0;
                int n;
                while (total < buf.length && (n = in.read(buf, total, buf.length - total)) > 0) {
                    total += n;
                }
                return new String(buf, 0, total, "UTF-8");
            } finally {
                in.close();
            }
        } catch (Throwable t) {
            return "";
        }
    }

    /** Isi skrip kausar-bangun (POSIX sh, tanpa bashism). */
    static String isiSkrip() {
        return "#!/bin/sh\n"
                + "# kausar-bangun: bangun proyek Android di Terminal Kausar.\n"
                + "# Gradle 8.7 tanpa wrapper. Alat yang belum ada diunduh\n"
                + "# dari repository resmi Termux (pkg) / Gradle / Google.\n"
                + "PROJ=\"$1\"\n"
                + "if [ -z \"$PROJ\" ]; then PROJ=\"$PWD\"; fi\n"
                + "if [ ! -d \"$PROJ\" ]; then echo \"Folder proyek tidak ditemukan: $PROJ\"; exit 2; fi\n"
                + "if [ ! -f \"$PROJ/settings.gradle\" ] && [ ! -f \"$PROJ/settings.gradle.kts\" ]"
                + " && [ ! -f \"$PROJ/build.gradle\" ] && [ ! -f \"$PROJ/build.gradle.kts\" ]; then\n"
                + "  echo \"Bukan proyek Gradle: tidak ada settings.gradle/build.gradle di $PROJ\"\n"
                + "  echo \"Bangun lewat menu Bangun proyek di Kelola Project, atau GitHub Actions.\"\n"
                + "  exit 2\n"
                + "fi\n"
                + "echo \"=== Bangun di Terminal Kausar ===\"\n"
                + "echo \"Proyek : $PROJ\"\n"
                + "echo \"HOME   : $HOME\"\n"
                + "echo \"PREFIX : $PREFIX\"\n"
                + "gagal() { echo \"GAGAL: $1\"; exit \"${2:-1}\"; }\n"
                + "butuh_pkg() {\n"
                + "  if [ ! -x \"$PREFIX/bin/pkg\" ]; then\n"
                + "    gagal \"Lingkungan Termux belum dipasang, jadi pkg belum bisa dipakai. Tekan tombol Pasang Termux di Terminal dulu, lalu ulangi.\" 2\n"
                + "  fi\n"
                + "}\n"
                + "pasang_pkg() {\n"
                + "  butuh_pkg\n"
                + "  echo \"Memasang paket dari repository resmi Termux: $*\"\n"
                + "  pkg install -y \"$@\" || gagal \"pkg install $* gagal. Periksa internet lalu ulangi.\"\n"
                + "}\n"
                + "# --- 1/5 JDK ---\n"
                + "echo \"[1/5] Memeriksa JDK...\"\n"
                + "if [ -x \"$PREFIX/lib/jvm/java-17-openjdk/bin/java\" ]; then\n"
                + "  JAVA_HOME=\"$PREFIX/lib/jvm/java-17-openjdk\"\n"
                + "elif [ -x \"$PREFIX/lib/jvm/java-21-openjdk/bin/java\" ]; then\n"
                + "  JAVA_HOME=\"$PREFIX/lib/jvm/java-21-openjdk\"\n"
                + "elif command -v java >/dev/null 2>&1; then\n"
                + "  JAVA_HOME=\"\"\n"
                + "else\n"
                + "  echo \"JDK belum ada, mengunduh openjdk-17...\"\n"
                + "  butuh_pkg\n"
                + "  pkg install -y openjdk-17 || pkg install -y openjdk-21"
                + " || gagal \"Memasang JDK gagal. Periksa internet lalu ulangi.\"\n"
                + "  if [ -x \"$PREFIX/lib/jvm/java-17-openjdk/bin/java\" ]; then\n"
                + "    JAVA_HOME=\"$PREFIX/lib/jvm/java-17-openjdk\"\n"
                + "  elif [ -x \"$PREFIX/lib/jvm/java-21-openjdk/bin/java\" ]; then\n"
                + "    JAVA_HOME=\"$PREFIX/lib/jvm/java-21-openjdk\"\n"
                + "  fi\n"
                + "fi\n"
                + "if [ -n \"$JAVA_HOME\" ]; then export JAVA_HOME; PATH=\"$JAVA_HOME/bin:$PATH\"; export PATH; fi\n"
                + "command -v java >/dev/null 2>&1 || gagal \"java tetap tidak ditemukan sesudah pemasangan JDK.\"\n"
                + "java -version 2>&1 | head -1\n"
                + "# --- alat unduh/ekstrak ---\n"
                + "if ! command -v curl >/dev/null 2>&1 && ! command -v wget >/dev/null 2>&1; then pasang_pkg curl; fi\n"
                + "if ! command -v unzip >/dev/null 2>&1; then pasang_pkg unzip; fi\n"
                + "unduh() {\n"
                + "  echo \"Mengunduh $2\"\n"
                + "  if command -v curl >/dev/null 2>&1; then\n"
                + "    curl -fL --retry 3 -o \"$1\" \"$2\" || gagal \"Unduhan gagal: $2\"\n"
                + "  else\n"
                + "    wget -O \"$1\" \"$2\" || gagal \"Unduhan gagal: $2\"\n"
                + "  fi\n"
                + "}\n"
                + "# --- 2/5 Gradle 8.7 (tanpa wrapper) ---\n"
                + "echo \"[2/5] Memeriksa Gradle 8.7...\"\n"
                + "GRADLE=\"$HOME/.gradle-dist/gradle-8.7/bin/gradle\"\n"
                + "if [ ! -f \"$GRADLE\" ]; then\n"
                + "  echo \"Gradle 8.7 belum ada, mengunduh sekali saja (sekitar 110 MB)...\"\n"
                + "  mkdir -p \"$HOME/.gradle-dist\" \"$TMPDIR/gradlex\" || gagal \"Tidak bisa membuat folder Gradle.\"\n"
                + "  unduh \"$TMPDIR/gradle-8.7-bin.zip\""
                + " \"https://services.gradle.org/distributions/gradle-8.7-bin.zip\"\n"
                + "  unzip -q -o \"$TMPDIR/gradle-8.7-bin.zip\" -d \"$HOME/.gradle-dist\""
                + " || gagal \"Berkas Gradle rusak, ulangi bangun.\"\n"
                + "  rm -f \"$TMPDIR/gradle-8.7-bin.zip\"\n"
                + "fi\n"
                + "[ -f \"$GRADLE\" ] || gagal \"Gradle 8.7 tidak ditemukan di $GRADLE\"\n"
                + "chmod 755 \"$GRADLE\" 2>/dev/null\n"
                + "echo \"Gradle: $GRADLE\"\n"
                + "# --- 3/5 Android SDK ---\n"
                + "echo \"[3/5] Memeriksa Android SDK...\"\n"
                + "SDK=\"$HOME/android-sdk\"\n"
                + "CS=$(grep -rhoE 'compileSdk[[:space:]=]*[0-9]+' \"$PROJ/build.gradle\" \"$PROJ/build.gradle.kts\""
                + " \"$PROJ/app/build.gradle\" \"$PROJ/app/build.gradle.kts\" 2>/dev/null"
                + " | grep -oE '[0-9]+' | head -1)\n"
                + "if [ -z \"$CS\" ]; then CS=34; fi\n"
                + "echo \"compileSdk proyek: $CS\"\n"
                + "if [ ! -d \"$SDK/platforms/android-$CS\" ] || [ ! -d \"$SDK/build-tools\" ]; then\n"
                + "  if [ ! -f \"$SDK/cmdline-tools/latest/bin/sdkmanager\" ]; then\n"
                + "    echo \"cmdline-tools SDK belum ada, mengunduh dari Google...\"\n"
                + "    mkdir -p \"$SDK/cmdline-tools\" \"$TMPDIR/cmdtoolsx\" || gagal \"Tidak bisa membuat folder SDK.\"\n"
                + "    unduh \"$TMPDIR/cmdline-tools.zip\""
                + " \"https://dl.google.com/android/repository/commandlinetools-linux-11076708_latest.zip\"\n"
                + "    unzip -q -o \"$TMPDIR/cmdline-tools.zip\" -d \"$TMPDIR/cmdtoolsx\""
                + " || gagal \"Berkas cmdline-tools rusak, ulangi bangun.\"\n"
                + "    rm -rf \"$SDK/cmdline-tools/latest\"\n"
                + "    mv \"$TMPDIR/cmdtoolsx/cmdline-tools\" \"$SDK/cmdline-tools/latest\""
                + " || gagal \"Tidak bisa menaruh cmdline-tools ke $SDK\"\n"
                + "    rm -f \"$TMPDIR/cmdline-tools.zip\"\n"
                + "  fi\n"
                + "  echo \"Memasang platform-tools, platforms;android-$CS, build-tools;34.0.0 (unduhan besar)...\"\n"
                + "  yes | sh \"$SDK/cmdline-tools/latest/bin/sdkmanager\" --sdk_root=\"$SDK\" --licenses >/dev/null 2>&1\n"
                + "  sh \"$SDK/cmdline-tools/latest/bin/sdkmanager\" --sdk_root=\"$SDK\""
                + " \"platform-tools\" \"platforms;android-$CS\" \"build-tools;34.0.0\""
                + " || gagal \"sdkmanager gagal memasang SDK. Periksa internet/ruang simpan lalu ulangi.\"\n"
                + "fi\n"
                + "[ -d \"$SDK/platforms/android-$CS\" ] || gagal \"Platform android-$CS belum ada di $SDK\"\n"
                + "export ANDROID_HOME=\"$SDK\" ANDROID_SDK_ROOT=\"$SDK\"\n"
                + "# aapt2 SDK Google itu x86_64; di HP ARM pakai aapt2 Termux.\n"
                + "if [ ! -x \"$PREFIX/bin/aapt2\" ]; then pasang_pkg aapt2; fi\n"
                + "mkdir -p \"$HOME/.gradle\"\n"
                + "GP=\"$HOME/.gradle/gradle.properties\"\n"
                + "touch \"$GP\"\n"
                + "if ! grep -q '^android.aapt2FromMavenOverride=' \"$GP\" 2>/dev/null; then\n"
                + "  echo \"android.aapt2FromMavenOverride=$PREFIX/bin/aapt2\" >> \"$GP\"\n"
                + "fi\n"
                + "# --- 4/5 NDK (hanya bila proyek butuh kode native) ---\n"
                + "echo \"[4/5] Memeriksa kebutuhan NDK...\"\n"
                + "BUTUH_NDK=0\n"
                + "if grep -rq 'externalNativeBuild' \"$PROJ/build.gradle\" \"$PROJ/build.gradle.kts\""
                + " \"$PROJ/app/build.gradle\" \"$PROJ/app/build.gradle.kts\" 2>/dev/null; then BUTUH_NDK=1; fi\n"
                + "if [ -d \"$PROJ/app/src/main/cpp\" ] || [ -d \"$PROJ/src/main/cpp\" ]; then BUTUH_NDK=1; fi\n"
                + "NDK=\"$HOME/android-ndk\"\n"
                + "if [ \"$BUTUH_NDK\" = 1 ]; then\n"
                + "  if [ -f \"$NDK/source.properties\" ]; then\n"
                + "    echo \"NDK ditemukan: $NDK\"\n"
                + "  else\n"
                + "    echo \"Proyek ini butuh NDK, tetapi NDK penuh belum ada di $NDK.\"\n"
                + "    echo \"Memasang alat native dasar dari Termux (clang, cmake, ninja, make)...\"\n"
                + "    pasang_pkg clang cmake ninja make\n"
                + "    echo \"Alat native dasar terpasang, tetapi itu BUKAN NDK penuh dan belum terbukti cukup untuk proyek ini.\"\n"
                + "    echo \"Unduh NDK untuk Termux (android-ndk-r29-aarch64.tar.xz) ke folder Download,\"\n"
                + "    echo \"ekstrak isinya ke $NDK, lalu ulangi bangun. Bangun dihentikan di sini.\"\n"
                + "    exit 3\n"
                + "  fi\n"
                + "else\n"
                + "  echo \"Proyek tidak butuh NDK.\"\n"
                + "fi\n"
                + "# --- local.properties (baris lain dipertahankan) ---\n"
                + "LP=\"$PROJ/local.properties\"\n"
                + "touch \"$LP\" 2>/dev/null\n"
                + "grep -v '^sdk.dir=' \"$LP\" 2>/dev/null | grep -v '^ndk.dir=' > \"$TMPDIR/local.properties.baru\" || true\n"
                + "echo \"sdk.dir=$SDK\" >> \"$TMPDIR/local.properties.baru\"\n"
                + "if [ \"$BUTUH_NDK\" = 1 ]; then echo \"ndk.dir=$NDK\" >> \"$TMPDIR/local.properties.baru\"; fi\n"
                + "cat \"$TMPDIR/local.properties.baru\" > \"$LP\" || gagal \"Tidak bisa menulis $LP\"\n"
                + "# --- 5/5 Bangun ---\n"
                + "echo \"[5/5] Menjalankan gradle assembleDebug di $PROJ ...\"\n"
                + "cd \"$PROJ\" || gagal \"Tidak bisa masuk folder proyek $PROJ\"\n"
                + "sh \"$GRADLE\" assembleDebug --no-daemon\n"
                + "KODE=$?\n"
                + "if [ \"$KODE\" = 0 ]; then\n"
                + "  echo \"=== BANGUN BERHASIL ===\"\n"
                + "  find \"$PROJ\" -path '*outputs/apk*' -name '*.apk' 2>/dev/null\n"
                + "else\n"
                + "  echo \"=== BANGUN GAGAL (kode $KODE). Baca galat Gradle di atas. ===\"\n"
                + "fi\n"
                + "exit \"$KODE\"\n";
    }
}
