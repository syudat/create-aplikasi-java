package com.androlua;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Analisis dengan AI (Fitur "Analisis dengan AI",
 * perintah al kautsar 2026-11-30).
 *
 * Layar hasil analisis ZIP proyek: membaca ZIP (hasil
 * EksporProyek.ekspor dari ProjectsActivity), mengirim isinya ke AI
 * (Gemini dulu, lalu lima model gratis OpenRouter sebagai cadangan),
 * lalu menampilkan laporan dan daftar berkas perbaikan.
 *
 * Tombol "Simpan ZIP Perbaikan" membuat ZIP BARU
 * (Download/project/<Nama>-perbaikan-ai.zip) dari ZIP asli dengan
 * hanya mengganti berkas-berkas yang AI kembalikan lengkap. ZIP
 * asli TIDAK PERNAH diubah atau dihapus.
 *
 * Bila belum ada kunci API Gemini maupun OpenRouter, layar hanya
 * menampilkan pesan yang mengarahkan ke Pengaturan AI (tidak ada
 * layar kunci baru di sini).
 */
public class AnalisisAiActivity extends Activity {

    /** Nama proyek yang dianalisis. */
    public static final String EXTRA_NAMA = "nama_proyek";
    /** Jalur absolut ZIP proyek (hasil EksporProyek.ekspor). */
    public static final String EXTRA_ZIP = "jalur_zip";

    private String namaProyek = "";
    private File zipAsli;
    private TextView tvHasil;
    private Button bSimpan;
    private Button bPengaturan;
    private AnalisisZipAi.HasilAnalisis hasilAnalisis;
    private String infoModel = "";
    private boolean sudahMulai = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(TeksUI.t("Analisis dengan AI"));

        if (getIntent() != null) {
            String n = getIntent().getStringExtra(EXTRA_NAMA);
            if (n != null) namaProyek = n;
            String z = getIntent().getStringExtra(EXTRA_ZIP);
            if (z != null) zipAsli = new File(z);
        }

        ScrollView sv = new ScrollView(this);
        LinearLayout r = newRoot();
        sv.addView(r);
        setContentView(sv);

        heading(r, TeksUI.t("Analisis dengan AI"), 20);
        label(r, TeksUI.t("AI membaca seluruh isi ZIP proyek, memberi laporan, dan bila ada yang perlu diperbaiki, mengembalikan berkas perbaikan lengkap. ZIP asli tidak diubah."), false);

        tvHasil = new TextView(this);
        tvHasil.setTextSize(14);
        tvHasil.setTextIsSelectable(true);
        tvHasil.setPadding(0, dp(4), 0, dp(4));
        tvHasil.setText(TeksUI.t("Menyiapkan analisis..."));
        r.addView(tvHasil);

