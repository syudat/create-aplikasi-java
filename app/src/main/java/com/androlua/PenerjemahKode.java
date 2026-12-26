package com.androlua;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Penerjemah Kode (Tahap 3H) — menerjemahkan kode antar bahasa secara
 * lokal (aturan pola, tanpa internet).
 *
 * Arah yang didukung:
 *  - "java-kotlin" : Java -> Kotlin
 *
 * Murni Java (tanpa API Android) supaya bisa diuji lewat JRE.
 * Aturan: baris demi baris, menjaga indentasi. Baris yang tidak
 * dikenali TIDAK dihapus: disimpan apa adanya dengan penanda
 * "TIDAK DITERJEMAHKAN" dan dicatat di Hasil.tidakDiterjemahkan
 * beserta nomor barisnya. Perkiraan (mis. for pairs, static di
 * Kotlin) ditandai "PERKIRAAN" di baris yang sama.
 *
 * Batasan jujur: ini penerjemah pola, bukan kompiler. Struktur
 * bersarang yang dalam, string berisi kata kunci, dan pola di luar
 * daftar di bawah bisa salah diterjemahkan — selalu periksa hasil
 * sebelum dipakai (dan uji dengan ECJ bila memungkinkan).
 */
public class PenerjemahKode {
    public static final String JAVA_KOTLIN = "java-kotlin";

    public static final String[] ARAH = {JAVA_KOTLIN};

    /** Hasil terjemahan satu berkas. */
    public static class Hasil {
        /** Kode hasil terjemahan (termasuk baris kepala penjelasan). */
        public final String kode;
        /** "baris N: <isi>" untuk tiap baris yang tidak bisa diterjemahkan. */
        public final List<String> tidakDiterjemahkan;
        public final int barisMasuk;
        public final int barisKeluar;

        public Hasil(String kode, List<String> tidakDiterjemahkan,
                     int barisMasuk, int barisKeluar) {
            this.kode = kode;
            this.tidakDiterjemahkan = tidakDiterjemahkan;
            this.barisMasuk = barisMasuk;
            this.barisKeluar = barisKeluar;
        }

        public boolean adaYangGagal() {
            return !tidakDiterjemahkan.isEmpty();
        }
    }

    private PenerjemahKode() {
    }

    /** Label tampilan untuk tiap arah (dipakai dialog pilih arah). */
    public static String labelArah(String arah) {
        if (JAVA_KOTLIN.equals(arah)) return "Java \u2192 Kotlin";
        return arah;
    }

    /** Ekstensi berkas hasil untuk arah tertentu. */
    public static String ekstensiHasil(String arah) {
        if (JAVA_KOTLIN.equals(arah)) return "kt";
        return "txt";
    }

    /** Nama berkas hasil dari nama sumber (tidak pernah menimpa asli). */
    public static String namaBerkasHasil(String namaSumber, String arah) {
        String dasar = namaSumber == null ? "kode" : namaSumber;
        int titik = dasar.lastIndexOf('.');
        if (titik > 0) dasar = dasar.substring(0, titik);
        return dasar + "-terjemahan." + ekstensiHasil(arah);
    }

    /** Terjemahkan kode sumber ke arah yang diminta. */
    public static Hasil terjemah(String kode, String arah) {
        if (kode == null) kode = "";
        if (JAVA_KOTLIN.equals(arah)) return terjemahJavaKeKotlin(kode);
        List<String> gagal = new ArrayList<>();
        gagal.add(TeksUI.t("arah tidak dikenal: ") + arah);
        return new Hasil(kode, gagal, 0, 0);
    }

    // ======================= util bersama =======================

    private static String indent(String baris) {
        int i = 0;
        while (i < baris.length() && (baris.charAt(i) == ' ' || baris.charAt(i) == '\t')) i++;
        return baris.substring(0, i);
    }

    private static String gantiKata(String teks, String dari, String ke) {
        return teks.replaceAll("(?<!\\w)" + Pattern.quote(dari) + "(?!\\w)",
                Matcher.quoteReplacement(ke));
    }

    // ======================= Java -> Kotlin =======================

    private static String petakanTipe(String tipe) {
        String t = tipe.trim();
        t = gantiKata(t, "int", "Int");
        t = gantiKata(t, "long", "Long");
        t = gantiKata(t, "double", "Double");
        t = gantiKata(t, "float", "Float");
        t = gantiKata(t, "boolean", "Boolean");
        t = gantiKata(t, "char", "Char");
        t = gantiKata(t, "byte", "Byte");
        t = gantiKata(t, "short", "Short");
        t = gantiKata(t, "Integer", "Int");
        t = gantiKata(t, "Long", "Long");
        t = gantiKata(t, "Double", "Double");
        t = gantiKata(t, "Float", "Float");
        t = gantiKata(t, "Boolean", "Boolean");
        t = gantiKata(t, "Character", "Char");
        t = gantiKata(t, "Object", "Any");
        t = t.replace("ArrayList<", "MutableList<");
        t = t.replace("HashMap<", "MutableMap<");
        return t;
    }

