package com.androlua;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Environment;
import android.provider.Settings;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.accessibility.AccessibilityNodeInfo;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;

/**
 * Layar home Kautsar Builder dalam Java murni (Tahap 2A fondasi port Java).
 *
 * Activity ini adalah LAUNCHER aplikasi. Back di home keluar dari aplikasi
 * (finishAffinity). Semua fitur di bawah ini Java murni.
 *
 * Menampilkan persis seperti showHome(): judul aplikasi,
 * pemberitahuan izin di atas bila belum ada akses penyimpanan (dengan tombol
 * "Berikan Izin Penyimpanan"), lalu tombol Buat Project, Kelola Project,
 * Buat Keystore, Pembuat Ikon (Tahap 3A), Mode Suara,
 * Penerjemah Kode (Tahap 3H), Terminal, Tentang Alat.
 *
 * Delegasi: tombol Terminal langsung membuka TerminalActivity (Java murni),
 * tombol Buat Project membuka CreateProjectActivity (Java murni, Tahap 2B),
 * tombol Kelola Project membuka ProjectsActivity (Java murni, Tahap 2C),
 * tombol Buat Keystore membuka KeystoreActivity (Java murni, Tahap 2E),
 * tombol Tentang Alat membuka AboutActivity (Java murni, Tahap 2E).
 * tombol Pembuat Ikon membuka IconMakerActivity (Java murni, Tahap 3A).
 * tombol Bangun dengan Suara membuka VoiceActivity (Java murni, Tahap 3D),
 * tombol AI Pembuat Aplikasi membuka AiActivity (Java murni, Tahap 3D),
 * tombol Pasar Proyek membuka MarketActivity (Java murni, Tahap 3D),
 * tombol Kolaborasi membuka KolaborasiActivity (Java murni, Tahap 3D).
 * tombol Penerjemah Aplikasi membuka TerjemahActivity (Java murni, Tahap 3E),
 * tombol Pembuat Game membuka GameActivity (Java murni, Tahap 3E),
 * tombol Periksa Kode membuka PeriksaActivity (Java murni, Tahap 3E),
 * tombol Belajar membuka BelajarActivity (Java murni, Tahap 3E).
 * tombol Sinkronisasi Cloud membuka CloudActivity (Java murni, Tahap 3F),
 * tombol Pembuat Backend membuka BackendActivity (Java murni, Tahap 3F),
 * tombol Desainer Tema membuka TemaActivity (Java murni, Tahap 3F),
 * tombol Pembuat Animasi membuka AnimasiActivity (Java murni, Tahap 3F),
 * tombol Perekam Aksi membuka PerekamAksiActivity (Java murni, Tahap 3F).
 * tombol Keamanan Otomatis membuka KeamananActivity (Java murni, Tahap 3G),
 * tombol AI Offline membuka AiOfflineActivity (Java murni, Tahap 3G),
 * tombol Widget & Wallpaper membuka WidgetActivity (Java murni, Tahap 3G),
 * tombol Media Sosial membuka MediaSosialActivity (Java murni, Tahap 3G),
 * tombol Aplikasi dari Gambar membuka DariGambarActivity (Java murni, Tahap 3G).
 * tombol Mode Suara membuka ModeSuaraActivity (Java murni, Tahap 3H),
 * tombol Penerjemah Kode membuka PenerjemahKodeActivity (Java murni, Tahap 3H).
 * tombol Git di Dalam Aplikasi membuka GitActivity (Java murni, Tahap 3I),
 * tombol Pembuat Iklan membuka IklanActivity (Java murni, Tahap 3I),
 * tombol Mode Anak membuka ModeAnakActivity (Java murni, Tahap 3I),
 * tombol Wear OS & TV membuka WearTvActivity (Java murni, Tahap 3I),
 * tombol Peta Proyek membuka PetaActivity (Java murni, Tahap 3I),
 * tombol Kalkulator Ukuran APK membuka UkuranApkActivity (Java murni, Tahap 3I),
 * tombol Pembuat Video Demo membuka VideoDemoActivity (Java murni, Tahap 3I).
 *
 * Menu Opsi lainnya HANYA berisi Muat ulang (perintah Master
 * 2026-12-31). Pengaturan tidak diulang di sini karena sudah ada
 * tab Pengaturan di bawah.
 *
 * Izin penyimpanan diimplementasi murni di Java, mengikuti
 * hasAccess() / pesanIzinPenyimpanan() / requestAccess().
 * Proyek Lua lama disembunyikan dari daftar.
 */
public class JavaHomeActivity extends Activity {
    private static final String APP_NAME = "Kausar APK Builder Plus";
    /** Folder proyek aktif (Pengaturan > Folder Proyek; bawaan Download/project). */
    private String rootProyek() {
        return FolderProyek.jalur(this);
    }
    private static final int MINTA_IZIN = 1;
    private static final String[] NAMA_TAB = {
            "Beranda", "Pengaturan", "Tema Aplikasi"
    };

    private TextView noticeLabel;
    private Button noticeButton;
    private LinearLayout isiTab;
    private LinearLayout halamanBeranda;
    private LinearLayout daftarProyekBeranda;
    private final Button[] tombolTab = new Button[NAMA_TAB.length];
    private android.widget.TabWidget barisTab;
    private int tabAktif = 0;
    // Gestur geser horizontal untuk pindah tab (permintaan Master
    // 2026-12-26: geser dua jari di Lite tidak pindah halaman; Plus
    // ditambah gestur yang sama). Satu jari maupun dua jari yang
    // diteruskan TalkBack ke aplikasi sama-sama ditangani.
    private float geserMulaiX;
    private float geserMulaiY;
    private float geserAkhirX;
    private float geserAkhirY;
    private long geserMulaiWaktu;
    private boolean geserBerlangsung;
    private int geserJariMaks;
    /** Kode bahasa efektif layar ini (Tahap tampilan A, 2026-11-23). */
    private String kodeBahasa = "id";

    /** Teks antarmuka dalam bahasa efektif (TeksUI, fallback Indonesia). */
    private String t(String kunci) {
        return TeksUI.teks(kodeBahasa, kunci);
    }

    /** Nama tab dalam bahasa efektif. */
    private String namaTab(int tab) {
        return t(NAMA_TAB[tab]);
    }

