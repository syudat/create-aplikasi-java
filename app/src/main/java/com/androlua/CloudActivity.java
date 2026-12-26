package com.androlua;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.DialogInterface;
import android.os.Bundle;
import android.os.Environment;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.CompoundButton;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Sinkronisasi Cloud (Tahap 3F).
 *
 * Dua jalur nyata:
 * (a) Cloud lokal: cadangan proyek ke Download/cloud (stempel waktu),
 *     daftar cadangan, pulihkan kembali ke Download/project.
 * (b) GitHub: unggah ZIP proyek ke repo privat "pembuat-aplikasi-build"
 *     (folder "cadangan") dan unduh kembali — memakai token dari
 *     Pengaturan GitHub (GithubSettings). Operasi GitHub berjalan di
 *     thread latar supaya layar tidak membeku.
 *
 * (c) Sinkronisasi otomatis dua arah (SinkronOtomatis): proyek yang
 *     berubah diunggah ke repo cadangan pengguna sendiri dan versi
 *     lebih baru di repo ditarik, berdasarkan hash isi + manifest di
 *     repo; konflik tidak ditimpa diam-diam. Saklar dan keadaan
 *     terakhir ada di layar ini; pemicu jalan saat aplikasi dibuka,
 *     sesudah proyek berubah, dan berkala lewat alarm.
 */
public class CloudActivity extends Activity {
    /** Folder proyek aktif menurut Pengaturan (bawaan Download/project). */
    private String rootProyek() {
        return FolderProyek.jalur(this);
    }
    private static final String DIR_CLOUD = Environment.getExternalStorageDirectory().getPath()
            + "/Download/" + SinkronCloud.DIR_CLOUD;

    private CheckBox cbOtomatis;
    private TextView tvStatusOtomatis;
    private boolean mengabaikanCentang;
    private Spinner spProyek;
    private ArrayAdapter<String> adapterProyek;
    private final List<String> daftarProyek = new ArrayList<String>();
    private TextView tvStatus;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(TeksUI.t("Sinkronisasi Cloud"));

        ScrollView sv = new ScrollView(this);
        LinearLayout r = newRoot();
        sv.addView(r);
        setContentView(sv);

        heading(r, TeksUI.t("Sinkronisasi Cloud"), 20);
        label(r, TeksUI.t("Cadangkan proyekmu ke cloud supaya aman bila HP hilang atau rusak. ")
                + TeksUI.t("Ada dua jalan: Cloud Lokal (cadangan tersimpan di folder Download/cloud di HP ini) ")
                + TeksUI.t("dan GitHub (cadangan diunggah ke repo privatmu di GitHub). ")
                + TeksUI.t("Tombol di bawah untuk cadangan manual; sinkronisasi otomatis dua arah bisa diaktifkan di bagian bawah layar ini."),
                false);

