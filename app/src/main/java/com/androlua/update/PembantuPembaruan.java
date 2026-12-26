package com.androlua.update;

import android.app.Activity;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.app.AlertDialog;
import com.androlua.TeksUI;

/**
 * Pemeriksaan pembaruan otomatis di latar (dipanggil dari layar
 * utama). Memakai GitHub Releases API publik tanpa token lewat
 * PemeriksaPembaruan.periksaOtomatis, yang membatasi pemeriksaan
 * paling sering tiap 6 jam.
 *
 * Dialog hanya muncul bila benar-benar ada pembaruan yang bisa
 * diunduh. Keadaan lain (sudah terbaru, gagal jaringan, batas API
 * GitHub, rilis tanpa APK, belum waktunya) tidak mengganggu
 * pengguna di latar; keadaan itu ditampilkan jujur di layar
 * pembaruan saat pengguna memeriksa manual.
 */
public class PembantuPembaruan {

    public static void periksaDanTampilkan(final Activity activity) {
        final Context konteks = activity.getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                final PemeriksaPembaruan.HasilPeriksa hasil =
                        PemeriksaPembaruan.periksaOtomatis(konteks);
                if (hasil.keadaan == PemeriksaPembaruan.Keadaan.ADA_PEMBARUAN
                        && hasil.info != null) {
                    activity.runOnUiThread(new Runnable() {
                        @Override
                        public void run() {
                            if (activity.isFinishing()) return;
                            tampilkanDialogPembaruan(activity, hasil.info);
                        }
                    });
                }
            }
        }).start();
    }

    private static void tampilkanDialogPembaruan(final Activity activity, final InfoPembaruan info) {
        String judulDialog = info.judulDialog.trim().isEmpty() ? TeksUI.t("Pembaruan Tersedia") : info.judulDialog;
        String tombolBatal = info.tombolBatal.trim().isEmpty() ? TeksUI.t("Nanti") : info.tombolBatal;
        String tombolPasang = info.tombolPasang.trim().isEmpty() ? TeksUI.t("Perbarui") : info.tombolPasang;
        String pesan = TeksUI.tArg("Versi baru {N} tersedia.", info.namaVersi);
        if (!info.pesan.trim().isEmpty()) {
            pesan = pesan + "\n\n" + info.pesan;
        }
        new AlertDialog.Builder(activity)
            .setTitle(judulDialog)
            .setMessage(pesan)
            .setPositiveButton(tombolPasang, new DialogInterface.OnClickListener() {
                @Override
                public void onClick(DialogInterface dialog, int which) {
                    Intent niat = new Intent(activity, MainActivity.class);
                    niat.putExtra("kode_versi", info.kodeVersi);
                    niat.putExtra("nama_versi", info.namaVersi);
                    niat.putExtra("nama_apk", info.namaApk);
                    niat.putExtra("pesan", info.pesan);
                    niat.putExtra("pemilik", info.pemilik);
                    niat.putExtra("repo", info.repo);
                    niat.putExtra("cabang", info.cabang);
                    niat.putExtra("interval_detik", info.intervalDetik);
                    niat.putExtra("judul_dialog", info.judulDialog);
                    niat.putExtra("tombol_batal", info.tombolBatal);
                    niat.putExtra("tombol_pasang", info.tombolPasang);
                    niat.putExtra("url_unduh", info.urlUnduh);
                    niat.putExtra("tag_rilis", info.tagRilis);
                    activity.startActivity(niat);
                }
            })
            .setNegativeButton(tombolBatal, null)
            .show();
    }
}
