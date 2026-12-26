package com.androlua;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.speech.RecognizerIntent;
import android.speech.tts.TextToSpeech;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.io.FileOutputStream;
import java.io.OutputStreamWriter;
import java.util.ArrayList;
import java.util.Locale;

/**
 * AI Pembuat Aplikasi (Tahap 3D, AI online menyusul).
 *
 * Pengguna mengetik (atau mendikte) deskripsi aplikasi yang diinginkan.
 * Bila kunci API provider terpilih di Pengaturan AI tersedia, tombol
 * Buat dengan AI mengirim deskripsi ke provider online itu (lewat
 * ArsitekCetakBiru.tanyaDenganCadangan, dengan cadangan kunci/model)
 * dan meminta hasil terstruktur: nama proyek + MainActivity.java
 * lengkap. Jawaban diurai AiPembuat.uraiHasilOnline, proyek Java
 * dibuat lewat BuatProyekHelper, lalu MainActivity.java proyek itu
 * ditimpa kode dari AI (baris package disesuaikan).
 *
 * Bila kunci tidak ada, jaringan/provider gagal, atau jawaban AI
 * tidak bisa dipakai, pembuatan jatuh kembali ke AiPembuat lokal
 * (template kata kunci, tanpa internet) dengan pesan alasan yang
 * jelas. Nilai kunci API tidak pernah ditampilkan.
 *
 * Hasil + penjelasan ditampilkan sebagai teks, diumumkan untuk
 * TalkBack, dan dibacakan lewat TextToSpeech.
 */
public class AiActivity extends Activity {
    private static final int MINTA_DIKTE = 1;

    private TextToSpeech tts;
    private boolean ttsSiap = false;
    private EditText eDeskripsi;
    private TextView tvHasil;
    private TextView tvMode;
    private TextView tvProvider;
    private TextView tvKunci;
    private Button tombolBuat;
    private boolean sedangMembuat = false;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(TeksUI.t("AI Pembuat Aplikasi"));

        ScrollView sv = new ScrollView(this);
        LinearLayout r = newRoot();
        sv.addView(r);
        setContentView(sv);

        heading(r, TeksUI.t("AI Pembuat Aplikasi"), 20);
        label(r, TeksUI.t("Tulis atau diktekan aplikasi yang kamu mau, saya buatkan ")
                + TeksUI.t("proyeknya dari template yang paling cocok."), false);
        // Label mode jujur online/lokal, diisi perbaruiLabelProvider()
        // menurut ada tidaknya kunci provider terpilih.
        tvMode = label(r, "", true);

        eDeskripsi = new EditText(this);

        GayaStudio.edit(eDeskripsi);
        eDeskripsi.setHint(TeksUI.t("Contoh: aplikasi catatan dengan tombol simpan"));
        eDeskripsi.setSingleLine(false);
        eDeskripsi.setMinLines(2);
        r.addView(eDeskripsi, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        button(r, TeksUI.t("Dikte deskripsi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                dikte();
            }
        });

