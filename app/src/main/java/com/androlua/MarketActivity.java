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
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

/**
 * Pasar Proyek: online dari repo GitHub pilihan pengguna + contoh bawaan.
 *
 * Bagian ONLINE tidak memakai server pasar buatan aplikasi: pengguna
 * mengisi repo GitHub (pemilik/repo, boleh ditambah folder), aplikasi
 * menampilkan berkas .zip proyek di repo itu lewat GitHub Contents API
 * (PasarOnline), dan ketukan mengunduh ZIP lalu memasangnya ke
 * Download/project lewat jalur impor ZIP yang sudah ada
 * (ArsipProyek.ekstrakZip, aman dari zip-slip, nama bentrok menjadi
 * "Nama 2"). Repo publik terbaca tanpa token; token GitHub tersimpan
 * (bila ada) ikut dikirim supaya batas permintaan lebih tinggi.
 * Pilihan repo disimpan di SharedPreferences.
 *
 * Bagian CONTOH BAWAAN tetap ada di bawah, dilabeli jelas sebagai
 * contoh bawaan: enam item memakai template siap pakai
 * (TemplateProyek), satu item hanya ada di pasar (Kuis Web), dipasang
 * lewat BuatProyekHelper + PasarProyek.terapkanPasar().
 */
public class MarketActivity extends Activity {

    /** Folder proyek aktif menurut Pengaturan (bawaan Download/project). */
    private String rootProyek() {
        return FolderProyek.jalur(this);
    }

    private EditText etRepo;
    private TextView tvStatusOnline;
    private ListView lvOnline;
    private ArrayAdapter<String> adapterOnline;
    private final List<String> barisOnline = new ArrayList<String>();
    private final List<PasarOnline.ItemOnline> itemOnline =
            new ArrayList<PasarOnline.ItemOnline>();
    private PasarOnline.RepoPasar repoOnlineAktif;
    private ListView lv;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setTitle(TeksUI.t("Pasar Proyek"));

        ScrollView sv = new ScrollView(this);
        LinearLayout r = newRoot();
        sv.addView(r);
        setContentView(sv);

        heading(r, TeksUI.t("Pasar Proyek"), 20);
        label(r, TeksUI.t("Pasar online mengambil daftar proyek dari repo GitHub yang kamu atur sendiri; ")
                + TeksUI.t("aplikasi ini tidak punya server pasar. Di bawahnya ada proyek contoh bawaan aplikasi."),
                false);

        // -------------------------------------------------- pasar online
        heading(r, TeksUI.t("Pasar Online (GitHub)"), 17);
        label(r, TeksUI.t("Isi repo GitHub berisi berkas ZIP proyek, contoh: namamu/pasar-proyek. ")
                + TeksUI.t("Boleh ditambah folder di belakangnya, contoh: namamu/pasar-proyek/zip. ")
                + TeksUI.t("Repo publik bisa dibaca tanpa token; batas permintaan GitHub lebih tinggi bila token terisi di Pengaturan GitHub."),
                true);