    private static String eksprJavaKeKotlin(String ekspr) {
        String e = ekspr;
        e = e.replace("System.out.println(", "println(");
        e = e.replace("System.out.print(", "print(");
        e = e.replaceAll("new\\s+ArrayList\\s*<([^>]*)>\\s*\\(\\s*\\)", "mutableListOf<$1>()");
        e = e.replaceAll("new\\s+ArrayList\\s*\\(\\s*\\)", "mutableListOf()");
        e = e.replaceAll("new\\s+HashMap\\s*<([^>]*)>\\s*\\(\\s*\\)", "mutableMapOf<$1>()");
        e = e.replaceAll("new\\s+HashMap\\s*\\(\\s*\\)", "mutableMapOf()");
        e = e.replaceAll("new\\s+([A-Za-z_][A-Za-z0-9_]*)\\s*\\(", "$1(");
        e = gantiKata(e, "instanceof", "is");
        return e;
    }

    private static Hasil terjemahJavaKeKotlin(String kode) {
        String[] baris = kode.split("\n", -1);
        List<String> gagal = new ArrayList<>();
        StringBuilder keluar = new StringBuilder();
        keluar.append("// Hasil terjemahan otomatis Java -> Kotlin (aturan pola, periksa sebelum dipakai).\n");
        int diterjemahkan = 0;
        Pattern polaMetode = Pattern.compile(
                "^(?:(public|private|protected)\\s+)?(?:(static|final|abstract|synchronized)\\s+)*"
                        + "([A-Za-z_][\\w<>\\[\\], ?]*?)\\s+(\\w+)\\s*\\(([^)]*)\\)\\s*\\{$");
        Pattern polaKelas = Pattern.compile(
                "^(?:(public|private|protected)\\s+)?(?:(abstract|open|final)\\s+)*class\\s+(\\w+).*\\{$");
        Pattern polaDeklarasi = Pattern.compile(
                "^(?:(public|private|protected)\\s+)?(?:(static|final|transient|volatile)\\s+)*"
                        + "([A-Za-z_][\\w<>\\[\\], ?]*?)\\s+(\\w+)\\s*(?:=\\s*(.+?))?;\\s*$");
        Pattern polaTugas = Pattern.compile("^(\\w+)\\s*=\\s*(.+);\\s*$");
        for (int n = 0; n < baris.length; n++) {
            String barisAsli = baris[n];
            String ind = indent(barisAsli);
            String t = barisAsli.trim();
            String hasil;
            if (t.isEmpty()) {
                hasil = "";
            } else if (t.startsWith("//")) {
                hasil = barisAsli;
                diterjemahkan++;
            } else if (t.startsWith("import ") && t.endsWith(";")) {
                hasil = ind + t.substring(0, t.length() - 1);
                diterjemahkan++;
            } else if (t.startsWith("package ") && t.endsWith(";")) {
                hasil = ind + t.substring(0, t.length() - 1);
                diterjemahkan++;
            } else if (t.startsWith("@")) {
                gagal.add("baris " + (n + 1) + ": anotasi dihapus (" + t + ")");
                continue;
            } else if (t.equals("public static void main(String[] args) {")) {
                hasil = ind + "fun main(args: Array<String>) {";
                diterjemahkan++;
            } else if (polaKelas.matcher(t).matches()) {
                Matcher m = polaKelas.matcher(t);
                m.matches();
                String awalan = m.group(1) == null ? "" : m.group(1) + " ";
                String sifat = m.group(2) == null ? "" : m.group(2) + " ";
                hasil = ind + awalan + sifat + "class " + m.group(3) + " {";
                diterjemahkan++;
            } else if (t.startsWith("for ") && t.endsWith("{")) {
                String f = forJavaKeKotlin(t);
                if (f.startsWith("// TIDAK")) {
                    hasil = ind + f;
                    gagal.add("baris " + (n + 1) + ": " + t);
                } else {
                    hasil = ind + f;
                    diterjemahkan++;
                }
            } else if (polaMetode.matcher(t).matches()) {
                Matcher m = polaMetode.matcher(t);
                m.matches();
                String visibilitas = m.group(1) == null ? "" : m.group(1) + " ";
                String tipeKembali = m.group(3).trim();
                String param = paramJavaKeKotlin(m.group(5));
                if ("void".equals(tipeKembali)) {
                    hasil = ind + visibilitas + "fun " + m.group(4) + "(" + param + ") {";
                } else {
                    hasil = ind + visibilitas + "fun " + m.group(4) + "(" + param + "): "
                            + petakanTipe(tipeKembali) + " {";
                }
                diterjemahkan++;
            } else if (polaDeklarasi.matcher(t).matches()) {
                Matcher m = polaDeklarasi.matcher(t);
                m.matches();
                String visibilitas = m.group(1) == null ? "" : m.group(1) + " ";
                String sifat = m.group(2) == null ? "" : m.group(2);
                boolean akhir = "final".equals(sifat);
                boolean statis = "static".equals(sifat);
                String nama = m.group(4);
                String nilai = m.group(5);
                String kata = akhir ? "val" : "var";
                if (nilai == null) {
                    hasil = ind + visibilitas + kata + " " + nama + ": "
                            + petakanTipe(m.group(3)) + "? = null"
                            + " // PERKIRAAN: tanpa nilai awal, dibuat nullable";
                } else {
                    hasil = ind + visibilitas + kata + " " + nama + " = "
                            + eksprJavaKeKotlin(nilai.trim());
                    if (statis) hasil += " // PERKIRAAN: static dihapus, pindah ke companion object";
                }
                diterjemahkan++;
            } else if (polaTugas.matcher(t).matches()) {
                Matcher m = polaTugas.matcher(t);
                m.matches();
                hasil = ind + m.group(1) + " = " + eksprJavaKeKotlin(m.group(2).trim());
                diterjemahkan++;
            } else if (t.startsWith("return ")) {
                hasil = ind + "return " + eksprJavaKeKotlin(t.substring(7, t.length() - 1).trim());
                diterjemahkan++;
            } else if ("return;".equals(t)) {
                hasil = ind + "return";
                diterjemahkan++;
            } else if ("break;".equals(t)) {
                hasil = ind + "break";
                diterjemahkan++;
            } else {
                String e = eksprJavaKeKotlin(t);
                if (e.endsWith(";")) e = e.substring(0, e.length() - 1);
                if (e.endsWith("{") || e.endsWith("}") || e.endsWith(",")
                        || e.startsWith("if ") || e.startsWith("} else")) {
                    hasil = ind + e;
                    diterjemahkan++;
                } else if (e.contains("=") || e.contains("(")) {
                    hasil = ind + e;
                    diterjemahkan++;
                } else {
                    hasil = ind + e + TeksUI.t(" // TIDAK DITERJEMAHKAN");
                    gagal.add("baris " + (n + 1) + ": " + t);
                }
            }
            keluar.append(hasil).append("\n");
        }
        return new Hasil(keluar.toString(), gagal, baris.length, baris.length + 1);
    }

