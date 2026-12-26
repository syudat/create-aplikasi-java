package com.androlua;

import android.app.Activity;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.RadioButton;
import android.widget.RadioGroup;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

/**
 * Pengaturan AI (perintah al kautsar 2026-11-24 13:16 WITA).
 *
 * Layar di Pengaturan, di samping "Pengaturan GitHub": pilih provider AI
 * yang dipakai fitur pembuat aplikasi berbasis AI online (DeepSeek, Grok,
 * Gemini, OpenRouter, Mistral), kotak centang "Beralih model saat
 * provider error" (bila dicentang dan model utama error, aplikasi
 * otomatis mencoba model cadangan dari provider yang sama — rantai di
 * PenyediaAi), dan tombol "Kelola Kunci API" (kunci cadangan).
 *
 * Pilihan disimpan di SharedPreferences privat "pengaturan":
 * ai_provider (bawaan "gemini"), ai_beralih_model (bawaan true).
 * Kunci API disimpan terpisah (KunciApi, pref "kunci_api").
 */
public class PengaturanAiActivity extends Activity {

    public static final String KUNCI_PROVIDER = "ai_provider";
    public static final String KUNCI_BERALIH_MODEL = "ai_beralih_model";

    private String kodeBahasa;
    private RadioGroup rgProvider;
    private TextView tvProviderSaatIni;
    /** Katalog model per provider (judul kelompok + satu baris per model). */
    private LinearLayout katalogModel;
    private CheckBox cbBeralih;

    /** Provider terpilih; bawaan PenyediaAi.KODE_BAWAAN ("gemini"). */
    public static String providerTerpilih(Context ctx) {
        String kode = PengaturanActivity.baca(ctx).getString(
                KUNCI_PROVIDER, PenyediaAi.KODE_BAWAAN);
        return PenyediaAi.dariKode(kode) == null
                ? PenyediaAi.KODE_BAWAAN : kode;
    }

    /** Apakah pengalihan otomatis ke model cadangan aktif? (bawaan true). */
    public static boolean beralihModelAktif(Context ctx) {
        return PengaturanActivity.baca(ctx).getBoolean(KUNCI_BERALIH_MODEL, true);
    }

    /** Model utama provider terpilih saat ini. */
    public static String modelUtamaAktif(Context ctx) {
        return PenyediaAi.modelUtama(providerTerpilih(ctx));
    }

    /** Apakah ada minimal satu kunci tersimpan untuk provider ini? */
    public static boolean kunciTersedia(Context ctx, String kodeProvider) {
        if (ctx == null || kodeProvider == null) return false;
        final SharedPreferences pref = ctx.getSharedPreferences(
                "kunci_api", Context.MODE_PRIVATE);
        KunciApi.Penyimpanan s = new KunciApi.Penyimpanan() {
            @Override
            public String baca(String kunci, String bawaan) {
                return pref.getString(kunci, bawaan);
            }

            @Override
            public void tulis(String kunci, String nilai) {
                pref.edit().putString(kunci, nilai).apply();
            }
        };
        return KunciApi.jumlahKunci(s, kodeProvider) > 0;
    }

    /**
     * Model berikutnya yang harus dicoba bila modelSaatIni error.
     * Mengembalikan null bila pengalihan dimatikan, provider/model
     * tidak dikenal, atau rantai sudah habis.
     */
    public static String modelCadanganBerikutnya(Context ctx, String modelSaatIni) {
        if (!beralihModelAktif(ctx)) return null;
        return PenyediaAi.modelCadanganSesudah(providerTerpilih(ctx), modelSaatIni);
    }

    private String t(String kunci) {
        return TeksUI.teks(kodeBahasa, kunci);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kodeBahasa = Bahasa.kodeEfektif(
                PengaturanActivity.baca(this).getString(
                        PengaturanActivity.KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage());
        TeksUI.kodeAktif = kodeBahasa;
        setTitle(t("Pengaturan AI"));

        ScrollView sv = new ScrollView(this);
        LinearLayout r = newRoot();
        sv.addView(r);
        setContentView(sv);

        heading(r, t("Pengaturan AI"), 20);
        label(r, t("Penyedia AI untuk pembuatan aplikasi (online menyusul; saat ini masih AI lokal)"), false);

        // ---- Pilih provider (RadioGroup; nama + model utama) ----
        // Tiap baris boleh membungkus ke baris kedua (setSingleLine
        // false + lebar penuh) supaya nama model yang panjang tidak
        // terpotong aneh.
        rgProvider = new RadioGroup(this);
        rgProvider.setOrientation(RadioGroup.VERTICAL);
        final String providerAwal = providerTerpilih(this);
        PenyediaAi.Provider[] semua = PenyediaAi.SEMUA;
        for (int i = 0; i < semua.length; i++) {
            RadioButton rb = new RadioButton(this);
            rb.setText(semua[i].nama + " — " + semua[i].modelUtama());
            rb.setTag(semua[i].kode);
            rb.setTextSize(15);
            rb.setSingleLine(false);
            rb.setPadding(0, dp(4), 0, dp(4));
            rb.setChecked(semua[i].kode.equals(providerAwal));
            rgProvider.addView(rb, new LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    ViewGroup.LayoutParams.WRAP_CONTENT));
        }
        r.addView(rgProvider, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        rgProvider.setOnCheckedChangeListener(new RadioGroup.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(RadioGroup group, int checkedId) {
                RadioButton rb = (RadioButton) group.findViewById(checkedId);
                if (rb == null) return;
                String kode = (String) rb.getTag();
                SharedPreferences.Editor ed = PengaturanActivity.baca(
                        PengaturanAiActivity.this).edit();
                ed.putString(KUNCI_PROVIDER, kode);
                ed.apply();
                perbaruiInfoModel(kode);
                announce(t("Provider saat ini:") + " "
                        + PenyediaAi.dariKode(kode).nama);
            }
        });

        tvProviderSaatIni = label(r, "", false);
        // Katalog model dikelompokkan per provider (judul kelompok yang
        // jelas + satu baris per model, supaya nama panjang membungkus
        // ke baris kedua, bukan terpotong). Dibangun ulang di
        // perbaruiInfoModel tiap kali provider berubah.
        heading(r, t("Daftar model per provider"), 16);
        katalogModel = new LinearLayout(this);
        katalogModel.setOrientation(LinearLayout.VERTICAL);
        r.addView(katalogModel, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT));
        perbaruiInfoModel(providerAwal);