        bSimpan = button(r, TeksUI.t("Simpan ZIP Perbaikan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                simpanZipPerbaikan();
            }
        });
        bSimpan.setEnabled(false);

        bPengaturan = button(r, TeksUI.t("Buka Pengaturan AI"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(AnalisisAiActivity.this,
                            PengaturanAiActivity.class));
                } catch (Throwable t) {
                    toast("Gagal membuka Pengaturan AI: " + t.getMessage());
                }
            }
        });
        bPengaturan.setVisibility(View.GONE);

        button(r, TeksUI.t("Kembali ke menu sebelumnya"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        if (zipAsli == null || !zipAsli.isFile()) {
            tvHasil.setText(TeksUI.t("Berkas ZIP proyek tidak ditemukan."));
            announce(TeksUI.t("Berkas ZIP proyek tidak ditemukan."));
            return;
        }
        periksaKunciDanMulai();
        announce(TeksUI.t("Analisis dengan AI") + " " + namaProyek + ".");
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Bila pengguna baru saja menambahkan kunci di Pengaturan AI
        // lalu kembali ke sini, mulai analisis sekarang.
        if (!sudahMulai && zipAsli != null && zipAsli.isFile()) {
            periksaKunciDanMulai();
        }
    }

    /** Cek kunci, lalu mulai analisis bila ada kunci Gemini/OpenRouter. */
    private void periksaKunciDanMulai() {
        boolean adaGemini = PengaturanAiActivity.kunciTersedia(this, "gemini");
        boolean adaOpenRouter = PengaturanAiActivity.kunciTersedia(this, "openrouter");
        if (!adaGemini && !adaOpenRouter) {
            tvHasil.setText(TeksUI.t("Belum ada kunci API untuk Gemini atau OpenRouter. ")
                    + TeksUI.t("Tambahkan kunci gratis di Pengaturan AI, menu Kelola Kunci API, lalu kembali ke sini. ")
                    + TeksUI.t("Kunci Gemini gratis didapat dari Google AI Studio (aistudio.google.com); kunci OpenRouter gratis dari openrouter.ai."));
            bPengaturan.setVisibility(View.VISIBLE);
            announce(TeksUI.t("Belum ada kunci API. Buka Pengaturan AI untuk menambahkan kunci."));
            return;
        }
        bPengaturan.setVisibility(View.GONE);
        sudahMulai = true;
        tvHasil.setText(TeksUI.t("Membaca ZIP dan meminta analisis ke AI..."));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String hasil = jalankanAnalisis();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        tvHasil.setText(hasil);
                        // Aktifkan tombol simpan hanya bila AI
                        // mengembalikan berkas perbaikan.
                        if (hasilAnalisis != null
                                && !hasilAnalisis.perbaikan.isEmpty()) {
                            bSimpan.setEnabled(true);
                        }
                        announce(hasil);
                    }
                });
            }
        }, "AnalisisAi").start();
    }

    /**
     * Jalankan analisis di utas latar: baca ZIP, bagi per kelompok
     * bila melebihi batas huruf, tanya AI per kelompok, gabungkan
     * hasilnya. Nilai kunci API tidak pernah ditulis ke layar/log.
     */
    private String jalankanAnalisis() {
        AnalisisZipAi.HasilBaca baca = AnalisisZipAi.bacaZip(zipAsli);
        if (baca.galat != null && baca.galat.length() > 0) {
            return baca.galat;
        }
        if (baca.berkas.isEmpty()) {
            return TeksUI.t("Tidak ada berkas teks yang bisa dianalisis di ZIP ini. ")
                    + TeksUI.t("ZIP hanya berisi berkas biner atau folder hasil build.");
        }
        List<List<AnalisisZipAi.BerkasTeks>> kelompok =
                AnalisisZipAi.kelompokkan(baca.berkas,
                        AnalisisZipAi.BATAS_HURUF_PER_KIRIM);
        List<AnalisisZipAi.HasilAnalisis> bagian =
                new ArrayList<AnalisisZipAi.HasilAnalisis>();
        String modelDipakai = "";
        for (int i = 0; i < kelompok.size(); i++) {
            String perintah = AnalisisZipAi.perintahAnalisis(namaProyek,
                    kelompok.get(i), i + 1, kelompok.size());
            ArsitekCetakBiru.JawabanAi jawaban = AnalisisZipAi.tanyaAnalisis(
                    penyimpananKunci(),
                    PengaturanAiActivity.beralihModelAktif(this),
                    perintah,
                    new ArsitekCetakBiru.PabrikPemanggil() {
                        @Override
                        public ArsitekCetakBiru.PemanggilAi buat(
                                String kodeProvider, String model, String kunci) {
                            return new ArsitekCetakBiru.PemanggilAiHttp(
                                    kodeProvider, model, kunci);
                        }
                    });
            if (jawaban.dariAi) {
                if (modelDipakai.length() == 0) {
                    modelDipakai = jawaban.penyedia
                            + (jawaban.model.length() > 0
                                    ? " (" + jawaban.model + ")" : "");
                }
                bagian.add(AnalisisZipAi.uraiJawaban(jawaban.teks));
            } else {
                // Satu kelompok gagal: catat jujur di laporan, jangan
                // diam-diam menghilangkan kelompok itu.
                AnalisisZipAi.HasilAnalisis gagal = new AnalisisZipAi.HasilAnalisis();
                gagal.laporan = TeksUI.t("Bagian ") + (i + 1)
                        + TeksUI.t(" gagal dianalisis: ") + jawaban.galat + ". "
                        + TeksUI.t("Periksa internet dan kunci API di Pengaturan AI.");
                bagian.add(gagal);
            }
        }
        hasilAnalisis = AnalisisZipAi.gabungkan(bagian);
        infoModel = modelDipakai;
        return susunTampilanHasil(baca, kelompok.size());
    }

    /** Susun teks hasil untuk layar (laporan + daftar berkas perbaikan). */
    private String susunTampilanHasil(AnalisisZipAi.HasilBaca baca, int jumlahKelompok) {
        StringBuilder s = new StringBuilder();
        if (infoModel.length() > 0) {
            s.append(TeksUI.t("Dianalisis oleh") + " " + infoModel + ".\n");
        }
        s.append(TeksUI.t("Berkas teks dibaca: ") + baca.berkas.size()
                + TeksUI.t(", total ") + baca.totalHuruf + TeksUI.t(" huruf"));
        if (jumlahKelompok > 1) {
            s.append(TeksUI.t(" (dibagi ") + jumlahKelompok
                    + TeksUI.t(" bagian karena melebihi batas kirim, tidak ada kode yang dibuang)"));
        }
        s.append(".\n");
        if (baca.dilewati > 0) {
            s.append(TeksUI.t("Dilewati: ") + baca.dilewati
                    + TeksUI.t(" entri (berkas biner atau folder hasil build).") + "\n");
        }
        s.append("\n");
        s.append(hasilAnalisis.laporan);
        s.append("\n\n");
        if (hasilAnalisis.perbaikan.isEmpty()) {
            s.append(TeksUI.t("Tidak ada berkas perbaikan dari AI."));
        } else {
            s.append(TeksUI.t("Berkas perbaikan: ") + hasilAnalisis.perbaikan.size() + "\n");
            for (int i = 0; i < hasilAnalisis.perbaikan.size(); i++) {
                s.append("- ").append(hasilAnalisis.perbaikan.get(i).jalur).append("\n");
            }
            if (hasilAnalisis.blokDitolak > 0) {
                s.append(TeksUI.t("Blok berkas yang ditolak karena jalurnya tidak aman: ")
                        + hasilAnalisis.blokDitolak + ".\n");
            }
            s.append(TeksUI.t("Tekan \"Simpan ZIP Perbaikan\" untuk membuat ZIP baru yang berisi perbaikan ini. ZIP asli tidak diubah."));
        }
        return s.toString();
    }

    /** Simpan ZIP perbaikan baru di utas latar. */
    private void simpanZipPerbaikan() {
        if (hasilAnalisis == null || hasilAnalisis.perbaikan.isEmpty()) {
            toast(TeksUI.t("Tidak ada berkas perbaikan untuk disimpan."));
            return;
        }
        bSimpan.setEnabled(false);
        tvHasil.setText(tvHasil.getText().toString()
                + "\n\n" + TeksUI.t("Menyimpan ZIP perbaikan..."));
        new Thread(new Runnable() {
            @Override
            public void run() {
                File tujuan = new File(zipAsli.getParentFile(),
                        namaProyek + "-perbaikan-ai.zip");
                final String galat = AnalisisZipAi.tulisZipPerbaikan(
                        zipAsli, hasilAnalisis.perbaikan, tujuan);
                final String jalur = tujuan.getAbsolutePath();
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (galat == null) {
                            String pesan = TeksUI.t("ZIP perbaikan tersimpan: ") + jalur;
                            toast(pesan);
                            announce(pesan);
                            tvHasil.setText(tvHasil.getText().toString()
                                    + "\n\n" + pesan);
                        } else {
                            toast(galat);
                            announce(galat);
                            bSimpan.setEnabled(true);
                        }
                    }
                });
            }
        }, "AnalisisAiSimpan").start();
    }

    /** Penyimpanan kunci (SharedPreferences privat "kunci_api", sama seperti PengaturanAiActivity). */
    private KunciApi.Penyimpanan penyimpananKunci() {
        final SharedPreferences pref = getSharedPreferences(
                "kunci_api", Context.MODE_PRIVATE);
        return new KunciApi.Penyimpanan() {
            @Override
            public String baca(String kunci, String bawaan) {
                return pref.getString(kunci, bawaan);
            }

            @Override
            public void tulis(String kunci, String nilai) {
                pref.edit().putString(kunci, nilai).apply();
            }
        };
    }

    // ------------------------------------------------------------------ UI

    private LinearLayout newRoot() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        GayaStudio.latar(r);
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        return r;
    }

    private TextView heading(LinearLayout parent, String text, float size) {
        TextView tv = new TextView(this);
        tv.setText(text);
        GayaStudio.judul(tv, size);
        tv.setPadding(0, dp(8), 0, dp(4));
        if (android.os.Build.VERSION.SDK_INT >= 28) {
            try {
                tv.setAccessibilityHeading(true);
            } catch (Throwable ignored) {
            }
        }
        parent.addView(tv);
        return tv;
    }

    private TextView label(LinearLayout parent, String text, boolean small) {
        TextView tv = new TextView(this);
        tv.setText(text);
        if (small) {
            GayaStudio.labelKecil(tv, 12);
        } else {
            GayaStudio.label(tv, 14);
        }
        tv.setPadding(0, dp(small ? 2 : 10), 0, dp(2));
        parent.addView(tv);
        return tv;
    }

    private Button button(LinearLayout parent, String text, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(onClick);
        GayaStudio.tombol(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        parent.addView(b, lp);
        return b;
    }

    private int dp(float v) {
        return GayaStudio.dp(this, v);
    }

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void announce(String text) {
        try {
            getWindow().getDecorView().announceForAccessibility(text);
        } catch (Throwable ignored) {
        }
    }
}
