package com.androlua;

import java.io.File;

/**
 * Perintah "Bangun di Terminal".
 *
 * Murni Java (tanpa API Android) supaya bisa diuji lewat JRE.
 * Aturan Master: TANPA Gradle wrapper, Gradle 8.7. Jadi gradlew
 * proyek TIDAK dipakai walau ada; perintah selalu memanggil skrip
 * kausar-bangun (AlatBangunTerminal, dipasang TerminalActivity ke
 * $PREFIX/bin) yang memeriksa/mengunduh JDK, Gradle 8.7, Android
 * SDK, dan kebutuhan NDK, lalu menjalankan gradle assembleDebug.
 *
 *  - ada settings.gradle(.kts)/build.gradle(.kts)
 *      -> sh "$PREFIX/bin/kausar-bangun" '<folder proyek>'
 *  - tidak ada keduanya
 *      -> cd '<folder>' saja, beserta petunjuk jujur bahwa proyek
 *         ini tidak punya berkas Gradle.
 */
public class PerintahBangun {
    private PerintahBangun() {
    }

    /** Hasil perhitungan perintah bangun untuk satu folder proyek. */
    public static class Hasil {
        /** Perintah yang sudah diisi di Terminal. */
        public final String perintah;
        /** true bila ada berkas Gradle (settings/build .gradle/.kts). */
        public final boolean adaGradle;
        /** Petunjuk tambahan (kosong bila adaGradle). */
        public final String petunjuk;

        public Hasil(String perintah, boolean adaGradle, String petunjuk) {
            this.perintah = perintah;
            this.adaGradle = adaGradle;
            this.petunjuk = petunjuk;
        }
    }

    /** Kutip satu argumen untuk shell POSIX (tanda kutip tunggal). */
    public static String kutipShell(String s) {
        if (s == null) s = "";
        return "'" + s.replace("'", "'\\''") + "'";
    }

    /** Hitung perintah bangun untuk folder proyek. */
    public static Hasil untuk(File folderProyek) {
        String folder = folderProyek == null ? "" : folderProyek.getAbsolutePath();
        if (adaGradle(folderProyek)) {
            return new Hasil(
                    "sh \"$PREFIX/bin/kausar-bangun\" " + kutipShell(folder),
                    true, "");
        }
        return new Hasil("cd " + kutipShell(folder),
                false,
                TeksUI.t("Proyek ini tidak punya berkas Gradle (settings.gradle/build.gradle), ")
                        + TeksUI.t("jadi perintah bangun Gradle tidak bisa dijalankan di sini. ")
                        + TeksUI.t("Bangun proyek lewat menu \"Bangun proyek\" di Kelola Project, ")
                        + TeksUI.t("atau lewat GitHub Actions."));
    }

    /** true bila folder proyek punya berkas Gradle. */
    public static boolean adaGradle(File folderProyek) {
        if (folderProyek == null) return false;
        return new File(folderProyek, "settings.gradle").isFile()
                || new File(folderProyek, "settings.gradle.kts").isFile()
                || new File(folderProyek, "build.gradle").isFile()
                || new File(folderProyek, "build.gradle.kts").isFile();
    }
}