        label(r, TeksUI.t("Pilih proyek:"), false);
        spProyek = new Spinner(this);
        adapterProyek = new ArrayAdapter<String>(this,
                android.R.layout.simple_spinner_item, daftarProyek);
        adapterProyek.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
        spProyek.setAdapter(adapterProyek);
        r.addView(spProyek, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        tvStatus = label(r, "", false);

        button(r, TeksUI.t("Cadangkan ke Cloud Lokal"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                cadangkanLokal();
            }
        });
        button(r, TeksUI.t("Pulihkan dari Cloud Lokal"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                pulihkanLokal();
            }
        });
        button(r, TeksUI.t("Unggah ke GitHub"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                unggahGithub();
            }
        });
        button(r, TeksUI.t("Unduh dari GitHub"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                unduhGithub();
            }
        });
        heading(r, TeksUI.t("Sinkronisasi Otomatis"), 17);
        label(r, TeksUI.t("Bila aktif, proyek yang berubah dicadangkan otomatis ke repo GitHub-mu ")
                + TeksUI.t("saat aplikasi dibuka dan secara berkala, dan versi lebih baru di repo ditarik ke HP ini. ")
                + TeksUI.t("Bila proyek berubah di dua tempat, tidak ada yang ditimpa diam-diam; kamu diberi tahu. ")
                + TeksUI.t("Butuh token GitHub dan repo cadangan privat bernama pembuat-aplikasi-build di akun GitHub-mu; repo itu dibuat otomatis saat pertama kali bangun online, atau buat sendiri repo privat dengan nama itu."),
                true);
        label(r, TeksUI.t("Menghapus proyek di HP ini tidak menghapus cadangannya di repo; ")
                + TeksUI.t("proyek yang terhapus bisa ditarik kembali saat sinkron. ")
                + TeksUI.t("Bila ada konflik, sinkron berhenti untuk proyek itu dan kamu memilih sendiri ")
                + TeksUI.t("versi mana yang dipertahankan; tidak ada penggabungan otomatis."),
                true);
        cbOtomatis = new CheckBox(this);
        cbOtomatis.setText(TeksUI.t("Aktifkan sinkronisasi otomatis ke GitHub"));
        cbOtomatis.setTextSize(15);
        cbOtomatis.setPadding(0, dp(10), 0, dp(2));
        cbOtomatis.setOnCheckedChangeListener(new CompoundButton.OnCheckedChangeListener() {
            @Override
            public void onCheckedChanged(CompoundButton buttonView, boolean isChecked) {
                if (mengabaikanCentang) return;
                ubahCentangOtomatis(isChecked);
            }
        });
        r.addView(cbOtomatis, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));
        tvStatusOtomatis = label(r, "", false);
        button(r, TeksUI.t("Sinkronkan sekarang"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                sinkronSekarangKlik();
            }
        });
        button(r, TeksUI.t("Kembali ke menu sebelumnya"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        muatDaftar();
        perbaruiStatusOtomatis();
        // Membuka layar ini juga pemicu sinkron (dibatasi jeda minimum).
        if (SinkronOtomatisAndroid.aktif(this)) {
            SinkronOtomatisAndroid.jadwalkanBerkala(this);
            SinkronOtomatisAndroid.jalankanDiLatar(this,
                    SinkronOtomatisAndroid.JEDA_BUKA_MS,
                    new SinkronOtomatisAndroid.Pendengar() {
                        @Override
                        public void selesai(SinkronOtomatis.Hasil hasil) {
                            perbaruiStatusOtomatis();
                            muatDaftar();
                        }
                    });
        }
        announce(TeksUI.t("Sinkronisasi Cloud. Pilih proyek, lalu cadangkan ke Cloud Lokal atau GitHub."));
    }

    @Override
    protected void onResume() {
        super.onResume();
        muatDaftar();
        perbaruiStatusOtomatis();
    }

    // ------------------------------------------------ sinkron otomatis

    private void perbaruiStatusOtomatis() {
        if (cbOtomatis != null) {
            mengabaikanCentang = true;
            cbOtomatis.setChecked(SinkronOtomatisAndroid.aktif(this));
            mengabaikanCentang = false;
        }
        if (tvStatusOtomatis != null) {
            tvStatusOtomatis.setText(SinkronOtomatisAndroid.statusTeks(this));
        }
    }

    private void ubahCentangOtomatis(boolean mauAktif) {
        if (!mauAktif) {
            SinkronOtomatisAndroid.aturAktif(this, false);
            perbaruiStatusOtomatis();
            String pesan = TeksUI.t("Sinkronisasi otomatis dimatikan.");
            toast(pesan);
            announce(pesan);
            return;
        }
        // Tidak bisa aktif sebelum token + repo cadangan terbukti ada.
        final String token = GithubSettings.bacaToken(this);
        if (token.isEmpty()) {
            tolakAktifkan(TeksUI.t("Token GitHub belum diisi. Isi dulu token di Pengaturan GitHub, baru aktifkan sinkron otomatis."), true);
            return;
        }
        cbOtomatis.setEnabled(false);
        String memeriksa = TeksUI.t("Memeriksa token dan repo cadangan GitHub...");
        tvStatusOtomatis.setText(memeriksa);
        announce(memeriksa);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String galat = SinkronOtomatis.verifikasiSiap(token,
                        SinkronCloud.API_GITHUB,
                        new SinkronCloud.PengirimHttpBawaan());
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        cbOtomatis.setEnabled(true);
                        if (galat != null) {
                            tolakAktifkan(galat, false);
                            return;
                        }
                        SinkronOtomatisAndroid.aturAktif(CloudActivity.this, true);
                        perbaruiStatusOtomatis();
                        String pesan = TeksUI.t("Sinkronisasi otomatis aktif. Sinkron pertama jalan sekarang.");
                        toast(pesan);
                        announce(pesan);
                        sinkronSekarangKlik();
                    }
                });
            }
        }).start();
    }

    private void tolakAktifkan(String alasan, boolean tawarkanToken) {
        mengabaikanCentang = true;
        cbOtomatis.setChecked(false);
        mengabaikanCentang = false;
        SinkronOtomatisAndroid.aturAktif(this, false);
        tvStatusOtomatis.setText(alasan);
        announce(alasan);
        AlertDialog.Builder b = new AlertDialog.Builder(this)
                .setTitle(TeksUI.t("Sinkronisasi otomatis belum bisa diaktifkan"))
                .setMessage(alasan);
        if (tawarkanToken) {
            b.setPositiveButton(TeksUI.t("Isi token GitHub"),
                    new DialogInterface.OnClickListener() {
                        @Override
                        public void onClick(DialogInterface dialog, int which) {
                            GithubSettings.tampilkan(CloudActivity.this, new Runnable() {
                                @Override
                                public void run() {
                                    if (!GithubSettings.bacaToken(CloudActivity.this).isEmpty()) {
                                        mengabaikanCentang = true;
                                        cbOtomatis.setChecked(true);
                                        mengabaikanCentang = false;
                                        ubahCentangOtomatis(true);
                                    }
                                }
                            });
                        }
                    });
            b.setNegativeButton(TeksUI.t("Batal"), null);
        } else {
            b.setPositiveButton(TeksUI.t("Mengerti"), null);
        }
        b.show();
    }

    private void sinkronSekarangKlik() {
        if (GithubSettings.bacaToken(this).isEmpty()) {
            tolakAktifkan(TeksUI.t("Token GitHub belum diisi. Isi dulu token di Pengaturan GitHub, baru aktifkan sinkron otomatis."), true);
            return;
        }
        String pesan = TeksUI.t("Sinkron otomatis jalan sekarang...");
        tvStatusOtomatis.setText(pesan);
        announce(pesan);
        boolean jalan = SinkronOtomatisAndroid.sinkronSekarang(this,
                new SinkronOtomatisAndroid.Pendengar() {
                    @Override
                    public void selesai(SinkronOtomatis.Hasil hasil) {
                        perbaruiStatusOtomatis();
                        muatDaftar();
                        toast(hasil.ringkasan);
                        announce(hasil.ringkasan);
                    }
                });
        if (!jalan) {
            String sibuk = TeksUI.t("Sinkron otomatis sedang jalan, tunggu sampai selesai.");
            tvStatusOtomatis.setText(sibuk);
            announce(sibuk);
        }
    }

    private void muatDaftar() {
        daftarProyek.clear();
        daftarProyek.addAll(InfoProyek.daftarNama(new File(rootProyek())));
        if (adapterProyek != null) adapterProyek.notifyDataSetChanged();
        if (tvStatus != null) {
            tvStatus.setText(daftarProyek.isEmpty()
                    ? TeksUI.t("Belum ada proyek di folder proyek aktif.")
                    : daftarProyek.size() + TeksUI.t(" proyek tersedia. Cadangan cloud lokal: ")
                    + SinkronCloud.daftarCadanganCloud(new File(DIR_CLOUD)).size() + TeksUI.t(" berkas."));
        }
    }

    private String proyekTerpilih() {
        if (spProyek == null || spProyek.getSelectedItem() == null) return null;
        return String.valueOf(spProyek.getSelectedItem());
    }

    // ------------------------------------------------------- cloud lokal

    private void cadangkanLokal() {
        String nama = proyekTerpilih();
        if (nama == null) {
            toast(TeksUI.t("Pilih dulu proyek yang mau dicadangkan."));
            return;
        }
        File hasil = SinkronCloud.buatCadanganCloud(new File(rootProyek() + "/" + nama),
                new File(DIR_CLOUD));
        if (hasil != null) {
            String ok = TeksUI.t("Cadangan tersimpan: ") + hasil.getName();
            toast(ok);
            announce(ok);
            muatDaftar();
        } else {
            toast(TeksUI.t("Gagal membuat cadangan. Periksa izin penyimpanan."));
        }
    }

    private void pulihkanLokal() {
        final List<File> cadangan = SinkronCloud.daftarCadanganCloud(new File(DIR_CLOUD));
        if (cadangan.isEmpty()) {
            toast(TeksUI.t("Belum ada cadangan di Download/cloud."));
            return;
        }
        final String[] nama = new String[cadangan.size()];
        for (int i = 0; i < cadangan.size(); i++) nama[i] = cadangan.get(i).getName();
        new AlertDialog.Builder(this)
                .setTitle(TeksUI.t("Pulihkan dari Cloud Lokal"))
                .setItems(nama, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        File zip = cadangan.get(which);
                        String galat = SinkronCloud.pulihkan(zip, new File(rootProyek()));
                        if (galat == null) {
                            String ok = TeksUI.t("Proyek dipulihkan dari ") + zip.getName();
                            toast(ok);
                            announce(ok);
                            muatDaftar();
                        } else {
                            toast(galat);
                        }
                    }
                })
                .setNegativeButton(TeksUI.t("Batal"), null)
                .show();
    }

    // ------------------------------------------------------------ GitHub

    private void unggahGithub() {
        final String nama = proyekTerpilih();
        if (nama == null) {
            toast(TeksUI.t("Pilih dulu proyek yang mau diunggah."));
            return;
        }
        final String token = GithubSettings.bacaToken(this);
        if (token.isEmpty()) {
            GithubSettings.tampilkan(this, new Runnable() {
                @Override
                public void run() {
                    unggahGithub();
                }
            });
            return;
        }
        toast(TeksUI.t("Mengunggah ") + nama + TeksUI.t(" ke GitHub..."));
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String hasil = unggahGithubLatar(nama, token);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (hasil == null) {
                            String ok = TeksUI.t("Proyek ") + nama + TeksUI.t(" terunggah ke GitHub.");
                            toast(ok);
                            announce(ok);
                        } else {
                            toast(hasil);
                            announce(hasil);
                        }
                    }
                });
            }
        }).start();
    }

    private String unggahGithubLatar(String nama, String token) {
        SinkronCloud.PengirimHttp http = new SinkronCloud.PengirimHttpBawaan();
        String pemilik = SinkronCloud.namaPengguna(token, SinkronCloud.API_GITHUB, http);
        if (pemilik.isEmpty()) {
            return TeksUI.t("Gagal membaca akun GitHub. Periksa token di Pengaturan GitHub.");
        }
        String jalurZip = EksporProyek.ekspor(rootProyek() + "/" + nama);
        if (jalurZip == null || jalurZip.isEmpty()) {
            return TeksUI.t("Gagal membuat ZIP proyek. Periksa izin penyimpanan.");
        }
        File zip = new File(jalurZip);
        try {
            String namaBerkas = ArsipProyek.namaBerkasCadangan(nama);
            return SinkronCloud.unggah(token, SinkronCloud.API_GITHUB, pemilik,
                    SinkronCloud.REPO_CADANGAN, SinkronCloud.JALUR_CLOUD + "/" + namaBerkas,
                    zip, TeksUI.t("Cadangan proyek ") + nama, http);
        } finally {
            zip.delete();
        }
    }

    private void unduhGithub() {
        final String token = GithubSettings.bacaToken(this);
        if (token.isEmpty()) {
            GithubSettings.tampilkan(this, new Runnable() {
                @Override
                public void run() {
                    unduhGithub();
                }
            });
            return;
        }
        toast("Mengambil daftar cadangan dari GitHub...");
        new Thread(new Runnable() {
            @Override
            public void run() {
                SinkronCloud.PengirimHttp http = new SinkronCloud.PengirimHttpBawaan();
                final String pemilik = SinkronCloud.namaPengguna(token, SinkronCloud.API_GITHUB, http);
                if (pemilik.isEmpty()) {
                    tampilkanGalat(TeksUI.t("Gagal membaca akun GitHub. Periksa token di Pengaturan GitHub."));
                    return;
                }
                final List<String> daftar = SinkronCloud.daftarGithub(token,
                        SinkronCloud.API_GITHUB, pemilik, SinkronCloud.REPO_CADANGAN,
                        SinkronCloud.JALUR_CLOUD, http);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        pilihUnduhanGithub(token, pemilik, daftar);
                    }
                });
            }
        }).start();
    }

    private void pilihUnduhanGithub(final String token, final String pemilik,
                                    final List<String> daftar) {
        if (daftar.isEmpty()) {
            toast(TeksUI.t("Belum ada cadangan di repo GitHub ") + SinkronCloud.REPO_CADANGAN + ".");
            return;
        }
        final String[] nama = daftar.toArray(new String[daftar.size()]);
        new AlertDialog.Builder(this)
                .setTitle(TeksUI.t("Unduh dari GitHub"))
                .setItems(nama, new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        unduhSatuGithub(token, pemilik, nama[which]);
                    }
                })
                .setNegativeButton(TeksUI.t("Batal"), null)
                .show();
    }

    private void unduhSatuGithub(final String token, final String pemilik, final String namaBerkas) {
        toast(TeksUI.t("Mengunduh ") + namaBerkas + TeksUI.t(" dari GitHub..."));
        new Thread(new Runnable() {
            @Override
            public void run() {
                SinkronCloud.PengirimHttp http = new SinkronCloud.PengirimHttpBawaan();
                File tujuan = new File(DIR_CLOUD, namaBerkas);
                final File hasil = SinkronCloud.unduh(token, SinkronCloud.API_GITHUB, pemilik,
                        SinkronCloud.REPO_CADANGAN, SinkronCloud.JALUR_CLOUD + "/" + namaBerkas,
                        tujuan, http);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        if (hasil == null) {
                            toast(TeksUI.t("Gagal mengunduh ") + namaBerkas + TeksUI.t(" dari GitHub."));
                            return;
                        }
                        String galat = SinkronCloud.pulihkan(hasil, new File(rootProyek()));
                        if (galat == null) {
                            String ok = TeksUI.t("Proyek dipulihkan dari GitHub: ") + namaBerkas;
                            toast(ok);
                            announce(ok);
                            muatDaftar();
                        } else {
                            toast(galat);
                        }
                    }
                });
            }
        }).start();
    }

    private void tampilkanGalat(final String pesan) {
        runOnUiThread(new Runnable() {
            @Override
            public void run() {
                toast(pesan);
                announce(pesan);
            }
        });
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