        etRepo = new EditText(this);
        etRepo.setHint(TeksUI.t("pemilik/nama-repo"));
        etRepo.setSingleLine(true);
        GayaStudio.edit(etRepo);
        String repoTersimpan = SinkronOtomatisAndroid.pref(this)
                .getString(SinkronOtomatisAndroid.KUNCI_REPO_PASAR, "");
        etRepo.setText(repoTersimpan);
        r.addView(etRepo, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT));

        button(r, TeksUI.t("Simpan repo pasar"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                simpanRepo(true);
            }
        });
        button(r, TeksUI.t("Muat daftar proyek online"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                muatOnline();
            }
        });

        tvStatusOnline = label(r, repoTersimpan.isEmpty()
                ? TeksUI.t("Repo pasar belum diatur. Cara mengisi: buat repo publik di GitHub, unggah berkas ZIP proyek hasil Ekspor ke repo itu, lalu tulis pemilik/repo di kotak di atas dan ketuk Muat daftar proyek online.")
                : TeksUI.t("Repo pasar tersimpan: ") + repoTersimpan
                + TeksUI.t(". Ketuk Muat daftar proyek online untuk melihat isinya."),
                false);

        adapterOnline = new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, barisOnline);
        lvOnline = new ListView(this);
        lvOnline.setAdapter(adapterOnline);
        lvOnline.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos >= 0 && pos < itemOnline.size()) {
                    tanyaPasangOnline(itemOnline.get(pos));
                }
            }
        });
        r.addView(lvOnline, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(240)));

        // -------------------------------------------------- contoh bawaan
        heading(r, TeksUI.t("Contoh Bawaan Aplikasi"), 17);
        label(r, TeksUI.t("Proyek contoh bawaan aplikasi — ketuk satu untuk memasangnya ")
                + TeksUI.t("ke folder proyekmu. Bagian ini tidak memakai internet."),
                false);

        List<String> baris = new ArrayList<String>();
        for (int i = 0; i < PasarProyek.SEMUA.length; i++) {
            PasarProyek.Item item = PasarProyek.SEMUA[i];
            baris.add(item.nama + "\n" + item.deskripsi);
        }
        lv = new ListView(this);
        ArrayAdapter<String> adapter = new ArrayAdapter<String>(this,
                android.R.layout.simple_list_item_1, baris);
        lv.setAdapter(adapter);
        lv.setOnItemClickListener(new AdapterView.OnItemClickListener() {
            @Override
            public void onItemClick(AdapterView<?> parent, View view, int pos, long id) {
                if (pos >= 0 && pos < PasarProyek.SEMUA.length) {
                    tanyaPasang(PasarProyek.SEMUA[pos]);
                }
            }
        });
        r.addView(lv, new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(320)));

        label(r, TeksUI.t("Ketuk proyek contoh untuk memasangnya. Proyek yang sudah ")
                + TeksUI.t("dipasang bisa dibuka di Kelola Project."), true);

        button(r, TeksUI.t("Kembali ke menu sebelumnya"), new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });

        announce(TeksUI.t("Pasar Proyek. ") + PasarProyek.SEMUA.length
                + TeksUI.t(" proyek contoh bawaan tersedia")
                + (repoTersimpan.isEmpty()
                ? TeksUI.t(", repo pasar online belum diatur.")
                : TeksUI.t(", repo pasar online ") + repoTersimpan + "."));
    }

    // ------------------------------------------------------- pasar online

    /** Simpan repo dari kotak isian; kembalikan repo terurai atau null. */
    private PasarOnline.RepoPasar simpanRepo(boolean beriTahu) {
        String tulisan = etRepo.getText().toString().trim();
        PasarOnline.RepoPasar repo = PasarOnline.uraiRepo(tulisan);
        if (repo == null) {
            String pesan = TeksUI.t("Tulisan repo belum benar. Isi dengan bentuk pemilik/nama-repo, contoh: namamu/pasar-proyek.");
            tvStatusOnline.setText(pesan);
            if (beriTahu) {
                Toast.makeText(this, pesan, Toast.LENGTH_LONG).show();
                announce(pesan);
            }
            return null;
        }
        SinkronOtomatisAndroid.pref(this).edit()
                .putString(SinkronOtomatisAndroid.KUNCI_REPO_PASAR, repo.tulisan())
                .apply();
        etRepo.setText(repo.tulisan());
        if (beriTahu) {
            String pesan = TeksUI.t("Repo pasar tersimpan: ") + repo.tulisan();
            tvStatusOnline.setText(pesan);
            Toast.makeText(this, pesan, Toast.LENGTH_SHORT).show();
            announce(pesan);
        }
        return repo;
    }

    private void muatOnline() {
        final PasarOnline.RepoPasar repo = simpanRepo(false);
        if (repo == null) {
            simpanRepo(true);
            return;
        }
        repoOnlineAktif = repo;
        final String token = GithubSettings.bacaToken(this);
        String pesan = TeksUI.t("Memuat daftar proyek dari repo ") + repo.tulisan() + TeksUI.t("...");
        tvStatusOnline.setText(pesan);
        announce(pesan);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final PasarOnline.HasilDaftar hasil = PasarOnline.daftarZip(
                        token, SinkronCloud.API_GITHUB, repo,
                        new SinkronCloud.PengirimHttpBawaan());
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        tampilkanOnline(repo, hasil);
                    }
                });
            }
        }).start();
    }

    private void tampilkanOnline(PasarOnline.RepoPasar repo, PasarOnline.HasilDaftar hasil) {
        itemOnline.clear();
        barisOnline.clear();
        if (hasil.galat != null) {
            tvStatusOnline.setText(hasil.galat);
            adapterOnline.notifyDataSetChanged();
            announce(hasil.galat);
            return;
        }
        itemOnline.addAll(hasil.item);
        for (int i = 0; i < hasil.item.size(); i++) {
            PasarOnline.ItemOnline item = hasil.item.get(i);
            barisOnline.add(item.nama + "\n" + PasarOnline.formatUkuran(item.ukuran));
        }
        adapterOnline.notifyDataSetChanged();
        String pesan = hasil.item.isEmpty()
                ? TeksUI.t("Tidak ada berkas ZIP proyek di repo ") + repo.tulisan()
                + TeksUI.t(". Unggah berkas ZIP proyek ke repo itu, lalu muat lagi.")
                : hasil.item.size() + TeksUI.t(" proyek online di repo ") + repo.tulisan()
                + TeksUI.t(". Ketuk satu untuk mengunduh dan memasangnya.");
        tvStatusOnline.setText(pesan);
        announce(pesan);
    }

    private void tanyaPasangOnline(final PasarOnline.ItemOnline item) {
        new AlertDialog.Builder(this)
                .setTitle(TeksUI.t("Unduh dan pasang ") + item.nama + "?")
                .setMessage(TeksUI.t("Ukuran ") + PasarOnline.formatUkuran(item.ukuran)
                        + TeksUI.t(". Berkas ZIP akan diunduh dari GitHub lalu dipasang ke folder proyek aktif: ") + rootProyek() + ". "
                        + TeksUI.t("Bila nama proyek sudah ada, hasil pasang menjadi folder baru (nama ditambah angka), proyek lama tidak ditimpa."))
                .setPositiveButton(TeksUI.t("Unduh dan Pasang"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        pasangOnline(item);
                    }
                })
                .setNegativeButton(TeksUI.t("Batal"), null)
                .show();
        announce(TeksUI.t("Unduh dan pasang proyek online ") + item.nama + "?");
    }

    private void pasangOnline(final PasarOnline.ItemOnline item) {
        final PasarOnline.RepoPasar repo = repoOnlineAktif;
        if (repo == null) {
            Toast.makeText(this, TeksUI.t("Muat dulu daftar proyek online."),
                    Toast.LENGTH_SHORT).show();
            return;
        }
        final String token = GithubSettings.bacaToken(this);
        String pesan = TeksUI.t("Mengunduh ") + item.nama + TeksUI.t("...");
        tvStatusOnline.setText(pesan);
        announce(pesan);
        new Thread(new Runnable() {
            @Override
            public void run() {
                final String hasil = pasangOnlineLatar(repo, item, token);
                runOnUiThread(new Runnable() {
                    @Override
                    public void run() {
                        tvStatusOnline.setText(hasil);
                        Toast.makeText(MarketActivity.this, hasil,
                                Toast.LENGTH_LONG).show();
                        announce(hasil);
                    }
                });
            }
        }).start();
    }

    /** Unduh ZIP lalu pasang lewat impor ZIP yang ada. Kembalikan pesan hasil. */
    private String pasangOnlineLatar(PasarOnline.RepoPasar repo,
                                     PasarOnline.ItemOnline item, String token) {
        File dirUnduh = new File(Environment.getExternalStorageDirectory(),
                "Download/" + SinkronCloud.DIR_CLOUD);
        dirUnduh.mkdirs();
        File zip = new File(dirUnduh, "pasar-" + System.currentTimeMillis() + ".zip");
        try {
            String galat = PasarOnline.unduhZip(token, SinkronCloud.API_GITHUB,
                    repo, item, zip, new SinkronCloud.PengirimHttpBawaan());
            if (galat != null) return galat;
            String nama = ArsipProyek.namaProyekDariIsi(zip);
            if (nama == null || nama.isEmpty()) {
                nama = ArsipProyek.namaProyekDariBerkas(item.nama);
            }
            if (!ArsipProyek.namaProyekValid(nama)) {
                return TeksUI.t("Nama proyek di dalam ZIP tidak valid, pemasangan dibatalkan.");
            }
            String tujuan = SinkronCloud.namaTujuanUnik(new File(rootProyek()), nama);
            String galatEkstrak = ArsipProyek.ekstrakZip(zip, new File(rootProyek(), tujuan));
            if (galatEkstrak != null) return galatEkstrak;
            return TeksUI.t("Proyek \"") + tujuan
                    + TeksUI.t("\" berhasil dipasang dari pasar online. Buka di Kelola Project.");
        } finally {
            if (zip.exists()) zip.delete();
        }
    }

    // ------------------------------------------------------- contoh bawaan

    private void tanyaPasang(final PasarProyek.Item item) {
        new AlertDialog.Builder(this)
                .setTitle(TeksUI.t("Pasang ") + item.nama + "?")
                .setMessage(item.deskripsi + "\n" + "\n" + TeksUI.t("Proyek akan dibuat di folder ")
                        + rootProyek() + TeksUI.t(" dengan nama \"") + item.nama + TeksUI.t("\"."))
                .setPositiveButton(TeksUI.t("Pasang"), new DialogInterface.OnClickListener() {
                    @Override
                    public void onClick(DialogInterface dialog, int which) {
                        pasang(item);
                    }
                })
                .setNegativeButton(TeksUI.t("Batal"), null)
                .show();
        announce(TeksUI.t("Pasang proyek contoh ") + item.nama + "?");
    }

    private void pasang(PasarProyek.Item item) {
        String dir = BuatProyekHelper.buat(this, item.nama, item.tipe, item.templateId);
        if (dir == null) {
            Toast.makeText(this, TeksUI.t("Gagal memasang ") + item.nama,
                    Toast.LENGTH_SHORT).show();
            return;
        }
        // Item pasar saja (templateId null) diterapkan oleh PasarProyek.
        if (item.templateId == null) {
            String paket = BuatProyekHelper.paketDariNama(new File(dir).getName());
            String galat = PasarProyek.terapkanPasar(new File(dir), item.id,
                    paket, new File(dir).getName());
            if (galat != null) {
                Toast.makeText(this, TeksUI.t("Item pasar gagal diterapkan: ") + galat,
                        Toast.LENGTH_SHORT).show();
                return;
            }
        }
        Toast.makeText(this, TeksUI.t("Proyek \"") + new File(dir).getName()
                + TeksUI.t("\" berhasil dipasang dari pasar"), Toast.LENGTH_SHORT).show();
        announce(TeksUI.t("Proyek ") + new File(dir).getName()
                + TeksUI.t(" berhasil dipasang dari pasar. Buka di Kelola Project."));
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
