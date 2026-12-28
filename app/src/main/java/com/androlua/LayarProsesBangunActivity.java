package com.androlua;

import android.Manifest;
import android.app.Activity;
import android.app.AlertDialog;
import android.content.ClipData;
import android.content.ClipboardManager;
import android.content.DialogInterface;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.provider.Settings;
import android.text.InputType;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;

import java.io.BufferedReader;
import java.io.File;
import java.io.FileInputStream;
import java.io.InputStreamReader;
import java.io.RandomAccessFile;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/**
 * Layar proses build yang bisa ditutup tanpa membatalkan build.
 *
 * Keadaan dibaca dari LayananBangun, jadi notifikasi, layar yang dibuka
 * ulang, dan Activity yang dibuat ulang semuanya menunjuk build yang sama.
 */
public class LayarProsesBangunActivity extends Activity {

    private String idBangun;
    private String dirProyek;
    private String kodeBahasa = "id";
    private TextView tvJudul;
    private TextView tvStatus;
    private TextView tvIzin;
    private TextView tvLog;
    private ProgressBar bar;
    private Button btnLatar;
    private Button btnTutup;
    private Button btnBatal;
    private Button btnCobaLagi;
    private Button btnPasang;
    private LinearLayout wadahTandaTangan;
    private String kunciPengumuman = "";
    private String kunciTandaTangan = "";
    private String teksStatusTerakhir = "";
    private String capLogTerakhir = "";
    private String teksLogTerakhir = "";
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable segarkan = new Runnable() {
        @Override public void run() {
            try {
                tampilkanKeadaan();
            } catch (Throwable e) {
                tvStatus.setText(t("Build gagal.") + "\n" + String.valueOf(e));
                btnTutup.setEnabled(true);
                btnBatal.setEnabled(false);
            }
            handler.postDelayed(this, 1000L);
        }
    };

    private String t(String kunci) {
        return TeksUI.teks(kodeBahasa, kunci);
    }

    @Override protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kodeBahasa = Bahasa.kodeEfektif(
                PengaturanActivity.baca(this).getString(
                        PengaturanActivity.KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage());
        TeksUI.kodeAktif = kodeBahasa;
        ambilIntent(getIntent());
        setTitle(t("Proses build"));

        ScrollView sv = new ScrollView(this);
        sv.setFillViewport(true);
        sv.setFocusable(true);
        LinearLayout r = new LinearLayout(this);
        GayaStudio.latar(r);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(16), dp(12), dp(16), dp(16));
        sv.addView(r);
        setContentView(sv);

        tvJudul = teks(r, 20, true);
        tvStatus = teks(r, 17, false);
        tvStatus.setTextIsSelectable(true);
        bar = new ProgressBar(this, null, android.R.attr.progressBarStyleHorizontal);
        bar.setIndeterminate(false);
        r.addView(bar, penuh(dp(8), dp(8)));

        tvIzin = teks(r, 15, false);
        Button btnIzin = tombol(r, t("Buka Pengaturan"), new View.OnClickListener() {
            @Override public void onClick(View v) { bukaPengaturanNotifikasi(); }
        });
        btnIzin.setContentDescription(t("Buka pengaturan notifikasi"));
        btnIzin.setTag("izin-notifikasi");

        wadahTandaTangan = new LinearLayout(this);
        wadahTandaTangan.setOrientation(LinearLayout.VERTICAL);
        r.addView(wadahTandaTangan, penuh(dp(4), dp(4)));

        LinearLayout baris = new LinearLayout(this);
        baris.setOrientation(LinearLayout.HORIZONTAL);
        r.addView(baris, penuh(dp(8), dp(4)));
        btnLatar = tombol(baris, t("Jalankan di latar belakang"), new View.OnClickListener() {
            @Override public void onClick(View v) {
                Toast.makeText(LayarProsesBangunActivity.this,
                        t("Build tetap berjalan di latar belakang. Kemajuannya ada di notifikasi."),
                        Toast.LENGTH_LONG).show();
                finish();
            }
        });
        btnTutup = tombol(baris, t("Tutup"), new View.OnClickListener() {
            @Override public void onClick(View v) { finish(); }
        });
        btnTutup.setContentDescription(t("Tutup layar proses build. Build tidak dibatalkan."));