        // ---- Kotak centang beralih model saat provider error ----
        cbBeralih = new CheckBox(this);
        cbBeralih.setText(t("Beralih model saat provider error"));
        cbBeralih.setTextSize(15);
        cbBeralih.setPadding(0, dp(10), 0, dp(2));
        cbBeralih.setChecked(beralihModelAktif(this));
        cbBeralih.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                SharedPreferences.Editor ed = PengaturanActivity.baca(
                        PengaturanAiActivity.this).edit();
                ed.putBoolean(KUNCI_BERALIH_MODEL, isChecked);
                ed.apply();
            }
        });
        r.addView(cbBeralih);
        label(r, t("Bila dicentang, bila model utama error, aplikasi akan mencoba model cadangan dari provider yang sama (berlaku saat pemakaian penyedia online sudah aktif)."), true);

        // ---- Kelola Kunci API ----
        button(r, t("Kelola Kunci API"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(PengaturanAiActivity.this,
                            KelolaKunciActivity.class));
                } catch (Throwable e) {
                    Toast.makeText(PengaturanAiActivity.this,
                            t("Gagal membuka Kelola Kunci API: ") + e.getMessage(),
                            Toast.LENGTH_SHORT).show();
                }
            }
        });
        int jumlah = KunciApi.jumlahKunci(penyimpananKunci(),
                providerTerpilih(this));
        label(r, t("Kunci API tersimpan") + ": " + jumlah, true);
        label(r, t("Kunci API hanya tersimpan di HP ini"), true);
    }

    /**
     * Perbarui label provider dan katalog model sesudah pilihan berubah.
     *
     * Katalog menampilkan SEMUA provider, tiap provider sebagai satu
     * kelompok berjudul nama provider, dengan satu baris per model:
     * model utama provider yang dipilih ditandai "✓ ... model utama,
     * sedang dipilih" (teks tebal), model gratis ditandai "— Gratis"
     * (termasuk lima model gratis OpenRouter), model cadangan
     * provider aktif ditandai "cadangan". Tiap baris adalah TextView
     * lebar penuh yang membungkus otomatis, jadi nama model panjang
     * tidak terpotong. Isi baris berupa teks biasa, sehingga screen
     * reader (mis. TalkBack/Jieshuo) membacanya apa adanya, termasuk
     * kata "sedang dipilih" dan "Gratis".
     */
    private void perbaruiInfoModel(String kode) {
        PenyediaAi.Provider p = PenyediaAi.dariKode(kode);
        if (p == null) return;
        tvProviderSaatIni.setText(t("Provider saat ini:") + " " + p.nama);
        if (katalogModel == null) return;
        katalogModel.removeAllViews();
        PenyediaAi.Provider[] semua = PenyediaAi.SEMUA;
        for (int i = 0; i < semua.length; i++) {
            PenyediaAi.Provider pr = semua[i];
            TextView judul = new TextView(this);
            judul.setText(pr.nama);
            judul.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
            judul.setTextSize(15);
            judul.setPadding(0, dp(8), 0, dp(2));
            katalogModel.addView(judul);
            boolean aktif = pr.kode.equals(kode);
            for (int m = 0; m < pr.model.length; m++) {
                String model = pr.model[m];
                boolean utama = aktif && m == 0;
                StringBuilder baris = new StringBuilder();
                baris.append(utama ? "✓ " : "• ");
                baris.append(model);
                if (PenyediaAi.gratis(pr.kode, model)) {
                    baris.append(" — ").append(t("Gratis"));
                }
                if (utama) {
                    baris.append(TeksUI.t(", ")).append(t("model utama, sedang dipilih"));
                } else if (aktif) {
                    baris.append(TeksUI.t(", ")).append(t("cadangan"));
                }
                TextView tv = new TextView(this);
                tv.setText(baris.toString());
                GayaStudio.label(tv, 14);
                if (utama) {
                    tv.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
                }
                tv.setPadding(dp(12), dp(2), 0, dp(2));
                katalogModel.addView(tv);
            }
        }
    }

    /** Penyimpanan kunci (SharedPreferences privat "kunci_api"). */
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

    private void announce(String text) {
        try {
            getWindow().getDecorView().announceForAccessibility(text);
        } catch (Throwable ignored) {
        }
    }
}
