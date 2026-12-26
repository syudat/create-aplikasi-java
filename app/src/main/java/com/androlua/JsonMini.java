package com.androlua;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Pengurai JSON kecil murni Java (tanpa API Android, tanpa pustaka luar).
 *
 * Dipakai PasarOnline (daftar berkas GitHub Contents API) dan
 * SinkronOtomatis (manifest sinkron di repo cadangan pengguna). Hasil
 * urai: Map&lt;String,Object&gt; untuk objek, List&lt;Object&gt; untuk
 * array, String, Double, Boolean, atau null. JSON rusak melempar
 * IllegalArgumentException — pemanggil wajib menanganinya dan TIDAK
 * boleh menganggap data rusak sebagai data kosong.
 */
public class JsonMini {

    private final String teks;
    private int pos;

    private JsonMini(String teks) {
        this.teks = teks == null ? "" : teks;
        this.pos = 0;
    }

    /** Urai JSON; lempar IllegalArgumentException bila rusak. */
    public static Object urai(String teks) {
        JsonMini p = new JsonMini(teks);
        p.lewatiSpasi();
        Object hasil = p.bacaNilai();
        p.lewatiSpasi();
        if (p.pos != p.teks.length()) {
            throw new IllegalArgumentException(TeksUI.t("Sisa teks sesudah JSON pada posisi ") + p.pos);
        }
        return hasil;
    }

    /** Nilai string dari objek hasil urai; "" bila tidak ada / bukan string. */
    public static String ambilString(Map<String, Object> objek, String kunci) {
        if (objek == null || kunci == null) return "";
        Object v = objek.get(kunci);
        return v instanceof String ? (String) v : "";
    }

    /** Nilai angka dari objek hasil urai; bawaan bila tidak ada / bukan angka. */
    public static long ambilAngka(Map<String, Object> objek, String kunci, long bawaan) {
        if (objek == null || kunci == null) return bawaan;
        Object v = objek.get(kunci);
        if (v instanceof Number) return ((Number) v).longValue();
        return bawaan;
    }

    @SuppressWarnings("unchecked")
    public static Map<String, Object> sebagaiObjek(Object v) {
        return v instanceof Map ? (Map<String, Object>) v : null;
    }

    @SuppressWarnings("unchecked")
    public static List<Object> sebagaiArray(Object v) {
        return v instanceof List ? (List<Object>) v : null;
    }

    // ------------------------------------------------------------ dalam

    private void lewatiSpasi() {
        while (pos < teks.length()) {
            char c = teks.charAt(pos);
            if (c == ' ' || c == '\t' || c == '\n' || c == '\r') {
                pos++;
            } else {
                break;
            }
        }
    }

    private char intip() {
        if (pos >= teks.length()) {
            throw new IllegalArgumentException("JSON berakhir tiba-tiba");
        }
        return teks.charAt(pos);
    }

    private Object bacaNilai() {
        lewatiSpasi();
        char c = intip();
        if (c == '{') return bacaObjek();
        if (c == '[') return bacaArray();
        if (c == '"') return bacaString();
        if (c == 't') {
            cocok("true");
            return Boolean.TRUE;
        }
        if (c == 'f') {
            cocok("false");
            return Boolean.FALSE;
        }
        if (c == 'n') {
            cocok("null");
            return null;
        }
        return bacaAngka();
    }

    private void cocok(String kata) {
        if (!teks.regionMatches(pos, kata, 0, kata.length())) {
            throw new IllegalArgumentException(TeksUI.t("JSON rusak pada posisi ") + pos);
        }
        pos += kata.length();
    }

    private Map<String, Object> bacaObjek() {
        Map<String, Object> hasil = new LinkedHashMap<String, Object>();
        pos++; // '{'
        lewatiSpasi();
        if (intip() == '}') {
            pos++;
            return hasil;
        }
        while (true) {
            lewatiSpasi();
            String kunci = bacaString();
            lewatiSpasi();
            if (intip() != ':') {
                throw new IllegalArgumentException(TeksUI.t("Diharapkan ':' pada posisi ") + pos);
            }
            pos++;
            hasil.put(kunci, bacaNilai());
            lewatiSpasi();
            char c = intip();
            pos++;
            if (c == '}') return hasil;
            if (c != ',') {
                throw new IllegalArgumentException(TeksUI.t("Diharapkan ',' atau '}' pada posisi ") + (pos - 1));
            }
        }
    }

    private List<Object> bacaArray() {
        List<Object> hasil = new ArrayList<Object>();
        pos++; // '['
        lewatiSpasi();
        if (intip() == ']') {
            pos++;
            return hasil;
        }
        while (true) {
            hasil.add(bacaNilai());
            lewatiSpasi();
            char c = intip();
            pos++;
            if (c == ']') return hasil;
            if (c != ',') {
                throw new IllegalArgumentException(TeksUI.t("Diharapkan ',' atau ']' pada posisi ") + (pos - 1));
            }
        }
    }

    private String bacaString() {
        if (intip() != '"') {
            throw new IllegalArgumentException(TeksUI.t("Diharapkan string pada posisi ") + pos);
        }
        pos++;
        StringBuilder sb = new StringBuilder();
        while (pos < teks.length()) {
            char c = teks.charAt(pos++);
            if (c == '"') return sb.toString();
            if (c == '\\') {
                if (pos >= teks.length()) break;
                char e = teks.charAt(pos++);
                if (e == '"') sb.append('"');
                else if (e == '\\') sb.append('\\');
                else if (e == '/') sb.append('/');
                else if (e == 'b') sb.append('\b');
                else if (e == 'f') sb.append('\f');
                else if (e == 'n') sb.append('\n');
                else if (e == 'r') sb.append('\r');
                else if (e == 't') sb.append('\t');
                else if (e == 'u') {
                    if (pos + 4 > teks.length()) {
                        throw new IllegalArgumentException(TeksUI.t("Lolos \\u tidak lengkap"));
                    }
                    sb.append((char) Integer.parseInt(teks.substring(pos, pos + 4), 16));
                    pos += 4;
                } else {
                    throw new IllegalArgumentException(TeksUI.t("Lolos string tidak dikenal: \\") + e);
                }
            } else {
                sb.append(c);
            }
        }
        throw new IllegalArgumentException(TeksUI.t("String JSON tidak ditutup"));
    }

    private Double bacaAngka() {
        int awal = pos;
        while (pos < teks.length()) {
            char c = teks.charAt(pos);
            if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.'
                    || c == 'e' || c == 'E') {
                pos++;
            } else {
                break;
            }
        }
        if (awal == pos) {
            throw new IllegalArgumentException(TeksUI.t("Nilai JSON tidak dikenal pada posisi ") + pos);
        }
        try {
            return Double.valueOf(teks.substring(awal, pos));
        } catch (NumberFormatException e) {
            throw new IllegalArgumentException(TeksUI.t("Angka JSON rusak: ") + teks.substring(awal, pos));
        }
    }
}