        btnBatal = tombol(r, t("Batalkan build"), new View.OnClickListener() {
            @Override public void onClick(View v) {
                LayananBangun.batalkan(LayarProsesBangunActivity.this, idBangun);
                tampilkanKeadaan();
            }
        });
        btnCobaLagi = tombol(r, t("Coba lagi"), new View.OnClickListener() {
            @Override public void onClick(View v) { cobaLagi(); }
        });
        btnPasang = tombol(r, t("Pasang"), new View.OnClickListener() {
            @Override public void onClick(View v) { pasangHasil(); }
        });
        tombol(r, t("Salin Log"), new View.OnClickListener() {
            @Override public void onClick(View v) { salinLog(); }
        });

        TextView judulLog = teks(r, 17, true);
        judulLog.setText(t("Log build"));
        tvLog = teks(r, 14, false);
        tvLog.setTextIsSelectable(true);

        tampilkanKeadaan();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        ambilIntent(intent);
        kunciPengumuman = "";
        kunciTandaTangan = "";
        tampilkanKeadaan();
    }

    @Override protected void onResume() {
        super.onResume();
        if (SegarBahasa.periksa(this)) return;
        PasangHelper.lanjutkanPasangTertunda(this);
        handler.removeCallbacks(segarkan);
        handler.post(segarkan);
    }

    @Override protected void onPause() {
        handler.removeCallbacks(segarkan);
        super.onPause();
    }

    private void ambilIntent(Intent intent) {
        if (intent == null) return;
        idBangun = intent.getStringExtra(LayananBangun.EXTRA_ID);
        dirProyek = intent.getStringExtra(LayananBangun.EXTRA_DIR);
    }

    private void tampilkanKeadaan() {
        KeadaanBangun k = LayananBangun.ambilKeadaan(this, idBangun, dirProyek);
        if (k == null) {
            tvJudul.setText(t("Proses build"));
            tvStatus.setText(t("Belum ada proses build untuk proyek ini."));
            bar.setVisibility(View.GONE);
            btnBatal.setVisibility(View.GONE);
            btnCobaLagi.setVisibility(View.GONE);
            btnPasang.setVisibility(View.GONE);
            tvLog.setText("");
            tampilkanIzin();
            return;
        }
        idBangun = k.id;
        dirProyek = k.dirProyek;
        if (!k.aktif()) LayananBangun.hapusNotifikasi(this, k.id);

        String judul = k.namaProyek + " (" + KeadaanBangun.labelBahasa(k.tipe) + ")";
        if (!judul.equals(String.valueOf(tvJudul.getText()))) tvJudul.setText(judul);
        String ringkasan = k.ringkasan(System.currentTimeMillis());
        if (!ringkasan.equals(teksStatusTerakhir)) {
            teksStatusTerakhir = ringkasan;
            tvStatus.setText(ringkasan);
        }
        bar.setVisibility(View.VISIBLE);
        bar.setMax(k.totalLangkah());
        bar.setProgress(k.nomorLangkah());
        bar.setContentDescription(k.teksLangkah());

        boolean aktif = k.aktif();
        btnLatar.setVisibility(aktif ? View.VISIBLE : View.GONE);
        btnLatar.setEnabled(aktif);
        btnTutup.setEnabled(true);
        btnBatal.setVisibility(aktif ? View.VISIBLE : View.GONE);
        btnBatal.setEnabled(aktif
                && k.status != KeadaanBangun.Status.MEMBATALKAN);
        btnCobaLagi.setVisibility(k.status == KeadaanBangun.Status.GAGAL
                || k.status == KeadaanBangun.Status.DIBATALKAN
                || k.status == KeadaanBangun.Status.TERPUTUS
                ? View.VISIBLE : View.GONE);
        btnPasang.setVisibility(k.status == KeadaanBangun.Status.SELESAI
                && k.apkHasil != null && !k.apkHasil.isEmpty()
                ? View.VISIBLE : View.GONE);

        String kunci = k.status.name() + ":" + k.indeksTahap + ":" + k.posisiAntre;
        if (!kunci.equals(kunciPengumuman)) {
            kunciPengumuman = kunci;
            umumkan(k.namaProyek + ". " + k.teksStatus());
        }
        tampilkanIzin();
        tampilkanPilihanTandaTangan(k);
        String log = bacaLogTerakhir(k);
        if (!log.equals(teksLogTerakhir)) {
            teksLogTerakhir = log;
            tvLog.setText(log);
        }
    }

    private void tampilkanIzin() {
        boolean perlu = Build.VERSION.SDK_INT >= 33
                && checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)
                != PackageManager.PERMISSION_GRANTED;
        tvIzin.setVisibility(perlu ? View.VISIBLE : View.GONE);
        View tombolIzin = ((ViewGroup) tvIzin.getParent()).findViewWithTag("izin-notifikasi");
        if (tombolIzin != null) tombolIzin.setVisibility(perlu ? View.VISIBLE : View.GONE);
        if (perlu) {
            tvIzin.setText(t("Izin notifikasi belum diberikan. Build tetap berjalan, tetapi kemajuan di latar belakang mungkin tidak tampil di notifikasi."));
        }
    }

    private void tampilkanPilihanTandaTangan(final KeadaanBangun k) {
        String kunci = k.status.name() + ":" + k.apkMentah;
        if (kunci.equals(kunciTandaTangan)) return;
        kunciTandaTangan = kunci;
        wadahTandaTangan.removeAllViews();
        if (k.status != KeadaanBangun.Status.MENUNGGU_TANDA_TANGAN) return;

        TextView judul = teks(wadahTandaTangan, 17, true);
        judul.setText(t("Pilih tanda tangan"));
        final LayananBangun.Konfigurasi cfg = LayananBangun.ambilKonfigurasi(this, k.id);
        List<String> daftar = cfg == null
                ? Collections.<String>emptyList() : daftarKeystore(cfg.folderSigning);
        if (daftar.isEmpty()) {
            TextView pesan = teks(wadahTandaTangan, 15, false);
            pesan.setText(t("Belum ada tanda tangan pribadi. Pakai kunci bawaan, atau buat keystore dulu lalu bangun lagi."));
        }
        for (final String nama : daftar) {
            tombol(wadahTandaTangan, nama, new View.OnClickListener() {
                @Override public void onClick(View v) {
                    tanyaKataSandi(k, cfg, nama);
                }
            });
        }
        tombol(wadahTandaTangan, t("Pakai kunci bawaan"), new View.OnClickListener() {
            @Override public void onClick(View v) {
                LayananBangun.tandatangani(LayarProsesBangunActivity.this, k.id, "", "", "");
                kunciTandaTangan = "";
                tampilkanKeadaan();
            }
        });
    }

    private void tanyaKataSandi(final KeadaanBangun k,
                                final LayananBangun.Konfigurasi cfg,
                                final String nama) {
        final EditText sandi = new EditText(this);
        sandi.setHint(t("Masukkan kata sandi tanda tangan di sini"));
        sandi.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD);
        new AlertDialog.Builder(this)
                .setTitle(t("Kata sandi: ") + nama)
                .setView(sandi)
                .setPositiveButton(t("Tandatangani"), new DialogInterface.OnClickListener() {
                    @Override public void onClick(DialogInterface dialog, int which) {
                        String nilai = String.valueOf(sandi.getText());
                        if (PengaturanActivity.simpanKataSandiBangun(
                                LayarProsesBangunActivity.this)) {
                            PengaturanActivity.simpanKataSandiKeystore(
                                    LayarProsesBangunActivity.this, nama, nilai);
                        }
                        String p12 = new File(new File(cfg.folderSigning, nama),
                                "kunci.p12").getAbsolutePath();
                        LayananBangun.tandatangani(LayarProsesBangunActivity.this,
                                k.id, p12, nilai, nama);
                        kunciTandaTangan = "";
                        tampilkanKeadaan();
                    }
                })
                .setNegativeButton(t("Batal"), null)
                .show();
    }

    private List<String> daftarKeystore(String folderSigning) {
        List<String> daftar = new ArrayList<String>();
        if (folderSigning == null) return daftar;
        File[] isi = new File(folderSigning).listFiles();
        if (isi == null) return daftar;
        for (File f : isi) {
            if (f.isDirectory() && new File(f, "kunci.p12").isFile()) daftar.add(f.getName());
        }
        Collections.sort(daftar, String.CASE_INSENSITIVE_ORDER);
        return daftar;
    }

    private void cobaLagi() {
        LayananBangun.Konfigurasi cfg = LayananBangun.ambilKonfigurasi(this, idBangun);
        if (cfg == null) {
            Toast.makeText(this, t("Belum ada proses build untuk proyek ini."),
                    Toast.LENGTH_LONG).show();
            return;
        }
        idBangun = LayananBangun.mulai(this, cfg);
        dirProyek = cfg.dirProyek;
        kunciPengumuman = "";
        kunciTandaTangan = "";
        teksStatusTerakhir = "";
        capLogTerakhir = "";
        teksLogTerakhir = "";
        tampilkanKeadaan();
    }

    private void pasangHasil() {
        KeadaanBangun k = LayananBangun.ambilKeadaan(this, idBangun, dirProyek);
        if (k == null || k.apkHasil == null || k.apkHasil.isEmpty()) return;
        final List<String> daftar = new ArrayList<String>();
        for (String baris : k.apkHasil.split("\n", -1)) {
            if (!baris.trim().isEmpty()) daftar.add(baris.trim());
        }
        if (daftar.isEmpty()) return;
        if (daftar.size() == 1) {
            pasangSatu(daftar.get(0));
            return;
        }
        List<String> nama = new ArrayList<String>();
        for (String jalur : daftar) nama.add(new File(jalur).getName());
        BangunProyek.pilih(this, t("Pilih APK untuk dipasang"), nama,
                new BangunProyek.PilihListener() {
                    @Override public void padaPilih(int pos) {
                        pasangSatu(daftar.get(pos));
                    }
                });
    }

    private void pasangSatu(String jalur) {
        if (!PemasangApk.bisaPasang(this)) {
            BangunProyek.catatJalurPasangTertunda(jalur);
            new AlertDialog.Builder(this)
                    .setTitle(t("Izin pasang belum aktif"))
                    .setMessage(t("Tekan \"Buka Pengaturan\", aktifkan \"Izinkan dari sumber ini\", lalu kembali ke sini. ") + t("Pemasangan akan lanjut otomatis tanpa perlu menekan \"Pasang\" lagi."))
                    .setPositiveButton(t("Buka Pengaturan"), new DialogInterface.OnClickListener() {
                        @Override public void onClick(DialogInterface dialog, int which) {
                            PemasangApk.mintaIzinPasang(LayarProsesBangunActivity.this);
                        }
                    })
                    .setNegativeButton(t("Batal"), null)
                    .show();
            return;
        }
        if (!new File(jalur).exists()) {
            Toast.makeText(this, t("APK tidak ditemukan: ") + jalur, Toast.LENGTH_LONG).show();
            return;
        }
        PemasangApk.pasang(this, jalur);
    }

    private void salinLog() {
        KeadaanBangun k = LayananBangun.ambilKeadaan(this, idBangun, dirProyek);
        String isi = k == null ? "" : bacaEkorLog(k, 200000);
        if (isi.isEmpty() && k != null) isi = k.ringkasan(System.currentTimeMillis());
        ClipboardManager cm = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
        if (cm != null) cm.setPrimaryClip(ClipData.newPlainText(t("Salin Log"), isi));
        Toast.makeText(this, t("Log disalin"), Toast.LENGTH_SHORT).show();
        umumkan(t("Log disalin"));
    }

    private String bacaLogTerakhir(KeadaanBangun k) {
        File berkas = new File(new File(k.dirProyek, "bin"), "log-build.txt");
        String cap = berkas.getAbsolutePath() + ":" + berkas.length()
                + ":" + berkas.lastModified();
        if (cap.equals(capLogTerakhir)) return teksLogTerakhir;
        capLogTerakhir = cap;
        String isi = bacaEkorLog(k, 65536);
        if (isi.isEmpty()) return k.logTerakhir == null ? "" : k.logTerakhir;
        String[] baris = isi.split("\n", -1);
        int mulai = Math.max(0, baris.length - 120);
        StringBuilder sb = new StringBuilder();
        if (berkas.length() > 65536 || mulai > 0) {
            sb.append(t("...(log dipotong)")).append('\n');
        }
        for (int i = mulai; i < baris.length; i++) {
            if (sb.length() > 24000) break;
            sb.append(baris[i]).append('\n');
        }
        return KeadaanBangun.potongTengah(sb.toString(), 24000);
    }

    private String bacaEkorLog(KeadaanBangun k, int maksimumBita) {
        File berkas = new File(new File(k.dirProyek, "bin"), "log-build.txt");
        if (!berkas.isFile()) return "";
        RandomAccessFile raf = null;
        try {
            long panjang = berkas.length();
            long mulai = Math.max(0L, panjang - maksimumBita);
            int jumlah = (int) Math.min((long) maksimumBita, panjang);
            byte[] data = new byte[jumlah];
            raf = new RandomAccessFile(berkas, "r");
            raf.seek(mulai);
            raf.readFully(data);
            String isi = new String(data, "UTF-8");
            if (mulai > 0) {
                int barisBaru = isi.indexOf('\n');
                if (barisBaru >= 0 && barisBaru + 1 < isi.length()) {
                    isi = isi.substring(barisBaru + 1);
                }
            }
            return isi;
        } catch (Throwable ignored) {
            return "";
        } finally {
            try { if (raf != null) raf.close(); } catch (Throwable ignored) { }
        }
    }

    private void bukaPengaturanNotifikasi() {
        try {
            Intent it;
            if (Build.VERSION.SDK_INT >= 26) {
                it = new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);
                it.putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName());
            } else {
                it = new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS);
                it.setData(Uri.parse("package:" + getPackageName()));
            }
            startActivity(it);
        } catch (Throwable ignored) { }
    }

    private TextView teks(LinearLayout parent, float ukuran, boolean judul) {
        TextView tv = new TextView(this);
        if (judul) GayaStudio.judul(tv, ukuran);
        else GayaStudio.label(tv, ukuran);
        tv.setPadding(0, dp(6), 0, dp(6));
        if (judul && Build.VERSION.SDK_INT >= 28) {
            try { tv.setAccessibilityHeading(true); } catch (Throwable ignored) { }
        }
        parent.addView(tv, penuh(0, 0));
        return tv;
    }

    private Button tombol(LinearLayout parent, String label, View.OnClickListener klik) {
        Button b = new Button(this);
        GayaStudio.tombol(b);
        b.setText(label);
        b.setMinHeight(dp(48));
        b.setOnClickListener(klik);
        LinearLayout.LayoutParams lp;
        if (parent.getOrientation() == LinearLayout.HORIZONTAL) {
            lp = new LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.WRAP_CONTENT, 1f);
            lp.leftMargin = dp(4);
            lp.rightMargin = dp(4);
        } else {
            lp = penuh(dp(4), dp(4));
        }
        parent.addView(b, lp);
        return b;
    }

    private LinearLayout.LayoutParams penuh(int atas, int bawah) {
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = atas;
        lp.bottomMargin = bawah;
        return lp;
    }

    private void umumkan(String teks) {
        try {
            getWindow().getDecorView().announceForAccessibility(teks);
        } catch (Throwable ignored) { }
    }

    private int dp(int nilai) {
        return (int) (nilai * getResources().getDisplayMetrics().density + 0.5f);
    }
}
