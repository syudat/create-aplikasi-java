package com.androlua;

import android.app.Activity;
import android.os.Build;
import android.os.Bundle;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Layar Tentang Alat Kautsar Builder dalam Java murni (Tahap 2E).
 *
 * Mereplikasi persis showTools(): dialog "Tentang Alat" berisi
 * teks panduan TENTANG. Di sini tampil sebagai layar (bukan dialog) supaya
 * bisa dibuka dari menu opsi semua layar Java: TextView yang sama (15sp,
 * bisa dipilih, padding 16/8) di dalam ScrollView, judul "Tentang Alat",
 * tombol "Tutup" untuk kembali.
 *
 * Isi teks panduan ditulis ulang dalam bahasa baku/formal gaya deskripsi
 * Play Store:
 * jenis proyek hanya HTML / Situs Web / Java / Kotlin / Compose / Python, dan
 * Compose dapat dibangun lewat GitHub Actions atau di Termux (Gradle).
 * Python memakai runtime Chaquopy (SDK minimum 24) dan dapat dibangun di
 * perangkat maupun lewat GitHub Actions.
 * Semua fitur dan panduan tetap lengkap — hanya bahasanya yang diubah.
 */
public class AboutActivity extends Activity {

    /** Kode bahasa efektif layar ini (tahap tampilan B, 2026-11-23). */
    private String kodeBahasa = "id";

    /** Teks antarmuka dalam bahasa efektif (TeksUI, fallback Indonesia). */
    private String t(String kunci) {
        return TeksUI.teks(kodeBahasa, kunci);
    }

    // Panduan lengkap dimuat dari aset panduan/panduan-<kode>.txt
    // (50 bahasa, termasuk Indonesia) supaya tidak ada teks panduan
    // hardcoded di kode. Bila berkas bahasa terpilih tidak ada,
    // panduan Indonesia dipakai.

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        kodeBahasa = Bahasa.kodeEfektif(
                PengaturanActivity.baca(this).getString(
                        PengaturanActivity.KUNCI_BAHASA, Bahasa.SISTEM),
                java.util.Locale.getDefault().getLanguage());
        TeksUI.kodeAktif = kodeBahasa;
        setTitle(t("Tentang Alat"));

        ScrollView sv = new ScrollView(this);
        LinearLayout r = new LinearLayout(this);
        GayaStudio.latar(r);
        r.setOrientation(LinearLayout.VERTICAL);
        r.setPadding(dp(16), dp(12), dp(16), dp(12));
        sv.addView(r);
        setContentView(sv);

        heading(r, t("Tentang Alat"), 20);

        // Deskripsi profesional mengikuti bahasa terpilih (perintah al
        // kautsar 2026-11-23): judul layar + paragraf pembuka Tentang
        // Alat tampil dalam bahasa efektif aplikasi (50 bahasa).
        // Panduan lengkap di bawahnya juga mengikuti bahasa terpilih:
        // terjemahannya dimuat dari aset panduan/panduan-<kode>.txt
        // (perintah al kautsar 2026-11-23 sore: "bagian tentang harus
        // diterjemahkan juga, terjemahkan satu per satu"). Bila berkas
        // terjemahan tidak ada, panduan bahasa Indonesia dipakai dan
        // catatan kecil menjelaskannya dalam bahasa terpilih.
        String panduanTerjemahan = null;
        try {
            kodeBahasa = Bahasa.kodeEfektif(
                    PengaturanActivity.baca(this).getString(
                            PengaturanActivity.KUNCI_BAHASA, Bahasa.SISTEM),
                    java.util.Locale.getDefault().getLanguage());
            TeksUI.kodeAktif = kodeBahasa;
            panduanTerjemahan = muatPanduanAset(kodeBahasa);
            if (panduanTerjemahan == null && !"id".equals(kodeBahasa)) {
                panduanTerjemahan = muatPanduanAset("id");
            }
            TextView tvJudulBahasa = new TextView(this);
            tvJudulBahasa.setText(TentangBahasa.judul(kodeBahasa));
            GayaStudio.judul(tvJudulBahasa, 17);
            tvJudulBahasa.setPadding(dp(16), dp(8), dp(16), 0);
            r.addView(tvJudulBahasa);
            TextView tvDeskripsi = new TextView(this);
            tvDeskripsi.setText(TentangBahasa.deskripsi(kodeBahasa));
            GayaStudio.label(tvDeskripsi, 15);
            tvDeskripsi.setTextIsSelectable(true);
            tvDeskripsi.setPadding(dp(16), dp(4), dp(16), 0);
            r.addView(tvDeskripsi);
            if (panduanTerjemahan == null) {
                String catatan = TentangBahasa.catatanPanduan(kodeBahasa);
                if (catatan != null && catatan.length() > 0) {
                    TextView tvCatatan = new TextView(this);
                    tvCatatan.setText(catatan);
                    GayaStudio.labelKecil(tvCatatan, 12);
                    tvCatatan.setPadding(dp(16), dp(4), dp(16), 0);
                    r.addView(tvCatatan);
                }
            }
        } catch (Throwable ignored) {
        }

        TextView tv = new TextView(this);
        tv.setText(panduanTerjemahan != null ? panduanTerjemahan
                : TentangBahasa.deskripsi(kodeBahasa));
        GayaStudio.label(tv, 15);
        tv.setTextIsSelectable(true);
        tv.setPadding(dp(16), dp(8), dp(16), dp(8));
        r.addView(tv);

        Button tutup = new Button(this);
        GayaStudio.tombol(tutup);
        tutup.setText(t("Tutup"));
        tutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        lp.topMargin = dp(8);
        r.addView(tutup, lp);

        announce(t("Tentang Alat"));
    }

    @Override
    protected void onResume() {
        super.onResume();
        // Ganti bahasa langsung tanpa restart (Fitur 11).
        if (SegarBahasa.periksa(this)) return;
        // Sama seperti onResume(): lanjutkan pemasangan APK yang
        // tertunda izinnya bila pengguna baru kembali dari Pengaturan.
        PasangHelper.lanjutkanPasangTertunda(this);
    }

    private void heading(LinearLayout parent, String text, float size) {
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
    }

    /**
     * Muat terjemahan panduan lengkap dari aset
     * panduan/panduan-<kode>.txt (UTF-8). Mengembalikan null bila
     * berkas tidak ada atau gagal dibaca, supaya pemanggil memakai
     * panduan bahasa Indonesia bawaan.
     */
    private String muatPanduanAset(String kode) {
        java.io.InputStream in = null;
        try {
            in = getAssets().open("panduan/panduan-" + kode + ".txt");
            java.io.ByteArrayOutputStream bos = new java.io.ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) >= 0) bos.write(buf, 0, n);
            String teks = new String(bos.toByteArray(), "UTF-8");
            return teks.trim().length() > 1000 ? teks : null;
        } catch (Throwable t) {
            return null;
        } finally {
            if (in != null) try { in.close(); } catch (Throwable ignored) {}
        }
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
