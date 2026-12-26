package com.androlua;

import android.content.Context;
import android.os.Build;
import android.util.Log;
import com.androlua.TemplateDasar.Param;
import java.io.File;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

/**
 * Uji kompilasi otomatis KHUSUS emulator (CI GitHub): membuat contoh proyek
 * tiap bahasa lalu Build APK di dalam aplikasi, hasil ditulis ke logcat
 * tag UJI-PLUS. Di HP sungguhan tidak pernah jalan (deteksi emulator +
 * penanda sekali jalan di folder data aplikasi).
 */
public class AutoUjiEmulator {
    private static boolean jalan;

    public static synchronized void mulaiBilaEmulator(final Context ctx) {
        if (jalan || !emulator()) return;
        final File penanda = new File(ctx.getFilesDir(), "auto-uji-emulator.selesai");
        if (penanda.exists()) return;
        jalan = true;
        new Thread(new Runnable() {
            @Override public void run() {
                try {
                    File akar = new File(ctx.getExternalFilesDir(null), "project");
                    akar.mkdirs();
                    String[][] daftar = {
                        {"kotlin", "UjiKotlin", "com.uji.kotlin", "21"},
                        {"compose", "UjiCompose", "com.uji.compose", "21"},
                        {"python", "UjiPython", "com.uji.python", "24"},
                        {"html", "UjiHtml", "com.uji.html", "21"},
                        {"situs", "UjiSitus", "com.uji.situs", "21"},
                    };
                    for (String[] d : daftar) ujiSatu(ctx, akar, d);
                    Log.i("UJI-PLUS", "SELESAI semua uji kompilasi emulator");
                } catch (Throwable t) {
                    Log.e("UJI-PLUS", "GAGAL umum: " + t);
                } finally {
                    try { penanda.createNewFile(); } catch (Throwable ignored) { }
                }
            }
        }, "AutoUjiEmulator").start();
    }

    private static void ujiSatu(Context ctx, File akar, String[] d) {
        String tipe = d[0], nama = d[1];
        try {
            Param p = new Param();
            p.name = nama; p.packageName = d[2]; p.tipe = tipe;
            p.min = Integer.parseInt(d[3]);
            String hasil = BuatProyek.buat(p, akar);
            Log.i("UJI-PLUS", "buat " + tipe + ": " + hasil);
            if (!hasil.startsWith("OK:")) {
                Log.e("UJI-PLUS", "GAGAL build " + tipe + ": proyek tidak dibuat");
                return;
            }
            final CountDownLatch latch = new CountDownLatch(1);
            final String[] akhir = new String[1];
            BangunLokal.bangun(ctx, new File(akar, nama).getAbsolutePath(),
                new BangunLokal.Listener() {
                    @Override public void onEvent(int type, String msg) {
                        if (type == BangunLokal.SUCCESS) {
                            akhir[0] = "LULUS build " + tipe + ": " + msg;
                            latch.countDown();
                        } else if (type == BangunLokal.FAILED) {
                            akhir[0] = "GAGAL build " + tipe + ": " + msg;
                            latch.countDown();
                        }
                    }
                });
            if (latch.await(25, TimeUnit.MINUTES)) {
                Log.i("UJI-PLUS", akhir[0]);
            } else {
                Log.e("UJI-PLUS", "GAGAL build " + tipe + ": timeout 25 menit");
            }
        } catch (Throwable t) {
            Log.e("UJI-PLUS", "GAGAL build " + tipe + ": " + t);
        }
    }

    private static boolean emulator() {
        String f = Build.FINGERPRINT == null ? "" : Build.FINGERPRINT;
        String m = Build.MODEL == null ? "" : Build.MODEL;
        String h = Build.HARDWARE == null ? "" : Build.HARDWARE;
        return f.contains("generic") || f.contains("unknown")
            || m.contains("sdk") || m.contains("Emulator") || m.contains("Android SDK")
            || h.contains("ranchu") || h.contains("goldfish");
    }
}
