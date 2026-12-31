package com.androlua;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.Context;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.os.Bundle;
import android.os.Environment;
import android.text.Editable;
import android.text.InputType;
import android.text.TextWatcher;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;

/**
 * Layar Pengaturan Kautsar Builder dalam Java murni (Batch pasca-v2).
 *
 * Dibuka dari menu Opsi di JavaHomeActivity ("Pengaturan"). Semua nilai
 * disimpan di SharedPreferences "pengaturan" (MODE_PRIVATE) dengan kunci
 * yang didefinisikan di bawah — kunci dan nilai bawaan dipakai juga oleh
 * layar lain (CreateProjectActivity membaca Build, EditorActivity membaca
 * ukuran font, ModeSuaraActivity membaca kecepatan suara).
 *
 * JUJUR: tidak semua pengaturan langsung diterapkan. Yang hanya tersimpan
 * ditulis keterangannya di layar — tersimpan untuk pembaruan berikutnya,
 * bukan dipalsukan seolah sudah jalan. Folder Proyek kini benar-benar
 * dipakai (FolderProyek) dan Cadangan Otomatis benar-benar dijadwalkan
 * (PenjadwalCadangan/PenerimaCadangan). Yang sudah diterapkan: GitHub Actions
 * (membuka dialog GithubSettings), Tanda Tangan (membuka KeystoreActivity),
 * Kecepatan Suara (dipakai ModeSuaraActivity), Ukuran Font Editor (dipakai
 * EditorActivity), Build (dipakai CreateProjectActivity sebagai nilai awal),
 * Reset/Hapus Data (aksi nyata).
 *
 * UI dibuat programatik (tanpa layout XML), mengikuti pola JavaHomeActivity
 * dan helper GayaStudio (tema terang ala Android Studio, Tahap 3J).
 */
public class PengaturanActivity extends Activity {
    /** Kategori awal dari tab Pengaturan Kausar APK Builder Plus. */
    public static final String EXTRA_KATEGORI = "kategori_awal";
    public static final String NAMA_PREF = "pengaturan";

    public static final String KUNCI_BAHASA = "bahasa";
    public static final String KUNCI_KECEPATAN_SUARA = "kecepatan_suara";
    public static final String KUNCI_FONT_EDITOR = "ukuran_font_editor";
    public static final String KUNCI_BUILD_TARGET = "build_target_sdk";
    public static final String KUNCI_BUILD_PISAH = "build_pisah_default";
    public static final String KUNCI_BUNYI_BUILD = "bunyi_build_selesai";
    public static final String KUNCI_CADANGAN = "cadangan_otomatis";
    public static final String KUNCI_FOLDER_PROYEK = "folder_proyek";

    // Reorganisasi pengaturan 2026-11-17 (kategori GitHub / Bangun / Tema).
    /** GitHub: enkripsi keamanan aplikasi saat build (bawaan: aktif). */
    public static final String KUNCI_GITHUB_KEAMANAN = "github_keamanan";
    /** GitHub: tanda tangan pribadi sebagai bawaan proyek baru. */
    public static final String KUNCI_GITHUB_TANDA_TANGAN = "github_tanda_tangan_pribadi";
    /** GitHub: simpan build yang berhasil ke history. */
    public static final String KUNCI_GITHUB_HISTORY = "github_simpan_history";
    /** Bangun perangkat: simpan kata sandi keystore (bawaan: mati). */
    public static final String KUNCI_BANGUN_SIMPAN_SANDI = "bangun_simpan_kata_sandi";
    /** Bangun perangkat: simpan build yang berhasil ke history. */
    public static final String KUNCI_BANGUN_HISTORY = "bangun_simpan_history";
    /** Tema aplikasi: id tema aksen (biru/hijau/ungu/merah/oranye). */
    public static final String KUNCI_TEMA = "tema_aplikasi";
    /** Anti tamper aplikasi hasil build (bawaan: mati). Diatur di kategori Tanda Tangan. */
    public static final String KUNCI_ANTI_TAMPER = "anti_tamper";
    /** Acak folder res saat kompilasi aplikasi (bawaan: mati). Diatur di Pengaturan Bangun APK Perangkat. */
    public static final String KUNCI_ACAK_RES = "acak_res";
    /** Nama acak pengganti folder res; kosong sama dengan nama bawaan. */
    public static final String KUNCI_ACAK_RES_NAMA = "acak_res_nama";
    /** Nama bawaan pengganti folder res bila kotak edit kosong. */
    public static final String NAMA_ACAK_RES_BAWAAN = "Jepot";