    /** Nama versi terpasang dari PackageManager (ikut naik tiap rilis). */
    private String namaVersi() {
        try {
            String v = getPackageManager()
                    .getPackageInfo(getPackageName(), 0).versionName;
            if (v != null && !v.isEmpty()) return v;
        } catch (Throwable ignored) {
        }
        return "";
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        AutoUjiEmulator.mulaiBilaEmulator(this);
        // Cadangan otomatis ditunda sesudah layar pertama (akhir
        // onCreate). Cloud tidak diubah sama sekali atas perintah
        // Master; blok cloud di bawah tetap seperti semula.
        try {
            if (SinkronOtomatisAndroid.aktif(this)) {
                SinkronOtomatisAndroid.jadwalkanBerkala(this);
                SinkronOtomatisAndroid.jalankanDiLatar(this,
                        SinkronOtomatisAndroid.JEDA_BUKA_MS, null);
            }
        } catch (Throwable ignored) {
        }
        // Terapkan tema aplikasi yang tersimpan (reorganisasi pengaturan 2026-11-17).
        PaletStudio.terapkanTema(PengaturanActivity.temaAplikasi(this));
        setTitle(APP_NAME);
        // Tahap tampilan A (2026-11-23): 46 teks menu utama mengikuti
        // bahasa efektif aplikasi (pilihan pengguna -> sistem -> id).
        kodeBahasa = Bahasa.kodeEfektif(
                PengaturanActivity.baca(this).getString(
                        PengaturanActivity.KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage());
        TeksUI.kodeAktif = kodeBahasa;

        if (savedInstanceState != null) {
            tabAktif = savedInstanceState.getInt("tab_aktif", 0);
            if (tabAktif < 0 || tabAktif >= NAMA_TAB.length) tabAktif = 0;
        }

        LinearLayout shell = newRoot();
        setContentView(shell);
        heading(shell, APP_NAME, 22);
        label(shell, TeksUI.teksArg(kodeBahasa, TeksUI.t("Versi {N}"), namaVersi()), true);
        label(shell, TeksUI.t("Developer by Alkausar"), true);

        // Isi tab mengambil sisa ruang; baris tab ditaruh DI BAWAH isi
        // (permintaan Master 2026-12-26: multi-halaman memakai tab bawah,
        // bukan posisi halaman di atas).
        ScrollView sv = new ScrollView(this);
        isiTab = new LinearLayout(this);
        isiTab.setOrientation(LinearLayout.VERTICAL);
        sv.addView(isiTab);
        shell.addView(sv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f));

        // Tab bawah sungguhan: wadah TabWidget + semantik koleksi tab
        // untuk TalkBack (role tab, posisi, status terpilih), bukan
        // deretan tombol biasa. Ikon + label pendek, target 64dp.
        barisTab = new android.widget.TabWidget(this);
        barisTab.setOrientation(LinearLayout.HORIZONTAL);
        barisTab.setAccessibilityDelegate(new View.AccessibilityDelegate() {
            @Override public void onInitializeAccessibilityNodeInfo(View host,
                    AccessibilityNodeInfo info) {
                super.onInitializeAccessibilityNodeInfo(host, info);
                info.setCollectionInfo(AccessibilityNodeInfo.CollectionInfo.obtain(
                        1, NAMA_TAB.length, false,
                        AccessibilityNodeInfo.CollectionInfo.SELECTION_MODE_SINGLE));
            }
        });
        LinearLayout.LayoutParams lpBarisTab = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBarisTab.topMargin = dp(8);
        shell.addView(barisTab, lpBarisTab);
        for (int i = 0; i < NAMA_TAB.length; i++) {
            final int tab = i;
            Button b = new Button(this);
            b.setText(namaTab(i));
            b.setContentDescription(t("Tab") + " " + namaTab(i));
            int[] ikonTab = {android.R.drawable.ic_menu_myplaces,
                    android.R.drawable.ic_menu_preferences,
                    android.R.drawable.ic_menu_gallery};
            Drawable ikon = getResources().getDrawable(ikonTab[i]);
            int ukuranIkon = dp(24);
            ikon.setBounds(0, 0, ukuranIkon, ukuranIkon);
            b.setCompoundDrawables(null, ikon, null, null);
            b.setCompoundDrawablePadding(dp(2));
            final int posisiTab = i;
            b.setAccessibilityDelegate(new View.AccessibilityDelegate() {
                @Override public void onInitializeAccessibilityNodeInfo(View host,
                        AccessibilityNodeInfo info) {
                    super.onInitializeAccessibilityNodeInfo(host, info);
                    // Tab sungguhan, BUKAN kotak centang: kelas dasar
                    // tetap Button (yang bisa diklik), peran dibaca
                    // "Tab", status hanya selected. checkable/checked
                    // WAJIB false supaya TalkBack tidak pernah berkata
                    // checkbox/tercentang pada tab ini.
                    info.setClassName(Button.class.getName());
                    info.setCollectionItemInfo(
                            AccessibilityNodeInfo.CollectionItemInfo.obtain(
                                    0, 1, posisiTab, 1, false, host.isSelected()));
                    info.setSelected(host.isSelected());
                    info.setCheckable(false);
                    info.setChecked(false);
                    try {
                        info.getExtras().putCharSequence(
                                "AccessibilityNodeInfo.roleDescription", t("Tab"));
                    } catch (Throwable ignored) {
                    }
                }
            });
            b.setMinHeight(dp(64));
            b.setMinWidth(dp(48));
            GayaStudio.tombol(b);
            // Padding tombol umum terlalu besar untuk ikon+label tab;
            // kecilkan sesudah gaya umum supaya label dua baris muat.
            b.setPadding(dp(4), dp(4), dp(4), dp(4));
            b.setTextSize(14f);
            b.setMaxLines(2);
            b.setOnClickListener(new View.OnClickListener() {
                @Override
                public void onClick(View v) {
                    tampilkanTab(tab);
                }
            });
            LinearLayout.LayoutParams lpTab = new LinearLayout.LayoutParams(
                    0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            if (i > 0) lpTab.leftMargin = dp(4);
            if (i < NAMA_TAB.length - 1) lpTab.rightMargin = dp(4);
            barisTab.addView(b, lpTab);
            tombolTab[i] = b;
        }

        LinearLayout r = newRoot();
        halamanBeranda = r;
        heading(r, t("Beranda"), 20);
        label(r, TeksUI.t("Daftar proyek dan semua fitur pembuat aplikasi ada di halaman ini."), true);

        noticeLabel = label(r, t("Aplikasi perlu ") + pesanIzinPenyimpanan()
                + t(" untuk menyimpan project di folder proyek aktif (bawaan Download/project)."), false);
        noticeButton = button(r, t("Berikan Izin Penyimpanan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                requestAccess();
            }
        });

        heading(r, TeksUI.t("Daftar Proyek"), 16);
        label(r, TeksUI.t("Ketuk nama proyek untuk membuka editor. Tahan lama untuk Ekspor, Cadangkan, Ubah arsitektur proyek, atau Bangun di terminal."), true);
        daftarProyekBeranda = new LinearLayout(this);
        daftarProyekBeranda.setOrientation(LinearLayout.VERTICAL);
        r.addView(daftarProyekBeranda, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        button(r, TeksUI.t("Muat Ulang Daftar Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                perbaruiIzin();
                muatDaftarProyekBeranda();
                announce(TeksUI.t("Daftar proyek dimuat ulang."));
            }
        });
        button(r, t("Buat Project"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaBuatProyek();
            }
        });
        button(r, t("Buat Keystore"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKeystore();
            }
        });
        // Tahap 3J: kelompok visual menu utama (urutan tombol tidak berubah).
        heading(r, t("Fitur Pembuat"), 16);
        button(r, t("Pembuat Ikon"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPembuatIkon();
            }
        });
        button(r, t("Bangun dengan Suara"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaSuara();
            }
        });
        button(r, t("AI Pembuat Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAi();
            }
        });
        button(r, t("Pasar Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPasar();
            }
        });
        button(r, t("Kolaborasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKolaborasi();
            }
        });
        button(r, t("Penerjemah Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPenerjemah();
            }
        });
        button(r, t("Pembuat Game"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaGame();
            }
        });
        button(r, t("Periksa Kode"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPeriksaKode();
            }
        });
        button(r, t("Belajar"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaBelajar();
            }
        });
        // Tahap 3J: kelompok visual menu utama (urutan tombol tidak berubah).
        heading(r, TeksUI.t("Cloud dan Lainnya"), 16);
        button(r, t("Sinkronisasi Cloud"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaCloud();
            }
        });
        button(r, t("Pembuat Backend"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaBackend();
            }
        });
        button(r, t("Pembuat Animasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAnimasi();
            }
        });
        button(r, t("Perekam Aksi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPerekamAksi();
            }
        });
        button(r, t("Keamanan Otomatis"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKeamanan();
            }
        });
        button(r, t("AI Offline"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAiOffline();
            }
        });
        button(r, t("Widget & Wallpaper"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaWidget();
            }
        });
        button(r, t("Media Sosial"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaMediaSosial();
            }
        });
        button(r, t("Aplikasi dari Gambar"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaDariGambar();
            }
        });
        // Tahap 3J: kelompok visual menu utama (urutan tombol tidak berubah).
        heading(r, t("Suara, Kode & Fitur Baru"), 16);
        button(r, t("Mode Suara"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaModeSuara();
            }
        });
        button(r, t("Penerjemah Kode"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPenerjemahKode();
            }
        });
        button(r, t("Git di Dalam Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaGit();
            }
        });
        button(r, t("Pembuat Iklan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaIklan();
            }
        });
        button(r, t("Mode Anak"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaModeAnak();
            }
        });
        button(r, t("Wear OS & TV"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaWearTv();
            }
        });
        button(r, t("Peta Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPeta();
            }
        });
        button(r, t("Kalkulator Ukuran APK"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaUkuranApk();
            }
        });
        button(r, t("Penganalisis APK"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAnalisisApk();
            }
        });
        button(r, t("Pratinjau Ukuran Layar"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPratinjauUkuran();
            }
        });
        button(r, t("Pengelola Sumber Daya"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaSumberDaya();
            }
        });
        button(r, t("Pemantau Kinerja Ringan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKinerja();
            }
        });
        button(r, t("Pembuat Video Demo"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaVideoDemo();
            }
        });
        // Fitur baru Gemini (2026-11-24): audit, autopsi, transpiler,
        // server mikro, keamanan, robot uji, perjalanan waktu, pabrik modul.
        button(r, t("Audit Aksesibilitas"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAuditAkses();
            }
        });
        button(r, t("Autopsi Crash"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAutopsiCrash();
            }
        });
        button(r, t("Transpiler Lintas-Paradigma"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaTranspiler();
            }
        });
        button(r, t("Server Mikro Lokal"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaServerMikro();
            }
        });
        button(r, t("Auditor Keamanan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAuditKeamanan();
            }
        });
        button(r, t("Robot Penguji Antarmuka"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaRobotUji();
            }
        });
        button(r, t("Perjalanan Waktu Kode"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaRiwayatKode();
            }
        });
        button(r, t("Pabrik Modul"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPabrikModul();
            }
        });
        // Fitur baru Gemini (2026-11-27, fase 1 dari 15): perisai
        // polimorfik, rantai kepercayaan, arsitek tata letak,
        // studio desain, refactoring semantik.
        button(r, t("Perisai Polimorfik dan Brankas Aset"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPerisaiPolimorfik();
            }
        });
        button(r, t("Rantai Kepercayaan dan Penjaga Lingkungan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaRantaiKepercayaan();
            }
        });
        button(r, t("Arsitek Tata Letak Pohon Teks"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaArsitekTataLetak();
            }
        });
        button(r, t("Studio Sistem Desain"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaStudioDesain();
            }
        });
        button(r, t("Refactoring Semantik dan Navigasi AST"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaRefaktorSemantik();
            }
        });
        // Fitur baru Gemini (2026-11-27, fase 2 dari 15): debugger
        // langkah, manajer dependensi, inspektur basis data,
        // pabrik uji dan fuzzing, simulator kondisi ekstrem.
        button(r, t("Debugger Langkah dan Inspektur Memori"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaDebuggerLangkah();
            }
        });
        button(r, t("Manajer Dependensi Luring"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaManajerDependensi();
            }
        });
        button(r, t("Inspektur Basis Data dan Penyimpanan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaInspekturBasisData();
            }
        });
        button(r, t("Pabrik Pengujian Unit dan Fuzzing"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPabrikUji();
            }
        });
        button(r, t("Simulator Kondisi Ekstrem dan Kebocoran Memori"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaSimulatorEkstrem();
            }
        });
        // Fitur baru Gemini (2026-11-27, fase 3 dari 15): arsitek cetak
        // biru, narator logika, pabrik AAB, mesin OTA, studio tinjauan.
        button(r, t("Arsitek Cetak Biru Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaArsitekCetakBiru();
            }
        });
        button(r, t("Narator Alur Logika Kode"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaNaratorLogika();
            }
        });
        button(r, t("Pabrik App Bundle dan Kesiapan Play Store"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPabrikAAB();
            }
        });
        button(r, t("Mesin Pembaruan OTA dan Rilis Bertahap"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaMesinOTA();
            }
        });
        button(r, t("Studio Tinjauan Kode Tim"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaStudioTinjauan();
            }
        });
        // Penyelesaian 5.8 (butir 16, W10): ubah arsitektur 64/32 bit
        // proyek yang sudah ada (layar ArsitekturProyekActivity dari W8).
        button(r, t("Ubah Arsitektur Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaArsitekturProyek();
            }
        });
        // Tahap 3J: kelompok visual menu utama (urutan tombol tidak berubah).
        heading(r, t("Alat"), 16);
        button(r, t("Terminal"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaTerminal();
            }
        });
        button(r, t("Tentang Alat"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaTentang();
            }
        });
        // Analitik + App Quality Insights.
        button(r, t("Analitik & Kualitas"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaAnalitik();
            }
        });

        perbaruiIzin();
        muatDaftarProyekBeranda();
        tampilkanTab(tabAktif);
        announce(APP_NAME + TeksUI.t(", ") + TeksUI.teksArg(kodeBahasa, TeksUI.t("Versi {N}"), namaVersi())
                + TeksUI.t(", ") + t("Tab") + " " + namaTab(tabAktif));
        // Pekerjaan sesudah layar pertama: analitik, log crash,
        // periksa pembaruan, jadwal cadangan/cloud. Semua ditunda
        // sampai Beranda/tab sudah tampil.
        final android.os.Handler penunda = new android.os.Handler(
                android.os.Looper.getMainLooper());
        penunda.postDelayed(new Runnable() {
            @Override
            public void run() {
                if (isFinishing()) return;
                try {
                    PenjadwalCadangan.pasang(JavaHomeActivity.this);
                } catch (Throwable ignored) {
                }
                AnalitikActivity.catatLayar(JavaHomeActivity.this, t("Layar Utama"));
                tampilkanLogCrashTerakhir();
                try {
                    com.androlua.update.PembantuPembaruan.periksaDanTampilkan(
                            JavaHomeActivity.this);
                } catch (Throwable ignored) {
                }
                tampilkanToastDeveloperSekali();
            }
        }, 400);
    }

    private void tampilkanToastDeveloperSekali() {
        try {
            SharedPreferences pref = getSharedPreferences(PengaturanActivity.NAMA_PREF, MODE_PRIVATE);
            if (pref.getBoolean("toast_developer_ditampilkan", false)) return;
            pref.edit().putBoolean("toast_developer_ditampilkan", true).apply();
            Toast.makeText(this, TeksUI.t("developer by Al Kautsar"), Toast.LENGTH_LONG).show();
        } catch (Throwable ignored) {
        }
    }

    @Override
    protected void onSaveInstanceState(Bundle outState) {
        super.onSaveInstanceState(outState);
        outState.putInt("tab_aktif", tabAktif);
    }

    /** Tampilkan satu dari tiga tab utama Plus: Beranda, Pengaturan, Tema Aplikasi. */
    private void tampilkanTab(int tab) {
        if (tab < 0 || tab >= NAMA_TAB.length) tab = 0;
        tabAktif = tab;
        if (isiTab == null) return;
        isiTab.removeAllViews();
        if (tab == 0) {
            if (halamanBeranda != null) isiTab.addView(halamanBeranda);
            muatDaftarProyekBeranda();
        } else if (tab == 1) {
            isiTab.addView(bangunHalamanPengaturan());
        } else {
            isiTab.addView(bangunHalamanTemaAplikasi());
        }
        if (barisTab != null) {
            try {
                barisTab.setCurrentTab(tab);
            } catch (Throwable ignored) {
            }
        }
        for (int i = 0; i < tombolTab.length; i++) {
            if (tombolTab[i] == null) continue;
            boolean aktif = i == tab;
            tombolTab[i].setSelected(aktif);
            tombolTab[i].setTypeface(null, aktif ? Typeface.BOLD : Typeface.NORMAL);
            tombolTab[i].setAlpha(aktif ? 1f : 0.85f);
            // Status terpilih disampaikan lewat node selected + peran
            // Tab, bukan teks ", sedang dipilih" dan bukan checked.
            tombolTab[i].setContentDescription(namaTab(i));
        }
        setTitle(APP_NAME + " - " + namaTab(tab));
        announce(t("Tab") + " " + namaTab(tab));
    }

    /** Pindahkan fokus masukan dan fokus aksesibilitas ke tab tujuan. */
    private void fokusTab(int tab) {
        if (tab < 0 || tab >= tombolTab.length || tombolTab[tab] == null) return;
        tombolTab[tab].requestFocus();
        try {
            tombolTab[tab].performAccessibilityAction(
                    AccessibilityNodeInfo.ACTION_ACCESSIBILITY_FOCUS, null);
        } catch (Throwable ignored) {
        }
    }

    /** Isi tab Pengaturan: semua kategori dan layar pengaturan lama. */
    private LinearLayout bangunHalamanPengaturan() {
        LinearLayout r = newRoot();
        heading(r, t("Pengaturan"), 20);
        label(r, TeksUI.t("Pengaturan aplikasi, AI, kunci API, bahasa, dan pembaruan."), true);

        button(r, TeksUI.t("Semua Pengaturan"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPengaturan();
            }
        });
        button(r, TeksUI.t("Pengaturan AI"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPengaturanAi();
            }
        });
        button(r, TeksUI.t("Kelola Kunci API"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKelolaKunciApi();
            }
        });
        button(r, TeksUI.t("Konektor"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKonektor();
            }
        });
        tambahTombolKategoriPengaturan(r, TeksUI.t("Pengaturan GitHub"), "github");
        tambahTombolKategoriPengaturan(r, TeksUI.t("Pengaturan Bangun APK Perangkat"), "bangun");
        tambahTombolKategoriPengaturan(r, TeksUI.t("Tanda Tangan"), "tandatangan");
        tambahTombolKategoriPengaturan(r, t("Folder Proyek"), "folder");
        tambahTombolKategoriPengaturan(r, TeksUI.t("Bahasa dan Suara"), "bahasa");
        button(r, TeksUI.t("Pilih Bahasa Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaBahasaAplikasi();
            }
        });
        tambahTombolKategoriPengaturan(r, TeksUI.t("Ukuran Teks dan Tampilan"), "font");
        tambahTombolKategoriPengaturan(r, TeksUI.t("Build"), "build");
        tambahTombolKategoriPengaturan(r, TeksUI.t("Notifikasi"), "notifikasi");
        tambahTombolKategoriPengaturan(r, t("Cadangan Otomatis"), "cadangan");
        tambahTombolKategoriPengaturan(r, TeksUI.t("Privasi dan Data"), "privasi");
        button(r, TeksUI.t("Pembaruan Aplikasi"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaPembaruanAplikasi();
            }
        });
        return r;
    }

    private void tambahTombolKategoriPengaturan(LinearLayout parent, String teks,
            final String kategori) {
        button(parent, teks, new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaKategoriPengaturan(kategori);
            }
        });
    }

    private void bukaKategoriPengaturan(String kategori) {
        try {
            Intent it = new Intent(this, PengaturanActivity.class);
            it.putExtra(PengaturanActivity.EXTRA_KATEGORI, kategori);
            startActivity(it);
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka pengaturan: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void bukaKelolaKunciApi() {
        try {
            startActivity(new Intent(this, KelolaKunciActivity.class));
            announce(TeksUI.t("Kelola Kunci API dibuka."));
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka Kelola Kunci API: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void bukaBahasaAplikasi() {
        try {
            startActivity(new Intent(this, BahasaActivity.class));
            announce(TeksUI.t("Pilih Bahasa Aplikasi dibuka."));
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka pemilih bahasa: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void bukaPembaruanAplikasi() {
        try {
            startActivity(new Intent(this, com.androlua.update.MainActivity.class));
            announce(TeksUI.t("Pembaruan Aplikasi dibuka."));
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka pembaruan: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    /** Isi tab Tema Aplikasi: aksen aplikasi lama plus desainer tema proyek. */
    private LinearLayout bangunHalamanTemaAplikasi() {
        LinearLayout r = newRoot();
        heading(r, t("Tema Aplikasi"), 20);
        String temaKini = PengaturanActivity.temaAplikasi(this);
        label(r, TeksUI.t("Tema saat ini: ") + PaletStudio.namaTema(temaKini), false);
        label(r, TeksUI.t("Pilih warna aksen aplikasi. Pilihan langsung tersimpan dan dipakai."), true);
        for (int i = 0; i < PaletStudio.SEMUA_TEMA.length; i++) {
            final PaletStudio.TemaAksen tema = PaletStudio.SEMUA_TEMA[i];
            boolean aktif = tema.id.equals(temaKini);
            Button b = button(r, TeksUI.t("Tema ") + TeksUI.t(tema.nama) + (aktif ? TeksUI.t(", sedang dipakai") : ""),
                    new View.OnClickListener() {
                        @Override
                        public void onClick(View v) {
                            pilihTemaAplikasi(tema.id);
                        }
                    });
            b.setSelected(aktif);
            b.setContentDescription(TeksUI.t("Tema ") + TeksUI.t(tema.nama)
                    + (aktif ? TeksUI.t(", sedang dipakai") : ""));
        }
        heading(r, TeksUI.t("Tema Proyek"), 16);
        label(r, TeksUI.t("Atur tema aplikasi hasil buatan pengguna."), true);
        button(r, TeksUI.t("Desainer Tema Proyek"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaTema();
            }
        });
        button(r, TeksUI.t("Studio Sistem Desain"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                bukaStudioDesain();
            }
        });
        return r;
    }

    private void pilihTemaAplikasi(String idTema) {
        try {
            PengaturanActivity.baca(this).edit()
                    .putString(PengaturanActivity.KUNCI_TEMA, idTema)
                    .apply();
            PaletStudio.terapkanTema(idTema);
            Toast.makeText(this, TeksUI.t("Tema tersimpan: ") + PaletStudio.namaTema(idTema),
                    Toast.LENGTH_SHORT).show();
            announce(TeksUI.t("Tema tersimpan: ") + PaletStudio.namaTema(idTema));
            recreate();
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal menyimpan tema: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    /** Daftar proyek langsung di Beranda, memakai pembaca proyek lama. */
    private int generasiDaftarProyek = 0;

    private void muatDaftarProyekBeranda() {
        if (daftarProyekBeranda == null) return;
        // Pindai folder proyek di latar: layar pertama (Beranda + tab)
        // tidak menunggu IO penyimpanan di thread utama.
        final int generasi = ++generasiDaftarProyek;
        final String root = rootProyek();
        new Thread(new Runnable() {
            @Override
            public void run() {
                String hasil = "";
                String galat = null;
                try {
                    hasil = InfoProyek.daftar(new File(root));
                } catch (Throwable e) {
                    galat = String.valueOf(e.getMessage());
                }
                final String hasilAkhir = hasil;
                final String galatAkhir = galat;
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (generasi != generasiDaftarProyek
                                || daftarProyekBeranda == null || isFinishing()) return;
                        tampilkanDaftarProyekBeranda(hasilAkhir, galatAkhir);
                    }
                });
            }
        }, "daftar-proyek").start();
    }

    private void tampilkanDaftarProyekBeranda(String hasil, String galat) {
        daftarProyekBeranda.removeAllViews();
        if (galat != null) {
            label(daftarProyekBeranda,
                    TeksUI.t("Gagal memuat daftar proyek: ") + galat, true);
            return;
        }
        int jumlah = 0;
        if (hasil != null && !hasil.isEmpty()) {
            for (String baris : hasil.split("\n")) {
                if (baris == null || baris.isEmpty()) continue;
                String[] p = baris.split("\\|", -1);
                final String nama = p.length > 0 ? p[0] : "";
                if (nama.isEmpty()) continue;
                String paket = p.length > 1 ? p[1] : "?";
                String versi = p.length > 2 ? p[2] : "?";
                String tipe = p.length > 3 && !p[3].isEmpty() ? p[3] : "java";
                String teks = TeksUI.t("Proyek ") + nama + "\n" + paket + TeksUI.t(" - versi ") + versi
                        + " - " + labelTipeProyek(tipe);
                Button b = button(daftarProyekBeranda, teks, new View.OnClickListener() {
                    @Override
                    public void onClick(View v) {
                        bukaEditorProyekBeranda(nama);
                    }
                });
                b.setContentDescription(TeksUI.t("Proyek ") + nama + TeksUI.t(", ") + labelTipeProyek(tipe)
                        + TeksUI.t(", versi ") + versi + TeksUI.t(". Ketuk untuk membuka editor.")
                        + TeksUI.t(". Tahan lama untuk menu proyek."));
                // Ketuk tahan proyek di Beranda TIDAK masuk pengelola
                // proyek lagi (perintah Master 2026-12-31): langsung
                // menu empat pilihan di layar ini.
                b.setOnLongClickListener(new View.OnLongClickListener() {
                    @Override
                    public boolean onLongClick(View v) {
                        tampilkanMenuProyekBeranda(nama);
                        return true;
                    }
                });
                jumlah++;
            }
        }
        if (jumlah == 0) {
            label(daftarProyekBeranda,
                    TeksUI.t("Belum ada proyek. Tekan Buat Project untuk membuat proyek baru."), true);
        }
    }

    private String labelTipeProyek(String tipe) {
        if ("html".equals(tipe)) return "HTML";
        if ("situs".equals(tipe)) return TeksUI.t("Situs Web");
        if ("java".equals(tipe)) return "Java";
        if ("kotlin".equals(tipe)) return "Kotlin";
        if ("compose".equals(tipe)) return "Compose";
        if ("python".equals(tipe)) return "Python";
        return tipe;
    }

    private void bukaEditorProyekBeranda(String nama) {
        try {
            Intent it = new Intent(this, EditorActivity.class);
            it.putExtra(EditorActivity.EXTRA_DIR, rootProyek() + "/" + nama);
            startActivity(it);
            PerekamAksi.catat(new File(getFilesDir(), PerekamAksi.NAMA_BERKAS),
                    "buka", nama, "");
            announce(TeksUI.t("Editor proyek ") + nama + TeksUI.t(" dibuka."));
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka editor: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    /**
     * Menu ketuk tahan proyek di Beranda: HANYA Ekspor, Cadangkan,
     * Ubah arsitektur proyek, Bangun di terminal (perintah Master
     * 2026-12-31). Fungsi tiga pertama sama dengan yang sudah ada di
     * ProjectsActivity; Bangun di terminal membuka TerminalActivity
     * di folder proyek dengan perintah bangun yang sudah diisi.
     */
    private void tampilkanMenuProyekBeranda(final String nama) {
        final String[] kunci = {
                "Ekspor", "Cadangkan", "Ubah arsitektur proyek", "Bangun di terminal"
        };
        String[] tampil = new String[kunci.length];
        for (int i = 0; i < kunci.length; i++) tampil[i] = TeksUI.t(kunci[i]);
        announce(TeksUI.t("Menu proyek ") + nama
                + TeksUI.t(". Pilihan: Ekspor, Cadangkan, Ubah arsitektur proyek, Bangun di terminal."));
        new AlertDialog.Builder(this)
                .setTitle(nama)
                .setItems(tampil, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        String dir = rootProyek() + "/" + nama;
                        // Berdasarkan indeks, bukan teks, supaya tetap
                        // berfungsi di semua bahasa.
                        if (which == 0) {
                            eksporProyekBeranda(dir);
                        } else if (which == 1) {
                            cadangkanProyekBeranda(nama);
                        } else if (which == 2) {
                            ubahArsitekturProyekBeranda(nama);
                        } else if (which == 3) {
                            bangunDiTerminalBeranda(dir);
                        }
                    }
                })
                .setNegativeButton(TeksUI.t("Batal"), null)
                .show();
    }

    private void eksporProyekBeranda(String dir) {
        try {
            EksporProyekJava.ekspor(this, new File(dir));
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal mengekspor: ") + e.getMessage(),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        PerekamAksi.catat(new File(getFilesDir(), PerekamAksi.NAMA_BERKAS),
                "ekspor", new File(dir).getName(), "");
    }

    private void cadangkanProyekBeranda(String nama) {
        File dirCadangan = new File(
                Environment.getExternalStorageDirectory().getPath() + "/Download/backup");
        File hasil = ArsipProyek.buatCadangan(
                new File(rootProyek() + "/" + nama), dirCadangan);
        if (hasil != null) {
            Toast.makeText(this, TeksUI.t("Cadangan tersimpan: ")
                    + hasil.getAbsolutePath(), Toast.LENGTH_SHORT).show();
            announce(TeksUI.t("Cadangan proyek ") + nama + TeksUI.t(" tersimpan di ")
                    + hasil.getAbsolutePath());
            PerekamAksi.catat(new File(getFilesDir(), PerekamAksi.NAMA_BERKAS),
                    "cadangkan", nama, "");
        } else {
            Toast.makeText(this,
                    TeksUI.t("Gagal membuat cadangan. Periksa izin penyimpanan."),
                    Toast.LENGTH_SHORT).show();
        }
    }

    private void ubahArsitekturProyekBeranda(String nama) {
        try {
            Intent it = new Intent(this, ArsitekturProyekActivity.class);
            it.putExtra(ArsitekturProyekActivity.EXTRA_PROYEK, nama);
            startActivity(it);
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka Ubah Arsitektur: ")
                    + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    private void bangunDiTerminalBeranda(String dir) {
        PerintahBangun.Hasil hb = PerintahBangun.untuk(new File(dir));
        try {
            Intent it = new Intent(this, TerminalActivity.class);
            it.putExtra(TerminalActivity.EXTRA_FOLDER, dir);
            it.putExtra(TerminalActivity.EXTRA_PERINTAH, hb.perintah);
            it.putExtra(TerminalActivity.EXTRA_JALANKAN, hb.adaGradle);
            startActivity(it);
            if (!hb.adaGradle) {
                Toast.makeText(this, hb.petunjuk, Toast.LENGTH_SHORT).show();
            }
        } catch (Throwable e) {
            Toast.makeText(this, TeksUI.t("Gagal membuka Terminal: ")
                    + e.getMessage(), Toast.LENGTH_SHORT).show();
        }
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Perbaikan 2026-11-24 (laporan al kautsar: ganti bahasa tidak
        // langsung terasa): bila bahasa efektif berubah sejak layar ini
        // dibangun (mis. dipilih dari Pengaturan), bangun ulang layar
        // supaya semua teks memakai bahasa baru.
        String bahasaBaru = Bahasa.kodeEfektif(
                PengaturanActivity.baca(this).getString(
                        PengaturanActivity.KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage());
        if (!bahasaBaru.equals(kodeBahasa)) {
            recreate();
            return;
        }
        // Pengguna mungkin baru memberi izin di Pengaturan lalu kembali ke sini:
        // perbarui pemberitahuan.
        perbaruiIzin();
        muatDaftarProyekBeranda();
        // Sama seperti onResume(): lanjutkan pemasangan APK yang
        // tertunda izinnya bila pengguna baru kembali dari Pengaturan.
        PasangHelper.lanjutkanPasangTertunda(this);
    }


    /**
     * Geser horizontal pada area layar berpindah tab berurutan:
     * geser ke kiri membuka tab berikutnya, geser ke kanan tab
     * sebelumnya. Gulir vertikal ScrollView, ketukan tombol, dan
     * fokus TalkBack tidak diganggu: gestur hanya diakui bila
     * perpindahan mendatar jauh lebih besar daripada tegak, dan
     * kejadian sentuh lain diteruskan seperti biasa.
     */
    @Override
    public boolean dispatchTouchEvent(MotionEvent ev) {
        int aksi = ev.getActionMasked();
        if (aksi == MotionEvent.ACTION_DOWN) {
            geserBerlangsung = true;
            geserJariMaks = 1;
            geserMulaiX = geserAkhirX = rataX(ev);
            geserMulaiY = geserAkhirY = rataY(ev);
            geserMulaiWaktu = ev.getEventTime();
        } else if (aksi == MotionEvent.ACTION_POINTER_DOWN && geserBerlangsung) {
            // Jari kedua turun (geser dua jari TalkBack): titik awal
            // di-reset ke rata-rata kedua jari supaya jarak antarjari
            // tidak mengacaukan ukuran geser.
            geserJariMaks = Math.max(geserJariMaks, ev.getPointerCount());
            geserMulaiX = geserAkhirX = rataX(ev);
            geserMulaiY = geserAkhirY = rataY(ev);
            geserMulaiWaktu = ev.getEventTime();
        } else if (aksi == MotionEvent.ACTION_MOVE && geserBerlangsung) {
            geserJariMaks = Math.max(geserJariMaks, ev.getPointerCount());
            geserAkhirX = rataX(ev);
            geserAkhirY = rataY(ev);
        } else if (aksi == MotionEvent.ACTION_UP && geserBerlangsung) {
            // Satu jari: posisi akhir dari UP. Dua jari: pakai rata-rata
            // MOVE terakhir, karena UP hanya membawa jari terakhir yang
            // terangkat dan bisa mengecilkan ukuran geser.
            if (geserJariMaks <= 1) {
                geserAkhirX = rataX(ev);
                geserAkhirY = rataY(ev);
            }
            geserBerlangsung = false;
            float dx = geserAkhirX - geserMulaiX;
            float dy = geserAkhirY - geserMulaiY;
            long lama = ev.getEventTime() - geserMulaiWaktu;
            if (lama <= 900 && Math.abs(dx) >= dp(72)
                    && Math.abs(dx) >= Math.abs(dy) * 2f) {
                int tujuan = tabAktif + (dx < 0 ? 1 : -1);
                if (tujuan >= 0 && tujuan < NAMA_TAB.length) {
                    tampilkanTab(tujuan);
                    fokusTab(tujuan);
                    return true;
                }
            }
        } else if (aksi == MotionEvent.ACTION_CANCEL) {
            geserBerlangsung = false;
        }
        return super.dispatchTouchEvent(ev);
    }

    private float rataX(MotionEvent ev) {
        float jumlah = 0f;
        int n = Math.max(1, ev.getPointerCount());
        for (int i = 0; i < n; i++) jumlah += ev.getX(i);
        return jumlah / n;
    }

    private float rataY(MotionEvent ev) {
        float jumlah = 0f;
        int n = Math.max(1, ev.getPointerCount());
        for (int i = 0; i < n; i++) jumlah += ev.getY(i);
        return jumlah / n;
    }

    @Override
    public void onBackPressed() {
        // Dari Pengaturan/Tema kembali ke Beranda; dari Beranda keluar.
        if (tabAktif != 0) {
            tampilkanTab(0);
            fokusTab(0);
            return;
        }
        finishAffinity();
    }

    @Override
    public boolean onCreateOptionsMenu(android.view.Menu menu) {
        // Opsi lainnya HANYA berisi Muat ulang (perintah Master
        // 2026-12-31). Pengaturan dihapus dari sini karena sudah ada
        // tab Pengaturan di bawah; isi lain juga dihapus.
        menu.add(TeksUI.t("Muat ulang"));
        return super.onCreateOptionsMenu(menu);
    }

    @Override
    public boolean onOptionsItemSelected(android.view.MenuItem item) {
        String t = String.valueOf(item.getTitle());
        if (TeksUI.t("Muat ulang").equals(t)) {
            perbaruiIzin();
            muatDaftarProyekBeranda();
        } else {
            return super.onOptionsItemSelected(item);
        }
        return true;
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, String[] permissions,
                                           int[] grantResults) {
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
        if (requestCode == MINTA_IZIN) {
            perbaruiIzin();
        }
    }

    // ------------------------------------------------------------- log crash

    /**
     * Log crash (perintah al kautsar 2026-11-23): bila pemakaian sebelumnya
     * berakhir crash, log terakhirnya ditampilkan di layar pada pembukaan
     * ini, lengkap dengan ID crash-nya. Tombol Tutup menandai log sudah
     * dibaca (tidak tampil lagi); Hapus Log membuang berkasnya.
     */
    private void tampilkanLogCrashTerakhir() {
        try {
            final File f = CrashHandler.logCrashTerakhir(this);
            if (f == null) return;
            String isi = CrashHandler.bacaTeks(f);
            if (isi == null || isi.length() == 0) {
                CrashHandler.tandaiDibaca(f);
                return;
            }
            if (isi.length() > 6000) isi = isi.substring(0, 6000) + "\n" + TeksUI.t("...(log dipotong)");
            new AlertDialog.Builder(this)
                    .setTitle(TeksUI.t("Log Crash Terakhir"))
                    .setMessage(isi)
                    .setPositiveButton(t("Tutup"), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            CrashHandler.tandaiDibaca(f);
                        }
                    })
                    .setNegativeButton(t("Hapus Log"), new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface d, int w) {
                            try {
                                f.delete();
                            } catch (Throwable ignored) {
                            }
                        }
                    })
                    .show();
            announce(t("Ada log crash dari pemakaian sebelumnya. Lognya ditampilkan di layar."));
        } catch (Throwable ignored) {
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
        if (Build.VERSION.SDK_INT >= 28) {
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

    /** Baris dua tombol berdampingan (koreksi 2026-11-24: Pengaturan AI + Konektor). */
    private void barisDuaTombol(LinearLayout parent, String teks1,
            View.OnClickListener klik1, String teks2, View.OnClickListener klik2) {
        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        LinearLayout.LayoutParams lpBaris = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lpBaris.topMargin = dp(8);
        parent.addView(baris, lpBaris);
        Button b1 = new Button(this);
        b1.setText(teks1);
        b1.setOnClickListener(klik1);
        GayaStudio.tombol(b1);
        LinearLayout.LayoutParams lp1 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp1.rightMargin = dp(4);
        baris.addView(b1, lp1);
        Button b2 = new Button(this);
        b2.setText(teks2);
        b2.setOnClickListener(klik2);
        GayaStudio.tombol(b2);
        LinearLayout.LayoutParams lp2 = new LinearLayout.LayoutParams(
                0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
        lp2.leftMargin = dp(4);
        baris.addView(b2, lp2);
    }

    private int dp(float v) {
        return GayaStudio.dp(this, v);
    }

    // ------------------------------------------------------- izin penyimpanan

    private boolean hasAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            return Environment.isExternalStorageManager();
        }
        if (Build.VERSION.SDK_INT >= 23) {
            return checkSelfPermission("android.permission.WRITE_EXTERNAL_STORAGE")
                    == PackageManager.PERMISSION_GRANTED;
        }
        return true;
    }

    private String pesanIzinPenyimpanan() {
        if (Build.VERSION.SDK_INT >= 30) {
            return t("izin akses semua file");
        } else if (Build.VERSION.SDK_INT >= 23) {
            return t("izin penyimpanan (baca/tulis penyimpanan)");
        } else {
            return t("izin penyimpanan");
        }
    }

    private void requestAccess() {
        if (Build.VERSION.SDK_INT >= 30) {
            try {
                Intent it = new Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:" + getPackageName()));
                startActivity(it);
            } catch (Throwable t) {
                try {
                    startActivity(new Intent(
                            Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));
                } catch (Throwable ignored) {
                }
            }
        } else if (Build.VERSION.SDK_INT >= 23) {
            try {
                requestPermissions(new String[]{
                        "android.permission.WRITE_EXTERNAL_STORAGE",
                        "android.permission.READ_EXTERNAL_STORAGE"}, MINTA_IZIN);
            } catch (Throwable ignored) {
            }
        }
    }

    private void perbaruiIzin() {
        if (hasAccess()) {
            if (noticeLabel != null) noticeLabel.setVisibility(View.GONE);
            if (noticeButton != null) noticeButton.setVisibility(View.GONE);
            new File(rootProyek()).mkdirs();
        } else {
            if (noticeLabel != null) noticeLabel.setVisibility(View.VISIBLE);
            if (noticeButton != null) noticeButton.setVisibility(View.VISIBLE);
        }
    }

    // ------------------------------------------------------------- delegasi

    private void bukaTerminal() {
        try {
            Intent it = new Intent(this, TerminalActivity.class);
            startActivity(it);
            announce(TeksUI.t("Terminal dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Terminal: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3H: Mode Suara Penuh — IDE dikendalikan suara terus-menerus.
    private void bukaModeSuara() {
        try {
            startActivity(new Intent(this, ModeSuaraActivity.class));
            announce(TeksUI.t("Mode Suara dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Mode Suara: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3H: Penerjemah Kode — terjemahkan kode antar bahasa (lokal).
    private void bukaPenerjemahKode() {
        try {
            startActivity(new Intent(this, PenerjemahKodeActivity.class));
            announce(t("Penerjemah Kode dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Penerjemah Kode: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Git di Dalam Aplikasi sudah Java murni (GitActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaGit() {
        try {
            startActivity(new Intent(this, GitActivity.class));
            announce(t("Git di Dalam Aplikasi dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Git: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Pembuat Iklan sudah Java murni (IklanActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaIklan() {
        try {
            startActivity(new Intent(this, IklanActivity.class));
            announce(TeksUI.t("Pembuat Iklan dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pembuat Iklan: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Mode Anak sudah Java murni (ModeAnakActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaModeAnak() {
        try {
            startActivity(new Intent(this, ModeAnakActivity.class));
            announce(TeksUI.t("Mode Anak dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Mode Anak: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Wear OS & TV sudah Java murni (WearTvActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaWearTv() {
        try {
            startActivity(new Intent(this, WearTvActivity.class));
            announce(t("Wear OS dan TV dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Wear OS dan TV: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Peta Proyek sudah Java murni (PetaActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaPeta() {
        try {
            startActivity(new Intent(this, PetaActivity.class));
            announce(t("Peta Proyek dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Peta Proyek: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Kalkulator Ukuran APK sudah Java murni (UkuranApkActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaUkuranApk() {
        try {
            startActivity(new Intent(this, UkuranApkActivity.class));
            announce(t("Kalkulator Ukuran APK dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Kalkulator Ukuran APK: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // 5.7: Penganalisis APK (isi APK hasil build, ala APK Analyzer).
    private void bukaAnalisisApk() {
        try {
            startActivity(new Intent(this, AnalisisApkActivity.class));
            announce(TeksUI.t("Penganalisis APK dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Penganalisis APK: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Pengaturan AI + Konektor (2026-11-24): analisis dan kirim APK.
    private void bukaKonektor() {
        try {
            startActivity(new Intent(this, KonektorActivity.class));
            announce(t("Konektor"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Konektor: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Pengaturan AI dari menu utama (koreksi 2026-11-24: di samping Konektor).
    private void bukaPengaturanAi() {
        try {
            startActivity(new Intent(this, PengaturanAiActivity.class));
            announce(t("Pengaturan AI"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pengaturan AI: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Audit Aksesibilitas.
    private void bukaAuditAkses() {
        try {
            startActivity(new Intent(this, AuditAksesActivity.class));
            announce(t("Audit Aksesibilitas"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Audit Aksesibilitas"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Autopsi Crash.
    private void bukaAutopsiCrash() {
        try {
            startActivity(new Intent(this, AutopsiCrashActivity.class));
            announce(t("Autopsi Crash"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Autopsi Crash"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Transpiler Lintas-Paradigma.
    private void bukaTranspiler() {
        try {
            startActivity(new Intent(this, TranspilerActivity.class));
            announce(t("Transpiler Lintas-Paradigma"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Transpiler Lintas-Paradigma"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Server Mikro Lokal.
    private void bukaServerMikro() {
        try {
            startActivity(new Intent(this, ServerMikroActivity.class));
            announce(t("Server Mikro Lokal"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Server Mikro Lokal"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Auditor Keamanan.
    private void bukaAuditKeamanan() {
        try {
            startActivity(new Intent(this, AuditKeamananActivity.class));
            announce(t("Auditor Keamanan"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Auditor Keamanan"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Robot Penguji Antarmuka.
    private void bukaRobotUji() {
        try {
            startActivity(new Intent(this, RobotUjiActivity.class));
            announce(t("Robot Penguji Antarmuka"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Robot Penguji Antarmuka"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Perjalanan Waktu Kode.
    private void bukaRiwayatKode() {
        try {
            startActivity(new Intent(this, RiwayatKodeActivity.class));
            announce(t("Perjalanan Waktu Kode"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Perjalanan Waktu Kode"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-24): Pabrik Modul.
    private void bukaPabrikModul() {
        try {
            startActivity(new Intent(this, PabrikModulActivity.class));
            announce(t("Pabrik Modul"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Pabrik Modul"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 1 dari 15): Perisai Polimorfik.
    private void bukaPerisaiPolimorfik() {
        try {
            startActivity(new Intent(this, PerisaiPolimorfikActivity.class));
            announce(t("Perisai Polimorfik dan Brankas Aset"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Perisai Polimorfik dan Brankas Aset"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 1 dari 15): Rantai Kepercayaan.
    private void bukaRantaiKepercayaan() {
        try {
            startActivity(new Intent(this, RantaiKepercayaanActivity.class));
            announce(t("Rantai Kepercayaan dan Penjaga Lingkungan"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Rantai Kepercayaan dan Penjaga Lingkungan"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 1 dari 15): Arsitek Tata Letak.
    private void bukaArsitekTataLetak() {
        try {
            startActivity(new Intent(this, ArsitekTataLetakActivity.class));
            announce(t("Arsitek Tata Letak Pohon Teks"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Arsitek Tata Letak Pohon Teks"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 1 dari 15): Studio Sistem Desain.
    private void bukaStudioDesain() {
        try {
            startActivity(new Intent(this, StudioDesainActivity.class));
            announce(t("Studio Sistem Desain"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Studio Sistem Desain"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 1 dari 15): Refactoring Semantik.
    private void bukaRefaktorSemantik() {
        try {
            startActivity(new Intent(this, RefaktorSemantikActivity.class));
            announce(t("Refactoring Semantik dan Navigasi AST"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Refactoring Semantik dan Navigasi AST"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 2 dari 15): Debugger Langkah.
    private void bukaDebuggerLangkah() {
        try {
            startActivity(new Intent(this, DebuggerLangkahActivity.class));
            announce(t("Debugger Langkah dan Inspektur Memori"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Debugger Langkah dan Inspektur Memori"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 2 dari 15): Manajer Dependensi.
    private void bukaManajerDependensi() {
        try {
            startActivity(new Intent(this, ManajerDependensiActivity.class));
            announce(t("Manajer Dependensi Luring"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Manajer Dependensi Luring"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 2 dari 15): Inspektur Basis Data.
    private void bukaInspekturBasisData() {
        try {
            startActivity(new Intent(this, InspekturBasisDataActivity.class));
            announce(t("Inspektur Basis Data dan Penyimpanan"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Inspektur Basis Data dan Penyimpanan"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 2 dari 15): Pabrik Uji dan Fuzzing.
    private void bukaPabrikUji() {
        try {
            startActivity(new Intent(this, PabrikUjiActivity.class));
            announce(t("Pabrik Pengujian Unit dan Fuzzing"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Pabrik Pengujian Unit dan Fuzzing"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 2 dari 15): Simulator Ekstrem.
    private void bukaSimulatorEkstrem() {
        try {
            startActivity(new Intent(this, SimulatorEkstremActivity.class));
            announce(t("Simulator Kondisi Ekstrem dan Kebocoran Memori"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Simulator Kondisi Ekstrem dan Kebocoran Memori"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 3 dari 15): Arsitek Cetak Biru.
    private void bukaArsitekCetakBiru() {
        try {
            startActivity(new Intent(this, ArsitekCetakBiruActivity.class));
            announce(t("Arsitek Cetak Biru Proyek"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Arsitek Cetak Biru Proyek"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 3 dari 15): Narator Logika.
    private void bukaNaratorLogika() {
        try {
            startActivity(new Intent(this, NaratorLogikaActivity.class));
            announce(t("Narator Alur Logika Kode"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Narator Alur Logika Kode"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 3 dari 15): Pabrik AAB.
    private void bukaPabrikAAB() {
        try {
            startActivity(new Intent(this, PabrikAABActivity.class));
            announce(t("Pabrik App Bundle dan Kesiapan Play Store"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Pabrik App Bundle dan Kesiapan Play Store"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 3 dari 15): Mesin OTA.
    private void bukaMesinOTA() {
        try {
            startActivity(new Intent(this, MesinOTAActivity.class));
            announce(t("Mesin Pembaruan OTA dan Rilis Bertahap"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Mesin Pembaruan OTA dan Rilis Bertahap"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Fitur baru Gemini (2026-11-27, fase 3 dari 15): Studio Tinjauan.
    private void bukaStudioTinjauan() {
        try {
            startActivity(new Intent(this, StudioTinjauanActivity.class));
            announce(t("Studio Tinjauan Kode Tim"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Studio Tinjauan Kode Tim"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Penyelesaian 5.8 (butir 16, W10): Ubah Arsitektur Proyek.
    private void bukaArsitekturProyek() {
        try {
            startActivity(new Intent(this, ArsitekturProyekActivity.class));
            announce(t("Ubah Arsitektur Proyek"));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal: ") + t("Ubah Arsitektur Proyek"),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // 5.7: Pratinjau Ukuran Layar (periksa layout di banyak ukuran layar).
    private void bukaPratinjauUkuran() {
        try {
            startActivity(new Intent(this, PratinjauUkuranActivity.class));
            announce(t("Pratinjau Ukuran Layar dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pratinjau Ukuran Layar: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Pengelola Sumber Daya (pilihan al kautsar dari daftar Android Studio).
    private void bukaSumberDaya() {
        try {
            startActivity(new Intent(this, SumberDayaActivity.class));
            announce(TeksUI.t("Pengelola Sumber Daya dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pengelola Sumber Daya: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Pemantau Kinerja Ringan (pilihan al kautsar dari daftar Android Studio).
    private void bukaKinerja() {
        try {
            startActivity(new Intent(this, KinerjaActivity.class));
            announce(TeksUI.t("Pemantau Kinerja Ringan dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pemantau Kinerja Ringan: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3I: Pembuat Video Demo sudah Java murni (VideoDemoActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaVideoDemo() {
        try {
            startActivity(new Intent(this, VideoDemoActivity.class));
            announce(TeksUI.t("Pembuat Video Demo dibuka."));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pembuat Video Demo: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 2B: layar Buat Proyek sudah Java murni (CreateProjectActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini,
    // seperti onKeyDown (layar create -> home).
    private void bukaBuatProyek() {
        try {
            startActivity(new Intent(this, CreateProjectActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Buat Proyek: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 2C: layar Kelola Project sudah Java murni (ProjectsActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini,
    // seperti onKeyDown (layar projects -> home).
    private void bukaKelolaProyek() {
        try {
            startActivity(new Intent(this, ProjectsActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Kelola Project: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Ronde 3: Ekstensi JAWS dihapus (keputusan pengguna 2026-11-17 00:03).
    // Tahap 2E: layar Buat Keystore sudah Java murni (KeystoreActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini,
    // seperti onKeyDown (layar keystore -> home).
    private void bukaKeystore() {
        try {
            startActivity(new Intent(this, KeystoreActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Buat Keystore: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 2E: layar Tentang Alat sudah Java murni (AboutActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaTentang() {
        try {
            startActivity(new Intent(this, AboutActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Tentang Alat: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Batch pasca-v2: Pengaturan.
    private void bukaPengaturan() {
        try {
            startActivity(new Intent(this, PengaturanActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pengaturan: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Analitik + App Quality Insights: layar ringkasan analitik lokal.
    private void bukaAnalitik() {
        try {
            startActivity(new Intent(this, AnalitikActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Analitik: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3A: Pembuat Ikon Otomatis sudah Java murni (IconMakerActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaPembuatIkon() {
        try {
            startActivity(new Intent(this, IconMakerActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pembuat Ikon: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3D: Bangun dengan Suara sudah Java murni (VoiceActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaSuara() {
        try {
            startActivity(new Intent(this, VoiceActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Bangun dengan Suara: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3D: AI Pembuat Aplikasi sudah Java murni (AiActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaAi() {
        try {
            startActivity(new Intent(this, AiActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka AI Pembuat Aplikasi: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3D: Pasar Proyek sudah Java murni (MarketActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaPasar() {
        try {
            startActivity(new Intent(this, MarketActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pasar Proyek: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3D: Kolaborasi sudah Java murni (KolaborasiActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaKolaborasi() {
        try {
            startActivity(new Intent(this, KolaborasiActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Kolaborasi: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3E: Penerjemah Aplikasi sudah Java murni (TerjemahActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaPenerjemah() {
        try {
            startActivity(new Intent(this, TerjemahActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Penerjemah Aplikasi: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3E: Pembuat Game sudah Java murni (GameActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaGame() {
        try {
            startActivity(new Intent(this, GameActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pembuat Game: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3E: Periksa Kode sudah Java murni (PeriksaActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaPeriksaKode() {
        try {
            startActivity(new Intent(this, PeriksaActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Periksa Kode: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3E: Belajar sudah Java murni (BelajarActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaBelajar() {
        try {
            startActivity(new Intent(this, BelajarActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Belajar: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3F: Sinkronisasi Cloud sudah Java murni (CloudActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaCloud() {
        try {
            startActivity(new Intent(this, CloudActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Sinkronisasi Cloud: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3F: Pembuat Backend sudah Java murni (BackendActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaBackend() {
        try {
            startActivity(new Intent(this, BackendActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pembuat Backend: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3F: Desainer Tema sudah Java murni (TemaActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaTema() {
        try {
            startActivity(new Intent(this, TemaActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Desainer Tema: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3F: Pembuat Animasi sudah Java murni (AnimasiActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaAnimasi() {
        try {
            startActivity(new Intent(this, AnimasiActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Pembuat Animasi: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3F: Perekam Aksi sudah Java murni (PerekamAksiActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaPerekamAksi() {
        try {
            startActivity(new Intent(this, PerekamAksiActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Perekam Aksi: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3G: Keamanan Otomatis sudah Java murni (KeamananActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaKeamanan() {
        try {
            startActivity(new Intent(this, KeamananActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Keamanan Otomatis: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3G: AI Offline sudah Java murni (AiOfflineActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaAiOffline() {
        try {
            startActivity(new Intent(this, AiOfflineActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka AI Offline: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3G: Widget & Wallpaper sudah Java murni (WidgetActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaWidget() {
        try {
            startActivity(new Intent(this, WidgetActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Widget & Wallpaper: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3G: Media Sosial sudah Java murni (MediaSosialActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaMediaSosial() {
        try {
            startActivity(new Intent(this, MediaSosialActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Media Sosial: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Tahap 3G: Aplikasi dari Gambar sudah Java murni (DariGambarActivity).
    // Tidak finish() supaya tombol Back dari sana kembali ke home ini.
    private void bukaDariGambar() {
        try {
            startActivity(new Intent(this, DariGambarActivity.class));
        } catch (Throwable t) {
            Toast.makeText(this, t("Gagal membuka Aplikasi dari Gambar: ") + t.getMessage(),
                    Toast.LENGTH_SHORT).show();
        }
    }

    // Metode tampilkanLayar() dihapus — tombol home membuka Activity Java murni.
    private void announce(String text) {
        try {
            getWindow().getDecorView().announceForAccessibility(text);
        } catch (Throwable ignored) {
        }
    }
}
