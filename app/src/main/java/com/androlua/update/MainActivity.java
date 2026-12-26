package com.androlua.update;

import android.content.Intent;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.ProgressBar;
import android.widget.TextView;

import com.androlua.R;
import com.androlua.TeksUI;

public class MainActivity extends android.app.Activity {

    private InfoPembaruan info = null;
    private boolean sedangMengunduh = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_update);
        setTitle(TeksUI.t("Pembaruan Tersedia"));
        teks(R.id.judul, TeksUI.t("Pembaruan Tersedia"));
        teks(R.id.info_versi, TeksUI.t("Memeriksa pembaruan dari server."));
        teks(R.id.status, TeksUI.t("Memeriksa pembaruan dari server."));
        Button tombolUnduh = (Button) findViewById(R.id.tombol_unduh);
        tombolUnduh.setText(TeksUI.t("Unduh dan Pasang"));
        tombolUnduh.setContentDescription(TeksUI.t("Unduh dan Pasang"));
        Button tombolKembali = (Button) findViewById(R.id.tombol_kembali);
        tombolKembali.setText(TeksUI.t("Kembali"));
        tombolKembali.setContentDescription(TeksUI.t("Kembali"));
        ((Button) findViewById(R.id.tombol_unduh)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                mulaiUnduh();
            }
        });
        ((Button) findViewById(R.id.tombol_kembali)).setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        InfoPembaruan dariIntent = bacaDariIntent(getIntent());
        if (dariIntent != null) {
            tampilkan(dariIntent);
        } else {
            // Pemeriksaan manual dari layar ini selalu jalan lewat
            // GitHub Releases API publik tanpa token, tidak
            // dibatasi jarak pemeriksaan otomatis 6 jam.
            periksaUlang();
        }
    }

    @Override
    protected void onActivityResult(int kodeMinta, int kodeHasil, Intent data) {
        super.onActivityResult(kodeMinta, kodeHasil, data);
        if (PemasangPembaruan.lanjutkanSetelahIzin(this, kodeMinta, kodeHasil)) {
            umumkan(TeksUI.t("Unduhan selesai. Membuka layar pemasangan."));
        }
    }

    private InfoPembaruan bacaDariIntent(Intent niat) {
        if (!niat.hasExtra("nama_versi")) return null;
        int kode = niat.getIntExtra("kode_versi", 0);
        String nama = niat.getStringExtra("nama_versi");
        if (nama == null || nama.isEmpty()) return null;
        String apk = niat.getStringExtra("nama_apk");
        if (apk == null) apk = "";
        String pesan = niat.getStringExtra("pesan");
        if (pesan == null) pesan = "";
        String pemilik = niat.getStringExtra("pemilik");
        if (pemilik == null) pemilik = TokenPembaruan.PEMILIK;
        String repo = niat.getStringExtra("repo");
        if (repo == null) repo = TokenPembaruan.REPO;
        String cabang = niat.getStringExtra("cabang");
        if (cabang == null) cabang = "";
        int interval = niat.getIntExtra("interval_detik", 0);
        String judul = niat.getStringExtra("judul_dialog");
        if (judul == null) judul = "";
        String batal = niat.getStringExtra("tombol_batal");
        if (batal == null) batal = "";
        String pasang = niat.getStringExtra("tombol_pasang");
        if (pasang == null) pasang = "";
        String urlUnduh = niat.getStringExtra("url_unduh");
        if (urlUnduh == null) urlUnduh = "";
        String tagRilis = niat.getStringExtra("tag_rilis");
        if (tagRilis == null) tagRilis = "";
        return new InfoPembaruan(kode, nama, apk, pesan, pemilik, repo, cabang,
                interval, judul, batal, pasang, "", urlUnduh, tagRilis);
    }

    private void tampilkan(InfoPembaruan data) {
        info = data;
        teks(R.id.info_versi, TeksUI.tArg("Versi baru: {N}.", data.namaVersi));
        teks(R.id.pesan, data.pesan);
        Button tombol = (Button) findViewById(R.id.tombol_unduh);
        tombol.setText(TeksUI.t("Unduh dan Pasang"));
        tombol.setContentDescription(TeksUI.t("Unduh dan Pasang"));
        if (data.urlUnduh.trim().isEmpty()) {
            tombol.setEnabled(false);
            umumkan(TeksUI.t("Ada versi baru, tetapi berkas APK belum tersedia di rilis GitHub."));
        } else {
            tombol.setEnabled(true);
            umumkan(TeksUI.t("Pembaruan tersedia. Ketuk tombol Unduh dan Pasang untuk mengunduh."));
        }
    }

    /** Keadaan tanpa pembaruan yang bisa diunduh; tombol jadi Periksa Lagi. */
    private void tampilkanKeadaan(String pesanKeadaan, boolean bisaPeriksaLagi) {
        info = null;
        teks(R.id.info_versi, pesanKeadaan);
        teks(R.id.pesan, "");
        Button tombol = (Button) findViewById(R.id.tombol_unduh);
        tombol.setText(TeksUI.t("Periksa Lagi"));
        tombol.setContentDescription(TeksUI.t("Periksa Lagi"));
        tombol.setEnabled(bisaPeriksaLagi);
        umumkan(pesanKeadaan);
    }

    private void periksaUlang() {
        ((Button) findViewById(R.id.tombol_unduh)).setEnabled(false);
        teks(R.id.info_versi, TeksUI.t("Memeriksa pembaruan dari server."));
        umumkan(TeksUI.t("Memeriksa pembaruan dari server."));
        final android.content.Context konteks = getApplicationContext();
        new Thread(new Runnable() {
            @Override
            public void run() {
                // Manual: selalu jalan, tanpa batas 6 jam otomatis.
                final PemeriksaPembaruan.HasilPeriksa hasil =
                        PemeriksaPembaruan.periksaManual(konteks);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (isFinishing()) return;
                        switch (hasil.keadaan) {
                            case ADA_PEMBARUAN:
                            case TANPA_BERKAS_APK:
                                if (hasil.info != null) {
                                    tampilkan(hasil.info);
                                } else {
                                    tampilkanKeadaan(TeksUI.t("Pemeriksaan pembaruan gagal. Periksa koneksi internet lalu coba lagi."), true);
                                }
                                break;
                            case SUDAH_TERBARU:
                                tampilkanKeadaan(TeksUI.t("Tidak ada pembaruan. Versi kamu sudah yang terbaru."), true);
                                break;
                            case BATAS_API:
                                // Batas API bukan berarti sudah terbaru.
                                tampilkanKeadaan(TeksUI.t("Batas pemeriksaan pembaruan GitHub tercapai untuk sementara. Versi terbaru belum bisa dipastikan, coba lagi nanti."), true);
                                break;
                            default:
                                tampilkanKeadaan(TeksUI.t("Pemeriksaan pembaruan gagal. Periksa koneksi internet lalu coba lagi."), true);
                                break;
                        }
                    }
                });
            }
        }).start();
    }

    private void mulaiUnduh() {
        final InfoPembaruan data = info;
        if (data == null) {
            // Tombol sedang berfungsi sebagai Periksa Lagi.
            periksaUlang();
            return;
        }
        if (sedangMengunduh) return;
        sedangMengunduh = true;
        ((Button) findViewById(R.id.tombol_unduh)).setEnabled(false);
        teks(R.id.kemajuan, TeksUI.tArg("Mengunduh: {N} persen.", "0"));
        ((ProgressBar) findViewById(R.id.kemajuan_bar)).setProgress(0);
        umumkan(TeksUI.t("Mengunduh pembaruan."));
        PemasangPembaruan.unduhDanPasang(this, data,
            new PemasangPembaruan.KemajuanListener() {
                @Override
                public void saatKemajuan(int persen) {
                    teks(R.id.kemajuan, TeksUI.tArg("Mengunduh: {N} persen.", String.valueOf(persen)));
                    ((ProgressBar) findViewById(R.id.kemajuan_bar)).setProgress(persen);
                }
            },
            new PemasangPembaruan.SelesaiListener() {
                @Override
                public void saatSelesai(boolean berhasil) {
                    sedangMengunduh = false;
                    if (berhasil) {
                        if (Build.VERSION.SDK_INT >= 26 && !getPackageManager().canRequestPackageInstalls()) {
                            umumkan(TeksUI.t("Izin pemasangan belum aktif. Aktifkan izin pasang aplikasi dari sumber ini, lalu kembali ke aplikasi."));
                        } else {
                            umumkan(TeksUI.t("Unduhan selesai. Membuka layar pemasangan."));
                        }
                    } else {
                        ((Button) findViewById(R.id.tombol_unduh)).setEnabled(true);
                        umumkan(TeksUI.t("Pembaruan gagal. Periksa koneksi internet lalu coba lagi."));
                    }
                }
            }
        );
    }

    private void teks(int id, String nilai) {
        TextView tampilan = (TextView) findViewById(id);
        tampilan.setText(nilai);
        tampilan.setContentDescription(nilai);
    }

    private void umumkan(String nilai) {
        teks(R.id.status, nilai);
    }
}