    /** Keamanan GitHub aktif? (bawaan true = skrip hasil build dienkripsi). */
    public static boolean keamananGithub(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_GITHUB_KEAMANAN, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** Tanda tangan pribadi sebagai bawaan proyek baru? (bawaan false). */
    public static boolean tandaTanganPribadiBawaan(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_GITHUB_TANDA_TANGAN, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Simpan build GitHub yang berhasil ke history? (bawaan true). */
    public static boolean simpanHistoryGithub(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_GITHUB_HISTORY, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    /** Simpan kata sandi keystore saat menandatangani di perangkat? (bawaan false). */
    public static boolean simpanKataSandiBangun(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_BANGUN_SIMPAN_SANDI, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Simpan build perangkat yang berhasil ke history? (bawaan true). */
    public static boolean simpanHistoryBangun(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_BANGUN_HISTORY, true);
        } catch (Throwable ignored) {
            return true;
        }
    }

    /**
     * Anti tamper sebagai bawaan build? (bawaan false). Nilai ini bawaan
     * umum; setelan per proyek di settings.gradle proyek menimpanya bila
     * proyek itu punya setelan antiTamper sendiri.
     */
    public static boolean antiTamperBawaan(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_ANTI_TAMPER, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Acak folder res saat kompilasi aplikasi aktif? (bawaan false). */
    public static boolean acakRes(Context ctx) {
        try {
            return baca(ctx).getBoolean(KUNCI_ACAK_RES, false);
        } catch (Throwable ignored) {
            return false;
        }
    }

    /**
     * Nama acak pengganti folder res. Kosong (atau belum pernah
     * disimpan) sama dengan nama bawaan "Jepot".
     */
    public static String namaAcakRes(Context ctx) {
        try {
            String v = baca(ctx).getString(KUNCI_ACAK_RES_NAMA, NAMA_ACAK_RES_BAWAAN);
            if (v == null || v.trim().isEmpty()) return NAMA_ACAK_RES_BAWAAN;
            return v.trim();
        } catch (Throwable ignored) {
            return NAMA_ACAK_RES_BAWAAN;
        }
    }

    /** Id tema aplikasi saat ini (bawaan "biru"). */
    public static String temaAplikasi(Context ctx) {
        try {
            String v = baca(ctx).getString(KUNCI_TEMA, "biru");
            return v == null || v.isEmpty() ? "biru" : v;
        } catch (Throwable ignored) {
            return "biru";
        }
    }

    // ------------------------------------------------- kata sandi keystore
    // Disimpan di SharedPreferences "pengaturan" (penyimpanan privat aplikasi,
    // hanya aplikasi ini yang bisa membaca). Dipakai bila centang "Simpan kata
    // sandi" di Pengaturan Bangun APK Perangkat aktif. Kata sandi hanya dipakai
    // bila centang itu aktif; bila dimatikan, kata sandi tersimpan tidak dipakai.

    private static String kunciSandiKeystore(String nama) {
        return "sandi_keystore_" + (nama == null ? "" : nama);
    }

    /** Simpan kata sandi untuk satu keystore (dipanggil saat menandatangani). */
    public static void simpanKataSandiKeystore(Context ctx, String nama, String sandi) {
        try {
            if (sandi == null || sandi.isEmpty()) return;
            baca(ctx).edit().putString(kunciSandiKeystore(nama), sandi).apply();
        } catch (Throwable ignored) {
        }
    }

    /** Baca kata sandi tersimpan untuk satu keystore ("" bila tidak ada). */
    public static String bacaKataSandiKeystore(Context ctx, String nama) {
        try {
            String v = baca(ctx).getString(kunciSandiKeystore(nama), "");
            return v == null ? "" : v;
        } catch (Throwable ignored) {
            return "";
        }
    }

    /** Hapus kata sandi tersimpan untuk satu keystore. */
    public static void hapusKataSandiKeystore(Context ctx, String nama) {
        try {
            baca(ctx).edit().remove(kunciSandiKeystore(nama)).apply();
        } catch (Throwable ignored) {
        }
    }

    public static final String FOLDER_PROYEK_BAWAAN =
            FolderProyek.bawaan().getPath();

    /** Baca SharedPreferences "pengaturan" (dipakai layar lain). */
    public static SharedPreferences baca(Context ctx) {
        return ctx.getSharedPreferences(NAMA_PREF, Context.MODE_PRIVATE);
    }

    /** Kecepatan suara Mode Suara (0.5–2.0; bawaan 1.0). */
    public static float kecepatanSuara(Context ctx) {
        try {
            float v = baca(ctx).getFloat(KUNCI_KECEPATAN_SUARA, 1.0f);
            if (v < 0.5f) return 0.5f;
            if (v > 2.0f) return 2.0f;
            return v;
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }

    /** Ukuran font editor dalam sp: Kecil 11, Sedang 13, Besar 16. */
    public static int ukuranFontEditor(Context ctx) {
        try {
            String v = baca(ctx).getString(KUNCI_FONT_EDITOR, "sedang");
            if ("kecil".equals(v)) return 11;
            if ("besar".equals(v)) return 16;
            return 13;
        } catch (Throwable ignored) {
            return 13;
        }
    }

    private SharedPreferences pref;
    private LinearLayout root;
    /** Kode bahasa efektif layar ini (tahap tampilan B, 2026-11-23). */
    private String kodeBahasa = "id";

    /** Teks antarmuka dalam bahasa efektif (TeksUI, fallback Indonesia). */
    private String t(String kunci) {
        return TeksUI.teks(kodeBahasa, kunci);
    }

    private TextView nilaiBahasa;
    private TextView nilaiSuara;
    private TextView nilaiFont;
    private TextView nilaiCadangan;
    private TextView nilaiFolder;
    private EditText eTarget;
    private EditText eTokenGithub;

    /** Kategori yang sedang dibuka; null = menu kategori. */
    private String kategoriAktif;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kodeBahasa = Bahasa.kodeEfektif(
                getSharedPreferences(NAMA_PREF, MODE_PRIVATE).getString(
                        KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage());
        TeksUI.kodeAktif = kodeBahasa;
        setTitle(t("Pengaturan"));
        pref = getSharedPreferences(NAMA_PREF, MODE_PRIVATE);
        // Terapkan tema aplikasi yang tersimpan (reorganisasi pengaturan 2026-11-17).
        PaletStudio.terapkanTema(temaAplikasi(this));
        String kategoriAwal = getIntent() == null ? null
                : getIntent().getStringExtra(EXTRA_KATEGORI);
        if (kategoriAwal != null && !kategoriAwal.isEmpty()) {
            tampilkanKategori(kategoriAwal);
        } else {
            tampilkanMenuKategori();
        }
    }

    @Override
    public void onBackPressed() {
        // Di dalam kategori: tombol kembali perangkat kembali ke menu
        // kategori (bukan keluar / bukan ke menu utama). Di menu kategori:
        // keluar seperti biasa.
        if (kategoriAktif != null) {
            tampilkanMenuKategori();
            return;
        }
        super.onBackPressed();
    }

    /** Kosongkan acuan ke tampilan bagian (supaya muatUlangNilai tidak menyentuh tampilan lama). */
    private void resetFieldTampilan() {
        nilaiBahasa = null;
        nilaiSuara = null;
        nilaiFont = null;
        nilaiCadangan = null;
        nilaiFolder = null;
        eTarget = null;
        eTokenGithub = null;
    }

    /** Menu kategori pengaturan (reorganisasi 2026-11-17). */
    private void tampilkanMenuKategori() {
        kategoriAktif = null;
        resetFieldTampilan();
        ScrollView sv = new ScrollView(this);
        root = newRoot();
        sv.addView(root);
        setContentView(sv);

        judul(t("Pengaturan"));
        labelKecil(t("Pilih kategori pengaturan. Setiap kategori punya tombol ")
                + t("\"Kembali ke Sebelumnya\" untuk kembali ke menu ini."));
        tombolKategori(t("Pengaturan GitHub"), "github",
                t("Keamanan, tanda tangan pribadi, history, dan token GitHub."));
        // Pengaturan AI di SAMPING Pengaturan GitHub (perintah al kautsar
        // 2026-11-24): provider AI, model cadangan, dan kunci API.
        tombolKategori(t("Pengaturan AI"), "ai",
                t("Penyedia AI untuk pembuatan aplikasi (online menyusul; saat ini masih AI lokal)"));
        tombolKategori(t("Pengaturan Bangun APK Perangkat"), "bangun",
                t("Simpan kata sandi keystore dan history build di perangkat."));
        tombolKategori(t("Tanda Tangan"), "tandatangan",
                t("Buat keystore untuk tanda tangan pribadi."));
        tombolKategori(t("Folder Proyek"), "folder",
                t("Lokasi folder proyek."));
        tombolKategori(t("Bahasa dan Suara"), "bahasa",
                t("Bahasa antarmuka dan kecepatan suara Mode Suara."));
        tombolKategori(t("Ukuran Teks dan Tampilan"), "font",
                t("Ukuran font editor kode."));
        tombolKategori(t("Build"), "build",
                t("SDK target bawaan dan pisah arsitektur bawaan."));
        tombolKategori(t("Notifikasi"), "notifikasi",
                t("Bunyi saat build selesai."));
        tombolKategori(t("Cadangan Otomatis"), "cadangan",
                t("Jadwal cadangan proyek."));
        tombolKategori(t("Privasi dan Data"), "privasi",
                t("Reset pengaturan dan hapus data aplikasi."));

        // Bahasa Aplikasi di PALING BAWAH Pengaturan (perintah al kautsar
        // 2026-11-23): 50 bahasa + pencarian, bawaan mengikuti sistem.
        judul(t("Bahasa Aplikasi"));
        label(t("Bahasa saat ini:") + " " + Bahasa.labelPilihan(
                pref.getString(KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage()));
        labelKecil(t("Bawaan mengikuti sistem Android. Bahasa terpilih dipakai ")
                + t("di Tentang Alat dan menjadi bahasa aplikasi. Tersedia 50 ")
                + t("bahasa dengan pencarian."));
        button(t("Pilih Bahasa Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(PengaturanActivity.this, BahasaActivity.class));
                } catch (Throwable t) {
                    toast(TeksUI.t("Gagal membuka pemilih bahasa: ") + t.getMessage());
                }
            }
        });

        button(t("Kembali ke Menu Utama"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        announce(t("Pengaturan") + t(". Pilih kategori."));
    }

    /** Satu baris kategori di menu: tombol + keterangan kecil. */
    private void tombolKategori(String nama, final String id, String keterangan) {
        button(nama, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tampilkanKategori(id);
            }
        });
        labelKecil(keterangan);
    }

    /** Buka satu kategori (isinya + tombol Kembali ke Sebelumnya). */
    private void tampilkanKategori(String id) {
        // Pengaturan AI adalah layar sendiri, bukan bagian di sini:
        // buka aktivitasnya dan biarkan menu kategori tetap seperti semula.
        if ("ai".equals(id)) {
            try {
                startActivity(new Intent(this, PengaturanAiActivity.class));
            } catch (Throwable e) {
                Toast.makeText(this, t("Gagal membuka Pengaturan AI: ") + e.getMessage(),
                        Toast.LENGTH_SHORT).show();
            }
            return;
        }
        kategoriAktif = id;
        resetFieldTampilan();
        ScrollView sv = new ScrollView(this);
        root = newRoot();
        sv.addView(root);
        setContentView(sv);

        if ("github".equals(id)) {
            bagianGithub();
        } else if ("bangun".equals(id)) {
            bagianBangunPerangkat();
        } else if ("tema".equals(id)) {
            bagianTema();
        } else if ("tandatangan".equals(id)) {
            bagianTandaTangan();
        } else if ("folder".equals(id)) {
            bagianFolder();
        } else if ("bahasa".equals(id)) {
            bagianBahasaSuara();
        } else if ("font".equals(id)) {
            bagianFont();
        } else if ("build".equals(id)) {
            bagianBuild();
        } else if ("notifikasi".equals(id)) {
            bagianNotifikasi();
        } else if ("cadangan".equals(id)) {
            bagianCadangan();
        } else if ("privasi".equals(id)) {
            bagianPrivasi();
        } else {
            tampilkanMenuKategori();
            return;
        }

        tombolKembaliKeSebelumnya();
        announce(judulKategori(id));
    }

    private String judulKategori(String id) {
        if ("ai".equals(id)) return t("Pengaturan AI");
        if ("github".equals(id)) return t("Pengaturan GitHub");
        if ("bangun".equals(id)) return t("Pengaturan Bangun APK Perangkat");
        if ("tema".equals(id)) return t("Tema");
        if ("tandatangan".equals(id)) return t("Tanda Tangan");
        if ("folder".equals(id)) return t("Folder Proyek");
        if ("bahasa".equals(id)) return t("Bahasa dan Suara");
        if ("font".equals(id)) return t("Ukuran Teks dan Tampilan");
        if ("build".equals(id)) return t("Build");
        if ("notifikasi".equals(id)) return t("Notifikasi");
        if ("cadangan".equals(id)) return t("Cadangan Otomatis");
        if ("privasi".equals(id)) return t("Privasi dan Data");
        return t("Pengaturan");
    }

    /** Tombol kembali ke menu kategori (bukan ke menu utama). */
    private void tombolKembaliKeSebelumnya() {
        button(t("Kembali ke Sebelumnya"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tampilkanMenuKategori();
            }
        });
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Ganti bahasa langsung tanpa restart (Fitur 11).
        if (SegarBahasa.periksa(this)) return;
        PasangHelper.lanjutkanPasangTertunda(this);
        muatUlangNilai();
    }

    // ------------------------------------------------------------------ UI

    private LinearLayout newRoot() {
        LinearLayout r = new LinearLayout(this);
        r.setOrientation(LinearLayout.VERTICAL);
        GayaStudio.latar(r);
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        return r;
    }

    private void judul(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        GayaStudio.judul(tv, 18);
        tv.setPadding(0, dp(14), 0, dp(4));
        root.addView(tv);
    }

    private TextView label(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        GayaStudio.label(tv, 14);
        tv.setPadding(0, dp(8), 0, dp(2));
        root.addView(tv);
        return tv;
    }

    private void labelKecil(String text) {
        TextView tv = new TextView(this);
        tv.setText(text);
        GayaStudio.labelKecil(tv, 12);
        tv.setPadding(0, dp(2), 0, dp(2));
        root.addView(tv);
    }

    private Button button(String text, View.OnClickListener onClick) {
        Button b = new Button(this);
        b.setText(text);
        b.setOnClickListener(onClick);
        GayaStudio.tombol(b);
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        root.addView(b, lp);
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

    private void toast(String text) {
        Toast.makeText(this, text, Toast.LENGTH_SHORT).show();
    }

    private void simpan(String kunci, String nilai) {
        pref.edit().putString(kunci, nilai).apply();
    }

    private void simpan(String kunci, boolean nilai) {
        pref.edit().putBoolean(kunci, nilai).apply();
    }

    private void simpan(String kunci, int nilai) {
        pref.edit().putInt(kunci, nilai).apply();
    }

    private void simpan(String kunci, float nilai) {
        pref.edit().putFloat(kunci, nilai).apply();
    }

    /** Dialog pilihan umum: opsi ditampilkan, yang dipilih disimpan. */
    private void pilihNilai(String judul, final String[] opsi, int terpilih,
                            final DialogInterface.OnClickListener pendengar) {
        announce(judul + ". " + opsi.length + TeksUI.t(" pilihan."));
        new AlertDialog.Builder(this)
                .setTitle(judul)
                .setSingleChoiceItems(opsi, terpilih, pendengar)
                .setNegativeButton(t("Batal"), null)
                .show();
    }

    private int indeks(String[] nilai, String cari, int bawaan) {
        if (cari == null) return bawaan;
        for (int i = 0; i < nilai.length; i++) {
            if (nilai[i].equals(cari)) return i;
        }
        return bawaan;
    }

    // ------------------------------------------------------- nilai tampilan

    private void muatUlangNilai() {
        if (nilaiBahasa != null) {
            nilaiBahasa.setText(t("Bahasa saat ini:") + " " + labelBahasa(
                    pref.getString(KUNCI_BAHASA, Bahasa.SISTEM)));
        }
        if (nilaiSuara != null) {
            nilaiSuara.setText(t("Kecepatan saat ini:") + " " + labelSuara(
                    pref.getFloat(KUNCI_KECEPATAN_SUARA, 1.0f)));
        }
        if (nilaiFont != null) {
            nilaiFont.setText(t("Ukuran saat ini:") + " " + labelFont(
                    pref.getString(KUNCI_FONT_EDITOR, "sedang")));
        }
        if (nilaiCadangan != null) {
            nilaiCadangan.setText(t("Cadangan saat ini:") + " " + labelCadangan(
                    pref.getString(KUNCI_CADANGAN, "mati")));
        }
        if (nilaiFolder != null) {
            nilaiFolder.setText(t("Folder saat ini:") + " " + folderProyek());
        }
    }

    /** Folder proyek aktif (tervalidasi; jatuh ke bawaan bila tidak valid). */
    private String folderProyek() {
        return FolderProyek.jalur(this);
    }

    private static String labelBahasa(String v) {
        return Bahasa.labelPilihan(v, java.util.Locale.getDefault().getLanguage());
    }

    private static String labelSuara(float v) {
        if (v <= 0.5f) return TeksUI.t("0,5x (lambat)");
        if (v <= 0.75f) return "0,75x";
        if (v <= 1.0f) return TeksUI.t("1x (normal)");
        if (v <= 1.25f) return "1,25x";
        if (v <= 1.5f) return "1,5x";
        return TeksUI.t("2x (cepat)");
    }

    private static String labelFont(String v) {
        if ("kecil".equals(v)) return TeksUI.t("Kecil");
        if ("besar".equals(v)) return TeksUI.t("Besar");
        return TeksUI.t("Sedang");
    }

    private static String labelCadangan(String v) {
        if ("harian".equals(v)) return TeksUI.t("Harian");
        if ("mingguan".equals(v)) return TeksUI.t("Mingguan");
        return TeksUI.t("Mati");
    }

    // ------------------------------------------------------------- bagian 1

    // ------------------------------------------------------- bagian GitHub

    /** Kotak centang yang langsung disimpan ke SharedPreferences "pengaturan". */
    private CheckBox kotakCentang(String teks, boolean tercentang,
                                  final String kunci) {
        final CheckBox cb = new CheckBox(this);
        cb.setText(teks);
        cb.setChecked(tercentang);
        root.addView(cb);
        cb.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(
                            android.widget.CompoundButton buttonView, boolean isChecked) {
                        simpan(kunci, isChecked);
                    }
                });
        return cb;
    }

    private void bagianGithub() {
        judul(t("Pengaturan GitHub"));
        labelKecil(t("Pengaturan build lewat GitHub Actions. Token yang sama ")
                + t("dipakai menu Bangun Proyek (online)."));

        // 1) Keamanan — enkripsi keamanan aplikasi.
        kotakCentang(t("Keamanan (enkripsi keamanan aplikasi)"),
                pref.getBoolean(KUNCI_GITHUB_KEAMANAN, true),
                KUNCI_GITHUB_KEAMANAN);
        labelKecil(t("Dicentang: skrip aplikasi hasil build dienkripsi ")
                + t("sehingga tidak langsung bisa dibaca orang lain. ")
                + t("Bila dimatikan, skrip aplikasi hasil build tidak ")
                + t("dienkripsi dan bisa dibaca dari APK."));

        // 2) Tanda tangan pribadi (bawaan proyek baru).
        kotakCentang(t("Gunakan tanda tangan pribadi"),
                pref.getBoolean(KUNCI_GITHUB_TANDA_TANGAN, false),
                KUNCI_GITHUB_TANDA_TANGAN);
        labelKecil(t("Dicentang: centang \"Gunakan tanda tangan pribadi\" di ")
                + t("layar Buat Proyek sudah aktif sejak awal. Buat keystore ")
                + t("dulu di kategori Tanda Tangan bila belum ada."));

        // 3) Buat ke history.
        kotakCentang(t("Simpan build ke history"),
                pref.getBoolean(KUNCI_GITHUB_HISTORY, true),
                KUNCI_GITHUB_HISTORY);
        labelKecil(t("Dicentang: setiap build GitHub yang berhasil dicatat ")
                + t("ke history build."));
        button(t("Lihat History Build"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tampilkanHistory(RiwayatBuild.JENIS_GITHUB);
            }
        });

        // 4) Token — PALING AKHIR.
        judul(t("Token akses GitHub"));
        label(t("Token akses GitHub"));
        eTokenGithub = new EditText(this);
        GayaStudio.edit(eTokenGithub);
        eTokenGithub.setHint(TeksUI.t("Tempel token di sini, contoh: ghp_xxxxxxxx"));
        eTokenGithub.setInputType(InputType.TYPE_CLASS_TEXT
                | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        eTokenGithub.setText(GithubSettings.bacaToken(this));
        eTokenGithub.setTextSize(14);
        eTokenGithub.setSingleLine(true);
        root.addView(eTokenGithub, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        LinearLayout barisToken = new LinearLayout(this);
        barisToken.setOrientation(LinearLayout.HORIZONTAL);
        Button bTempel = new Button(this);
        bTempel.setText(t("Tempel Token"));
        bTempel.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tempelToken();
            }
        });
        GayaStudio.tombol(bTempel);
        LinearLayout.LayoutParams lpTempel = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpTempel.rightMargin = dp(8);
        barisToken.addView(bTempel, lpTempel);
        Button bSimpanToken = new Button(this);
        bSimpanToken.setText(t("Simpan Token"));
        bSimpanToken.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                simpanTokenGithub();
            }
        });
        GayaStudio.tombol(bSimpanToken);
        barisToken.addView(bSimpanToken, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        root.addView(barisToken, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        labelKecil(t("Cukup token. Repo privat \"pembuat-aplikasi-build\" dibuat ")
                + t("otomatis di akun GitHub Anda, lalu workflow dan mesin build ")
                + TeksUI.t("diunggah sendiri."));
        labelKecil(t("Cara membuat token: GitHub > Settings > Developer settings ")
                + TeksUI.t("> Personal access tokens > Tokens (classic) > Generate new ")
                + t("token. Centang izin \"repo\" dan \"workflow\"."));
        labelKecil(t("Token disimpan hanya di penyimpanan privat aplikasi ini."));
    }

    /** Tempel token dari papan klip ke kotak token. */
    private void tempelToken() {
        try {
            ClipboardManager cm = (ClipboardManager)
                    getSystemService(Context.CLIPBOARD_SERVICE);
            if (cm == null || !cm.hasPrimaryClip()) {
                toast(t("Papan klip kosong"));
                return;
            }
            ClipData clip = cm.getPrimaryClip();
            if (clip == null || clip.getItemCount() == 0) {
                toast(t("Papan klip kosong"));
                return;
            }
            CharSequence t = clip.getItemAt(0).getText();
            if (t == null || t.toString().trim().isEmpty()) {
                toast(t("Papan klip kosong"));
                return;
            }
            if (eTokenGithub != null) eTokenGithub.setText(t.toString().trim());
            toast(t("Token ditempel dari papan klip"));
            announce(t("Token ditempel dari papan klip") + ".");
        } catch (Throwable t) {
            toast("Gagal menempel token: " + t.getMessage());
        }
    }

    /** Simpan token dari kotak token ke github.cfg. */
    private void simpanTokenGithub() {
        try {
            String token = eTokenGithub == null ? ""
                    : eTokenGithub.getText().toString().trim();
            if (GithubSettings.simpanToken(this, token)) {
                toast(t("Token tersimpan"));
                announce(t("Token tersimpan") + ".");
            } else {
                toast(t("Gagal menyimpan token"));
            }
        } catch (Throwable t) {
            toast(t("Gagal menyimpan token") + ": " + t.getMessage());
        }
    }

    /** Tampilkan history build (GitHub / perangkat) dalam dialog. */
    private void tampilkanHistory(String jenis) {
        try {
            java.util.List<String> entri = RiwayatBuild.muat(this, jenis);
            String isi;
            if (entri.isEmpty()) {
                isi = t("Belum ada history build")
                        + ("github".equals(jenis) ? TeksUI.t(" GitHub") : TeksUI.t(" perangkat"))
                        + t(". History tercatat setiap build berhasil bila ")
                        + t("centang \"Simpan build ke history\" aktif.");
            } else {
                StringBuilder sb = new StringBuilder();
                for (int i = entri.size() - 1; i >= 0; i--) {
                    sb.append(entri.get(i)).append("\n");
                }
                isi = sb.toString().trim();
            }
            new AlertDialog.Builder(this)
                    .setTitle("github".equals(jenis)
                            ? t("History Build GitHub") : t("History Build Perangkat"))
                    .setMessage(isi)
                    .setPositiveButton(t("Tutup"), null)
                    .setNeutralButton(t("Hapus"), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            RiwayatBuild.hapus(PengaturanActivity.this, jenis);
                            toast(TeksUI.t("History build dihapus"));
                        }
                    })
                    .show();
        } catch (Throwable t) {
            toast("Gagal membuka history: " + t.getMessage());
        }
    }

    // -------------------------------------------- bagian Bangun APK Perangkat

    private void bagianBangunPerangkat() {
        judul(t("Pengaturan Bangun APK Perangkat"));
        labelKecil(t("Pengaturan build di perangkat (tanpa internet). ")
                + t("Keystore dibuat di kategori Tanda Tangan (menu Buat Keystore)."));

        kotakCentang(t("Simpan kata sandi"),
                pref.getBoolean(KUNCI_BANGUN_SIMPAN_SANDI, false),
                KUNCI_BANGUN_SIMPAN_SANDI);
        labelKecil(t("Dicentang: kata sandi keystore tersimpan otomatis ")
                + t("sehingga saat menandatangani APK tidak perlu memasukkan ")
                + t("kata sandi lagi. Kata sandi hanya tersimpan di penyimpanan ")
                + TeksUI.t("privat aplikasi ini; matikan centang ini bila HP dipakai ")
                + t("bersama orang lain."));

        kotakCentang(t("Simpan build ke history"),
                pref.getBoolean(KUNCI_BANGUN_HISTORY, true),
                KUNCI_BANGUN_HISTORY);
        labelKecil(t("Dicentang: setiap build di perangkat yang berhasil ")
                + t("dicatat ke history build."));
        button(t("Lihat History Build"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                tampilkanHistory(RiwayatBuild.JENIS_PERANGKAT);
            }
        });

        // Acak folder res saat kompilasi aplikasi (perintah Master
        // 2026-12-31): kotak centang + kotak edit nama acak di
        // sebelahnya. Kotak edit HANYA muncul bila dicentang.
        LinearLayout barisAcakRes = new LinearLayout(this);
        barisAcakRes.setOrientation(LinearLayout.HORIZONTAL);
        barisAcakRes.setGravity(android.view.Gravity.CENTER_VERTICAL);
        final CheckBox cbAcakRes = new CheckBox(this);
        cbAcakRes.setText(t("Acak folder res saat kompilasi aplikasi"));
        cbAcakRes.setMinHeight(dp(48));
        boolean acakResAwal = false;
        try {
            acakResAwal = pref.getBoolean(KUNCI_ACAK_RES, false);
        } catch (Throwable ignored) {
        }
        cbAcakRes.setChecked(acakResAwal);
        barisAcakRes.addView(cbAcakRes, new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        final EditText eNamaAcakRes = new EditText(this);
        GayaStudio.edit(eNamaAcakRes);
        eNamaAcakRes.setHint(t("Masukkan nama acak di sini. Kosong sama dengan nama bawaan"));
        eNamaAcakRes.setContentDescription(
                t("Masukkan nama acak di sini. Kosong sama dengan nama bawaan"));
        eNamaAcakRes.setSingleLine(true);
        eNamaAcakRes.setMinHeight(dp(48));
        String namaAcakAwal = NAMA_ACAK_RES_BAWAAN;
        try {
            String tersimpan = pref.getString(KUNCI_ACAK_RES_NAMA, null);
            if (tersimpan != null) namaAcakAwal = tersimpan;
        } catch (Throwable ignored) {
        }
        eNamaAcakRes.setText(namaAcakAwal);
        eNamaAcakRes.setVisibility(acakResAwal ? View.VISIBLE : View.GONE);
        LinearLayout.LayoutParams lpNamaAcak = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lpNamaAcak.leftMargin = dp(8);
        barisAcakRes.addView(eNamaAcakRes, lpNamaAcak);
        LinearLayout.LayoutParams lpBarisAcak = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBarisAcak.topMargin = dp(8);
        root.addView(barisAcakRes, lpBarisAcak);
        labelKecil(t("Dicentang: folder res aplikasi hasil kompilasi diganti namanya menjadi nama acak di kotak edit di sebelahnya. Kosong sama dengan nama bawaan Jepot."));
        cbAcakRes.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(
                            android.widget.CompoundButton buttonView, boolean isChecked) {
                        simpan(KUNCI_ACAK_RES, isChecked);
                        eNamaAcakRes.setVisibility(
                                isChecked ? View.VISIBLE : View.GONE);
                        if (isChecked) {
                            simpan(KUNCI_ACAK_RES_NAMA,
                                    eNamaAcakRes.getText().toString().trim());
                            announce(t("Masukkan nama acak di sini. Kosong sama dengan nama bawaan"));
                        }
                    }
                });
        eNamaAcakRes.addTextChangedListener(new TextWatcher() {
            @Override
            public void beforeTextChanged(CharSequence s, int start, int count, int after) {
            }

            @Override
            public void onTextChanged(CharSequence s, int start, int before, int count) {
            }

            @Override
            public void afterTextChanged(Editable s) {
                simpan(KUNCI_ACAK_RES_NAMA, s.toString().trim());
            }
        });
    }

    // ---------------------------------------------------------------- bagian Tema

    private void bagianTema() {
        judul(t("Tema"));
        labelKecil(t("Warna aplikasi (aksen tombol). Latar tetap terang supaya ")
                + t("semua teks sistem tetap terbaca. Tema tersimpan dan berlaku ")
                + t("mulai layar berikutnya dibuka."));
        label(t("Tema saat ini:") + " " + PaletStudio.namaTema(temaAplikasi(this)));
        for (int i = 0; i < PaletStudio.SEMUA_TEMA.length; i++) {
            final PaletStudio.TemaAksen t = PaletStudio.SEMUA_TEMA[i];
            button(t.nama, new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    pilihTema(t.id);
                }
            });
        }
    }

    /** Simpan tema pilihan dan terapkan warnanya. */
    private void pilihTema(String idTema) {
        try {
            simpan(KUNCI_TEMA, idTema);
            PaletStudio.terapkanTema(idTema);
            toast("Tema tersimpan: " + PaletStudio.namaTema(idTema)
                    + t(". Berlaku mulai layar berikutnya dibuka."));
            announce(t("Tema tersimpan: ") + PaletStudio.namaTema(idTema) + ".");
            tampilkanKategori("tema");
        } catch (Throwable t) {
            toast("Gagal menyimpan tema: " + t.getMessage());
        }
    }

    // ------------------------------------------------------------- bagian 2

    private void bagianTandaTangan() {
        judul(t("Tanda Tangan"));
        labelKecil(t("Keystore untuk tanda tangan pribadi saat build. ")
                + t("Bila belum ada keystore, buat dulu di sini."));
        kotakCentang(t("Anti tamper aplikasi hasil build"),
                pref.getBoolean(KUNCI_ANTI_TAMPER, false),
                KUNCI_ANTI_TAMPER);
        labelKecil(t("Dicentang: aplikasi hasil build di perangkat menjaga ")
                + t("dirinya sendiri. Saat dibuka, aplikasi memeriksa tanda ")
                + TeksUI.t("tangannya dan isi berkas dex-nya; bila ada orang lain ")
                + t("yang menandatangani ulang atau mengubah isinya, aplikasi ")
                + t("menolak berjalan. Debugger dan alat injeksi seperti ")
                + t("Frida/Xposed juga dideteksi, dan jendela aplikasi ")
                + t("dikunci dari rekaman layar. Setelan ini tersimpan juga ")
                + t("di berkas settings.gradle tiap proyek yang dibangun."));
        button(t("Buka Buat Keystore"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(PengaturanActivity.this,
                            KeystoreActivity.class));
                } catch (Throwable t) {
                    toast(TeksUI.t("Gagal membuka Buat Keystore: ") + t.getMessage());
                }
            }
        });
    }

    // ------------------------------------------------------------- bagian 3

    private void bagianFolder() {
        judul(t("Folder Proyek"));
        nilaiFolder = label(t("Folder saat ini:") + " " + folderProyek());
        String alasan = FolderProyek.alasanTerakhir(this);
        if (alasan != null && !alasan.isEmpty()) {
            labelKecil(t("Folder tersimpan tidak bisa dipakai, memakai folder bawaan. Alasan: ")
                    + alasan);
        }
        labelKecil(t("Folder proyek terpilih dipakai untuk daftar proyek, proyek baru, impor, ekspor, dan cadangan. Bawaan: Download/project. Proyek lama tidak dipindah otomatis bila folder diganti."));
        button(t("Ubah Folder Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                ubahFolder();
            }
        });
    }

    private void ubahFolder() {
        final EditText e = new EditText(this);
        GayaStudio.edit(e);
        e.setText(folderProyek());
        e.setSingleLine(true);
        new AlertDialog.Builder(this)
                .setTitle(t("Folder Proyek"))
                .setMessage(TeksUI.t("Tulis jalur folder proyek, contoh: /storage/emulated/0/Download/project"))
                .setView(e)
                .setPositiveButton(t("Simpan"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String v = e.getText().toString().trim();
                        if (v.isEmpty()) {
                            toast(TeksUI.t("Jalur folder tidak boleh kosong"));
                            return;
                        }
                        // Periksa dulu (dibuat + bukti bisa ditulis):
                        // jalur tidak valid tidak disimpan, supaya daftar
                        // proyek tidak diam-diam jatuh ke folder lain.
                        FolderProyek.Hasil hasil = FolderProyek.periksa(v,
                                FolderProyek.bawaan());
                        if (!hasil.valid) {
                            String pesan = t("Folder proyek tidak valid: ")
                                    + hasil.alasan;
                            toast(pesan);
                            announce(pesan);
                            return;
                        }
                        String lama = folderProyek();
                        String baru = hasil.folder.getAbsolutePath();
                        simpan(KUNCI_FOLDER_PROYEK, baru);
                        muatUlangNilai();
                        String pesan = t("Folder proyek tersimpan") + ": " + baru
                                + ". " + t("Proyek lama tetap di folder lama dan tidak dipindah otomatis. Daftar proyek sekarang membaca folder baru: ")
                                + baru;
                        if (baru.equals(lama)) {
                            pesan = t("Folder proyek tersimpan") + ": " + baru;
                        }
                        new AlertDialog.Builder(PengaturanActivity.this)
                                .setTitle(t("Folder Proyek"))
                                .setMessage(pesan)
                                .setPositiveButton(TeksUI.t("OK"), null)
                                .show();
                        announce(pesan);
                    }
                })
                .setNegativeButton(t("Batal"), null)
                .show();
    }

    // ------------------------------------------------------------- bagian 4

    private void bagianBahasaSuara() {
        judul(t("Bahasa dan Suara"));
        nilaiBahasa = label(t("Bahasa saat ini:") + " " + labelBahasa(
                pref.getString(KUNCI_BAHASA, Bahasa.SISTEM)));
        labelKecil(t("Bahasa aplikasi kini dipilih dari pemilih bahasa berisi ")
                + t("50 bahasa dengan pencarian (juga ada di paling bawah menu ")
                + t("Pengaturan). Bawaan mengikuti sistem Android. Bahasa ")
                + t("terpilih dipakai di Tentang Alat dan menjadi bahasa ")
                + TeksUI.t("aplikasi; pilihan berlaku penuh setelah aplikasi dibuka ")
                + TeksUI.t("kembali."));
        button(t("Ubah Bahasa"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                try {
                    startActivity(new Intent(PengaturanActivity.this, BahasaActivity.class));
                } catch (Throwable t) {
                    toast(TeksUI.t("Gagal membuka pemilih bahasa: ") + t.getMessage());
                }
            }
        });
        nilaiSuara = label(t("Kecepatan saat ini:") + " " + labelSuara(
                pref.getFloat(KUNCI_KECEPATAN_SUARA, 1.0f)));
        labelKecil(t("Berlaku di Mode Suara — kecepatan bicara jawaban suara."));
        button(t("Ubah Kecepatan Suara"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final float[] nilai = {0.5f, 0.75f, 1.0f, 1.25f, 1.5f, 2.0f};
                final String[] opsi = {TeksUI.t("0,5x (lambat)"), "0,75x", TeksUI.t("1x (normal)"),
                        "1,25x", "1,5x", TeksUI.t("2x (cepat)")};
                float kini = pref.getFloat(KUNCI_KECEPATAN_SUARA, 1.0f);
                int terpilih = 2;
                for (int i = 0; i < nilai.length; i++) {
                    if (Math.abs(nilai[i] - kini) < 0.01f) terpilih = i;
                }
                pilihNilai(t("Kecepatan Suara"), opsi, terpilih,
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                simpan(KUNCI_KECEPATAN_SUARA, nilai[which]);
                                muatUlangNilai();
                                toast("Kecepatan suara tersimpan: " + opsi[which]);
                                dialog.dismiss();
                            }
                        });
            }
        });
    }

    // ------------------------------------------------------------- bagian 5

    private void bagianFont() {
        judul(t("Ukuran Teks dan Tampilan"));
        nilaiFont = label(t("Ukuran saat ini:") + " " + labelFont(
                pref.getString(KUNCI_FONT_EDITOR, "sedang")));
        labelKecil(t("Berlaku di editor kode (layar Edit Proyek) — berlaku ")
                + t("mulai proyek berikutnya dibuka."));
        button(t("Ubah Ukuran Font Editor"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String[] nilai = {"kecil", "sedang", "besar"};
                final String[] opsi = {TeksUI.t("Kecil"), TeksUI.t("Sedang"), TeksUI.t("Besar")};
                pilihNilai(t("Ukuran Font Editor"), opsi,
                        indeks(nilai, pref.getString(KUNCI_FONT_EDITOR, "sedang"), 1),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                simpan(KUNCI_FONT_EDITOR, nilai[which]);
                                muatUlangNilai();
                                toast("Ukuran font tersimpan: " + opsi[which]);
                                dialog.dismiss();
                            }
                        });
            }
        });
    }

    // ------------------------------------------------------------- bagian 6

    private void bagianBuild() {
        judul(t("Build"));
        label(TeksUI.t("SDK target bawaan (21–36)"));
        eTarget = new EditText(this);
        GayaStudio.edit(eTarget);
        eTarget.setHint(TeksUI.t("Contoh: 33"));
        eTarget.setTextSize(14);
        eTarget.setSingleLine(true);
        eTarget.setInputType(InputType.TYPE_CLASS_NUMBER);
        // Perbaikan fase 3: bacaan preferensi dijaga satu per satu —
        // bila nilai tersimpan bertipe salah di perangkat tertentu
        // (misalnya String dari versi lama), getInt/getBoolean melempar
        // ClassCastException dan seluruh bagian Build gagal dibuka,
        // sehingga centang "Pisah arsitektur sebagai bawaan" tidak
        // pernah bisa dicentang di perangkat itu. Kini memakai bawaan
        // aman (33 / mati) bila bacaannya rusak.
        int targetBawaan = 33;
        try {
            targetBawaan = pref.getInt(KUNCI_BUILD_TARGET, 33);
        } catch (Throwable ignored) {
        }
        eTarget.setText(String.valueOf(targetBawaan));
        root.addView(eTarget, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        labelKecil(t("Dipakai sebagai nilai awal kolom SDK target di layar ")
                + t("Buat Proyek (masih bisa diubah tiap kali membuat proyek)."));
        final CheckBox cbPisah = new CheckBox(this);
        cbPisah.setText(t("Pisah arsitektur sebagai bawaan"));
        boolean pisahBawaan = false;
        try {
            pisahBawaan = pref.getBoolean(KUNCI_BUILD_PISAH, false);
        } catch (Throwable ignored) {
        }
        cbPisah.setChecked(pisahBawaan);
        root.addView(cbPisah);
        labelKecil(t("Dicentang: centang \"arsitektur terpisah\" di layar Buat ")
                + t("Proyek sudah aktif sejak awal (dua APK: 64 bit dan 32 bit)."));
        button(t("Simpan Pengaturan Build"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                String t = eTarget.getText().toString().trim();
                int target = 36;
                try {
                    target = Integer.parseInt(t);
                } catch (Throwable ignored) {
                    toast("SDK target harus angka");
                    return;
                }
                if (target < 21 || target > 36) {
                    toast("SDK target harus 21 sampai 36");
                    return;
                }
                simpan(KUNCI_BUILD_TARGET, target);
                simpan(KUNCI_BUILD_PISAH, cbPisah.isChecked());
                toast(t("Pengaturan Build tersimpan"));
                announce(t("Pengaturan Build tersimpan") + TeksUI.t(". SDK target bawaan: ") + target + ".");
            }
        });
    }

    // ------------------------------------------------------------- bagian 7

    private void bagianNotifikasi() {
        judul(t("Notifikasi"));
        final CheckBox cbBunyi = new CheckBox(this);
        cbBunyi.setText(t("Bunyi saat build selesai"));
        cbBunyi.setChecked(pref.getBoolean(KUNCI_BUNYI_BUILD, true));
        root.addView(cbBunyi);
        labelKecil(t("Dicentang: bunyi diputar saat build di perangkat selesai, berhasil atau gagal."));
        cbBunyi.setOnCheckedChangeListener(
                new android.widget.CompoundButton.OnCheckedChangeListener() {
                    @Override
                    public void onCheckedChanged(
                            android.widget.CompoundButton buttonView, boolean isChecked) {
                        simpan(KUNCI_BUNYI_BUILD, isChecked);
                        toast(isChecked ? TeksUI.t("Bunyi build diaktifkan")
                                : TeksUI.t("Bunyi build dimatikan"));
                    }
                });
    }

    // ------------------------------------------------------------- bagian 8

    private void bagianCadangan() {
        judul(t("Cadangan Otomatis"));
        nilaiCadangan = label(t("Cadangan saat ini:") + " " + labelCadangan(
                pref.getString(KUNCI_CADANGAN, "mati")));
        labelKecil(t("Cadangan otomatis dijadwalkan harian atau mingguan sekitar pukul 02.00. Hasilnya berupa ZIP semua proyek di Download/cadangan-kausar, disimpan paling banyak 7 berkas. Android dapat menunda alarm untuk hemat baterai, jadi waktunya tidak tepat persis."));
        labelKecil(teksCadanganTerakhir());
        button(t("Ubah Cadangan Otomatis"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                final String[] nilai = {"mati", "harian", "mingguan"};
                final String[] opsi = {TeksUI.t("Mati"), TeksUI.t("Harian"), TeksUI.t("Mingguan")};
                pilihNilai(t("Cadangan Otomatis"), opsi,
                        indeks(nilai, pref.getString(KUNCI_CADANGAN, "mati"), 0),
                        new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                simpan(KUNCI_CADANGAN, nilai[which]);
                                long waktu = PenjadwalCadangan.pasang(
                                        PengaturanActivity.this);
                                muatUlangNilai();
                                String pesan;
                                if ("mati".equals(nilai[which])) {
                                    pesan = t("Cadangan otomatis dimatikan, jadwal dibatalkan.");
                                } else if (waktu > 0L) {
                                    pesan = TeksUI.t("Cadangan otomatis tersimpan: ")
                                            + opsi[which] + ". "
                                            + t("Jadwal cadangan berikutnya: ")
                                            + formatWaktu(waktu);
                                } else {
                                    pesan = TeksUI.t("Cadangan otomatis tersimpan: ")
                                            + opsi[which] + ". "
                                            + t("Jadwal belum bisa dipasang di perangkat ini.");
                                }
                                toast(pesan);
                                announce(pesan);
                                dialog.dismiss();
                            }
                        });
            }
        });
    }

    /** Teks cadangan otomatis terakhir yang tercatat (atau belum ada). */
    private String teksCadanganTerakhir() {
        long waktu = 0L;
        boolean berhasil = false;
        String jalur = "";
        String pesan = "";
        try {
            waktu = pref.getLong(PenjadwalCadangan.KUNCI_TERAKHIR_WAKTU, 0L);
            berhasil = pref.getBoolean(
                    PenjadwalCadangan.KUNCI_TERAKHIR_BERHASIL, false);
            jalur = pref.getString(PenjadwalCadangan.KUNCI_TERAKHIR_JALUR, "");
            pesan = pref.getString(PenjadwalCadangan.KUNCI_TERAKHIR_PESAN, "");
        } catch (Throwable ignored) {
        }
        if (waktu <= 0L) {
            return t("Belum ada cadangan otomatis yang tercatat.");
        }
        StringBuilder sb = new StringBuilder();
        sb.append(t("Cadangan terakhir: ")).append(formatWaktu(waktu))
                .append(TeksUI.t(", ")).append(berhasil ? t("berhasil") : t("gagal"));
        if (jalur != null && !jalur.isEmpty()) {
            sb.append(". ").append(jalur);
        } else if (pesan != null && !pesan.isEmpty()) {
            sb.append(". ").append(pesan);
        }
        return sb.toString();
    }

    private static String formatWaktu(long waktu) {
        return new java.text.SimpleDateFormat("yyyy-MM-dd HH:mm",
                java.util.Locale.US).format(new java.util.Date(waktu));
    }

    // ------------------------------------------------------------- bagian 9

    private void bagianPrivasi() {
        judul(t("Privasi dan Data"));
        labelKecil(t("Reset hanya menghapus pengaturan di layar ini. Hapus data ")
                + t("juga menghapus token GitHub, kunci API, data analitik, ")
                + t("data pembaruan, kunci ADB, dan riwayat Terminal. ")
                + t("Proyek di folder Download TIDAK ikut dihapus."));
        button(t("Reset Pengaturan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(PengaturanActivity.this)
                        .setTitle(t("Reset Pengaturan"))
                        .setMessage(t("Semua pengaturan di layar ini kembali ke bawaan. Lanjutkan?"))
                        .setPositiveButton(t("Reset"), new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                pref.edit().clear().apply();
                                PenjadwalCadangan.batalkan(
                                        PengaturanActivity.this);
                                if (eTarget != null) eTarget.setText("33");
                                muatUlangNilai();
                                toast(t("Pengaturan sudah direset"));
                                announce(t("Pengaturan sudah direset") + ".");
                            }
                        })
                        .setNegativeButton(t("Batal"), null)
                        .show();
            }
        });
        button(t("Hapus Data Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                new AlertDialog.Builder(PengaturanActivity.this)
                        .setTitle(t("Hapus Data Aplikasi"))
                        .setMessage(t("Pengaturan, token GitHub, kunci API, data analitik, data pembaruan, kunci ADB, dan riwayat Terminal akan dihapus. Proyek di folder Download tidak ikut dihapus. Lanjutkan?"))
                        .setPositiveButton(t("Hapus"), new DialogInterface.OnClickListener() {
                            @Override
                            public void onClick(DialogInterface dialog, int which) {
                                hapusData();
                            }
                        })
                        .setNegativeButton(t("Batal"), null)
                        .show();
            }
        });
    }

    /** Hapus berkas atau folder beserta isinya (data privat saja). */
    private static void hapusBerkas(File f) {
        try {
            if (f == null || !f.exists()) return;
            if (f.isDirectory()) {
                File[] isi = f.listFiles();
                if (isi != null) {
                    for (int i = 0; i < isi.length; i++) hapusBerkas(isi[i]);
                }
            }
            f.delete();
        } catch (Throwable ignored) {
        }
    }

    private void hapusData() {
        try {
            pref.edit().clear().apply();
            PenjadwalCadangan.batalkan(this);
            // Data privat lain (audit 1.1): kunci API, analitik,
            // pembaruan, Mode Anak, favorit Terminal, Mode Suara.
            String[] namaPref = {"mode_suara", "kunci_api",
                    AnalitikAplikasi.PREFS, "update_otomatis",
                    ModeAnak.NAMA_PREF, PerintahFavorit.PREFS};
            for (int i = 0; i < namaPref.length; i++) {
                try {
                    getSharedPreferences(namaPref[i], MODE_PRIVATE)
                            .edit().clear().apply();
                } catch (Throwable ignored) {
                }
            }
            // Berkas privat: token GitHub, kunci ADB, riwayat Terminal,
            // rekaman aksi, log crash, riwayat build. Proyek di
            // Download/project dan lingkungan Terminal (usr) TIDAK
            // disentuh.
            hapusBerkas(new File(getFilesDir(), "github.cfg"));
            hapusBerkas(new File(getFilesDir(), "adb"));
            hapusBerkas(new File(getFilesDir(), RiwayatTerminal.NAMA_RIWAYAT));
            hapusBerkas(new File(getFilesDir(), RiwayatTerminal.NAMA_FAVORIT));
            hapusBerkas(new File(getFilesDir(), PerekamAksi.NAMA_BERKAS));
            hapusBerkas(new File(getFilesDir(), "crash"));
            hapusBerkas(new File(getFilesDir(), RiwayatBuild.NAMA_GITHUB));
            hapusBerkas(new File(getFilesDir(), RiwayatBuild.NAMA_PERANGKAT));
        } catch (Throwable ignored) {
        }
        if (eTarget != null) eTarget.setText("33");
        muatUlangNilai();
        toast(TeksUI.t("Data aplikasi sudah dihapus (proyek tidak ikut dihapus)"));
        announce(t("Data aplikasi sudah dihapus."));
    }
}