        tombolBuat = button(r, TeksUI.t("Buat dengan AI"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                buatDariDeskripsi();
            }
        });

        // Pengaturan AI: provider terpilih + status kunci API-nya
        // (tanpa pernah menampilkan nilai kunci). Isi label diisi
        // perbaruiLabelProvider() dan disegarkan di onResume, supaya
        // sesudah kembali dari Pengaturan AI labelnya tidak basi.
        tvProvider = label(r, "", false);
        tvKunci = label(r, "", true);
        perbaruiLabelProvider();
        button(r, TeksUI.t("Buka Pengaturan AI"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(AiActivity.this,
                            PengaturanAiActivity.class));
                } catch (Throwable e) {
                    Toast.makeText(AiActivity.this,
                            TeksUI.t("Gagal membuka Pengaturan AI: ") + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                }
            }
        });

        label(r, TeksUI.t("Hasil:"), false);
        tvHasil = new TextView(this);
        tvHasil.setText(TeksUI.t("Belum ada deskripsi."));
        tvHasil.setTextSize(14);
        r.addView(tvHasil);

        label(r, TeksUI.t("Contoh deskripsi yang bisa dicoba:"), false);
        StringBuilder contoh = new StringBuilder();
        for (int i = 0; i < AiPembuat.CONTOH.length; i++) {
            if (i > 0) contoh.append("\n");
            contoh.append("\u2022 ").append(AiPembuat.CONTOH[i]);
        }
        label(r, contoh.toString(), true);

        button(r, TeksUI.t("Kembali ke menu sebelumnya"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        try {
            tts = new TextToSpeech(this, new TextToSpeech.OnInitListener() {
                @Override
                public void onInit(int status) {
                    if (status == TextToSpeech.SUCCESS && tts != null) {
                        try {
                            int hasil = tts.setLanguage(new Locale("id", "ID"));
                            ttsSiap = hasil >= 0;
                        } catch (Throwable ignored) {
                            ttsSiap = false;
                        }
                    }
                }
            });
        } catch (Throwable t) {
            tts = null;
            ttsSiap = false;
        }
        announce(TeksUI.t("AI Pembuat Aplikasi. Tulis atau diktekan deskripsi aplikasimu."));
    }

    @Override
    protected void onResume() {
        super.onResume();
        perbaruiLabelProvider();
    }

    /** Label mode online/lokal + provider + status kunci (tanpa nilai kunci). */
    private void perbaruiLabelProvider() {
        if (tvMode == null || tvProvider == null || tvKunci == null) return;
        String kodeProvider = PengaturanAiActivity.providerTerpilih(this);
        PenyediaAi.Provider prov = PenyediaAi.dariKode(kodeProvider);
        boolean adaKunci = PengaturanAiActivity.kunciTersedia(this, kodeProvider);
        String mode = adaKunci
                ? TeksUI.t("Kunci API tersedia. Tombol Buat dengan AI akan meminta kode ke provider online. Bila AI online gagal, dipakai template lokal.")
                : TeksUI.t("Belum ada kunci API, jadi tombol Buat dengan AI memakai template lokal. Tambahkan kunci di Pengaturan AI untuk memakai AI online.");
        tvMode.setText(mode);
        tvMode.setContentDescription(mode);
        String provider = TeksUI.t("Provider AI aktif: ")
                + (prov == null ? kodeProvider : prov.nama)
                + " (" + PengaturanAiActivity.modelUtamaAktif(this) + ")";
        tvProvider.setText(provider);
        tvProvider.setContentDescription(provider);
        String kunci = adaKunci
                ? TeksUI.t("Kunci API untuk provider ini tersimpan")
                : TeksUI.t("Kunci API untuk provider ini belum ada");
        tvKunci.setText(kunci);
        tvKunci.setContentDescription(kunci);
    }

    @Override
    protected void onDestroy() {
        if (tts != null) {
            try {
                tts.stop();
                tts.shutdown();
            } catch (Throwable ignored) {
            }
            tts = null;
        }
        super.onDestroy();
    }

    @Override
    protected void onActivityResult(int requestCode, int resultCode, Intent data) {
        super.onActivityResult(requestCode, resultCode, data);
        if (requestCode != MINTA_DIKTE) return;
        if (resultCode != RESULT_OK || data == null) return;
        ArrayList<String> hasil = data.getStringArrayListExtra(
                RecognizerIntent.EXTRA_RESULTS);
        if (hasil == null || hasil.isEmpty()) return;
        eDeskripsi.setText(hasil.get(0));
        tampilkan(TeksUI.t("Deskripsi dari dikte: ") + hasil.get(0));
    }

    private void dikte() {
        Intent it = new Intent(RecognizerIntent.ACTION_RECOGNIZE_SPEECH);
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE_MODEL,
                RecognizerIntent.LANGUAGE_MODEL_FREE_FORM);
        it.putExtra(RecognizerIntent.EXTRA_LANGUAGE, "id-ID");
        it.putExtra(RecognizerIntent.EXTRA_PREFER_OFFLINE, true);
        it.putExtra(RecognizerIntent.EXTRA_PROMPT, TeksUI.t("Diktekan deskripsi aplikasimu"));
        try {
            startActivityForResult(it, MINTA_DIKTE);
        } catch (ActivityNotFoundException e) {
            Toast.makeText(this,
                    TeksUI.t("Tidak ada aplikasi pengenal suara di HP ini. Tulis deskripsinya di kotak teks."),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void buatDariDeskripsi() {
        if (sedangMembuat) return;
        final String deskripsi = eDeskripsi.getText().toString().trim();
        if (deskripsi.isEmpty()) {
            tampilkan(TeksUI.t("Deskripsi masih kosong. Tulis atau diktekan dulu aplikasimu."));
            return;
        }
        final String kodeProvider = PengaturanAiActivity.providerTerpilih(this);
        if (!PengaturanAiActivity.kunciTersedia(this, kodeProvider)) {
            buatLokal(deskripsi,
                    TeksUI.t("Belum ada kunci API untuk provider terpilih, jadi proyek dibuat dari template lokal."));
            return;
        }
        // AI online di utas latar; hasil ditangani di utas UI.
        final boolean beralihModel = PengaturanAiActivity.beralihModelAktif(this);
        sedangMembuat = true;
        if (tombolBuat != null) tombolBuat.setEnabled(false);
        tampilkan(TeksUI.t("Meminta kode ke AI online. Tunggu sebentar."));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final ArsitekCetakBiru.JawabanAi jawaban =
                        ArsitekCetakBiru.tanyaDenganCadangan(
                                penyimpananKunci(), kodeProvider, beralihModel,
                                AiPembuat.perintahOnline(deskripsi),
                                new ArsitekCetakBiru.PabrikPemanggil() {
                                    @Override
                                    public ArsitekCetakBiru.PemanggilAi buat(
                                            String kode, String model, String kunci) {
                                        return new ArsitekCetakBiru.PemanggilAiHttp(
                                                kode, model, kunci);
                                    }
                                });
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        sedangMembuat = false;
                        if (tombolBuat != null) tombolBuat.setEnabled(true);
                        if (isFinishing()) return;
                        if (!jawaban.dariAi) {
                            buatLokal(deskripsi,
                                    TeksUI.t("AI online tidak dapat dihubungi, jadi proyek dibuat dari template lokal. Alasan: ")
                                            + jawaban.galat);
                            return;
                        }
                        AiPembuat.HasilOnline hasilOnline = AiPembuat.uraiHasilOnline(
                                jawaban.teks,
                                AiPembuat.analisis(deskripsi).namaProyek);
                        if (hasilOnline == null) {
                            buatLokal(deskripsi,
                                    TeksUI.t("Jawaban AI online tidak dapat dipakai sebagai proyek, jadi proyek dibuat dari template lokal."));
                            return;
                        }
                        buatProyekOnline(hasilOnline, jawaban);
                    }
                });
            }
        }, "AiPembuatOnline").start();
    }

    /** Proyek Java dari hasil AI online + tulis MainActivity.java-nya. */
    private void buatProyekOnline(AiPembuat.HasilOnline hasilOnline,
                                  ArsitekCetakBiru.JawabanAi jawaban) {
        String dir = BuatProyekHelper.buat(this, hasilOnline.namaProyek,
                "java", "kosong");
        if (dir == null) {
            tampilkan(TeksUI.t("Proyek gagal dibuat. Coba lagi dengan deskripsi lain."));
            return;
        }
        String namaFolder = new File(dir).getName();
        String paket = BuatProyekHelper.paketDariNama(namaFolder);
        boolean tertulis = tulisKodeMainActivity(dir, paket,
                AiPembuat.sesuaikanPaket(hasilOnline.kodeMainActivity, paket));
        StringBuilder teks = new StringBuilder();
        teks.append(TeksUI.t("Proyek dibuat oleh AI online"))
                .append(" ").append(jawaban.penyedia)
                .append(" (").append(jawaban.model).append(").");
        if (!hasilOnline.penjelasan.isEmpty()) {
            teks.append("\n").append(hasilOnline.penjelasan);
        }
        teks.append("\n\n").append(TeksUI.t("Proyek \"")).append(namaFolder)
                .append(TeksUI.t("\" sudah dibuat dan bisa dibuka di Kelola Project."));
        if (!tertulis) {
            teks.append("\n").append(TeksUI.t(
                    "Proyek sudah dibuat, tetapi kode dari AI online gagal ditulis ke berkas MainActivity.java."));
        }
        tampilkan(teks.toString());
    }

    /** Cadangan template lokal, dengan alasan jujur di baris pertama. */
    private void buatLokal(String deskripsi, String alasan) {
        AiPembuat.Hasil hasil = AiPembuat.analisis(deskripsi);
        String dir = BuatProyekHelper.buat(this, hasil.namaProyek, hasil.tipe,
                hasil.templateId);
        if (dir == null) {
            tampilkan(alasan + "\n"
                    + TeksUI.t("Proyek gagal dibuat. Coba lagi dengan deskripsi lain."));
            return;
        }
        String teks = alasan + "\n\n" + hasil.penjelasan + "\n\n"
                + TeksUI.t("Proyek \"") + new File(dir).getName()
                + TeksUI.t("\" sudah dibuat dan bisa dibuka di Kelola Project.");
        tampilkan(teks);
    }

    /** Menulis MainActivity.java proyek (UTF-8); false bila gagal. */
    private boolean tulisKodeMainActivity(String dirProyek, String paket, String kode) {
        try {
            File target = new File(dirProyek, "app/src/main/java/"
                    + paket.replace('.', '/') + "/MainActivity.java");
            File folder = target.getParentFile();
            if (folder != null && !folder.exists()) folder.mkdirs();
            OutputStreamWriter penulis = new OutputStreamWriter(
                    new FileOutputStream(target), "UTF-8");
            try {
                penulis.write(kode);
            } finally {
                penulis.close();
            }
            return true;
        } catch (Exception e) {
            return false;
        }
    }

    /** Penyimpanan kunci (SharedPreferences privat "kunci_api", sama seperti Pengaturan AI). */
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

    /** Menampilkan hasil di teks + mengumumkan + membacakan lewat TTS. */
    private void tampilkan(String teks) {
        if (tvHasil != null) tvHasil.setText(teks);
        announce(teks);
        if (ttsSiap && tts != null) {
            try {
                tts.speak(teks, TextToSpeech.QUEUE_FLUSH, null, "ai");
            } catch (Throwable ignored) {
            }
        }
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

    private void announce(String text) {
        try {
            getWindow().getDecorView().announceForAccessibility(text);
        } catch (Throwable ignored) {
        }
    }
}
