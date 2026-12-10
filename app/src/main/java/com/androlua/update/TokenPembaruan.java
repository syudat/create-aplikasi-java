package com.androlua.update;

import android.content.Context;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public class TokenPembaruan {

    private static final String TOKEN_GITHUB = "";
    private static final String TAUTAN_REPO = "X:2315010312487a5f0308000d47521c55240c5a0018073111104e1717575146536600051f081934030d4c1e044451";

    public static String token(Context context) {
        return bukaNilai(context, TOKEN_GITHUB);
    }

    public static String tautanRepo(Context context) {
        return bukaNilai(context, TAUTAN_REPO);
    }

    private static String bukaNilai(Context context, String nilai) {
        if (!nilai.startsWith("X:")) return nilai;
        byte[] kunci = bacaKunci(context);
        if (kunci == null) return "";
        try {
            byte[] data = heksKeByte(nilai.substring(2));
            byte[] hasil = new byte[data.length];
            for (int i = 0; i < data.length; i++) {
                hasil[i] = (byte) (data[i] ^ kunci[i % kunci.length]);
            }
            return new String(hasil, StandardCharsets.UTF_8);
        } catch (Exception e) {
            return "";
        }
    }

    private static byte[] bacaKunci(Context context) {
        try {
            InputStream masuk = context.getAssets().open("kunci");
            try {
                ByteArrayOutputStream penampung = new ByteArrayOutputStream();
                byte[] bufer = new byte[8192];
                int dibaca;
                while ((dibaca = masuk.read(bufer)) != -1) {
                    penampung.write(bufer, 0, dibaca);
                }
                String teks = new String(penampung.toByteArray(), StandardCharsets.UTF_8).trim();
                if (teks.isEmpty()) return null;
                return teks.getBytes(StandardCharsets.UTF_8);
            } finally {
                masuk.close();
            }
        } catch (Exception e) {
            return null;
        }
    }

    private static byte[] heksKeByte(String heks) {
        String bersih = heks.trim();
        byte[] hasil = new byte[bersih.length() / 2];
        for (int i = 0; i < hasil.length; i++) {
            hasil[i] = (byte) Integer.parseInt(bersih.substring(i * 2, i * 2 + 2), 16);
        }
        return hasil;
    }
}