    /** "int a, String b" -> "a: Int, b: String". */
    private static String paramJavaKeKotlin(String param) {
        if (param == null || param.trim().isEmpty()) return "";
        String[] bagian = param.split(",");
        StringBuilder p = new StringBuilder();
        for (int i = 0; i < bagian.length; i++) {
            String[] kata = bagian[i].trim().split("\\s+");
            if (kata.length < 2) continue;
            StringBuilder tipe = new StringBuilder();
            for (int j = 0; j < kata.length - 1; j++) {
                if (j > 0) tipe.append(" ");
                tipe.append(kata[j]);
            }
            if (i > 0) p.append(", ");
            p.append(kata[kata.length - 1]).append(": ").append(petakanTipe(tipe.toString()));
        }
        return p.toString();
    }

    /** "for (int i = 0; i < n; i++) {" -> "for (i in 0 until n) {". */
    private static String forJavaKeKotlin(String t) {
        Matcher m = Pattern.compile(
                "^for\\s*\\(\\s*int\\s+(\\w+)\\s*=\\s*(.+?)\\s*;\\s*\\1\\s*(<=|<)\\s*(.+?)\\s*;\\s*\\1\\s*(\\+\\+|\\+=\\s*.+?)\\s*\\)\\s*\\{$")
                .matcher(t);
        if (m.matches()) {
            String v = m.group(1);
            String a = m.group(2).trim();
            String op = m.group(3);
            String b = m.group(4).trim();
            String langkah = m.group(5).trim();
            String rentang = "<".equals(op) ? a + " until " + b : a + ".." + b;
            if ("++".equals(langkah)) {
                return "for (" + v + " in " + rentang + ") {";
            }
            return "for (" + v + " in " + rentang + " step " + langkah.substring(2).trim() + ") {";
        }
        Matcher mTiap = Pattern.compile("^for\\s*\\(\\s*[A-Za-z_][\\w<>]*\\s+(\\w+)\\s*:\\s*(\\w+)\\s*\\)\\s*\\{$")
                .matcher(t);
        if (mTiap.matches()) {
            return "for (" + mTiap.group(1) + " in " + mTiap.group(2) + ") {";
        }
        return TeksUI.t("// TIDAK DITERJEMAHKAN: ") + t;
    }
}
