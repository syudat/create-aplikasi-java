package app.perisai;

import android.app.Activity;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.os.Bundle;
import android.view.View;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;

/**
 * Layar gerbang Perisai Anti Tamper untuk aplikasi hasil build.
 *
 * Bila anti tamper aktif, activity inilah launcher-nya. Pemeriksaan
 * sudah dijalankan PerisaiAplikasi saat proses mulai; hasilnya ada di
 * PerisaiAplikasi.sebabGagal. Bila lulus, layar ini meneruskan ke
 * activity utama proyek (namanya di meta-data manifest
 * "app.perisai.activity_utama"). Bila gagal, aplikasi TIDAK dibunuh
 * diam-diam: layar penolakan yang bisa dibaca TalkBack menampilkan
 * kategori sebabnya, supaya pengguna tahu kenapa aplikasi tidak
 * berjalan dan bisa melaporkan sebab itu.
 */
public class LayarPerisaiActivity extends Activity {

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        String sebab = PerisaiAplikasi.sebabGagal;
        if (sebab == null) {
            String utama = null;
            try {
                ActivityInfo info = getPackageManager().getActivityInfo(
                        getComponentName(), android.content.pm.PackageManager.GET_META_DATA);
                if (info.metaData != null) {
                    utama = info.metaData.getString("app.perisai.activity_utama");
                }
            } catch (Throwable ignored) {
            }
            if (utama != null && !utama.isEmpty()) {
                try {
                    Intent i = new Intent();
                    i.setClassName(getPackageName(), utama);
                    startActivity(i);
                    finish();
                    return;
                } catch (Throwable t) {
                    sebab = "activity utama gagal dibuka: " + t;
                }
            } else {
                sebab = "nama activity utama tidak ditemukan di manifest";
            }
        }
        tampilkanPenolakan(sebab);
    }

    private void tampilkanPenolakan(String sebab) {
        LinearLayout akar = new LinearLayout(this);
        akar.setOrientation(LinearLayout.VERTICAL);
        akar.setPadding(48, 48, 48, 48);

        TextView judul = new TextView(this);
        judul.setText("Aplikasi tidak dapat dijalankan");
        judul.setTextSize(22);
        judul.setContentDescription("Aplikasi tidak dapat dijalankan");
        akar.addView(judul);

        TextView isi = new TextView(this);
        isi.setText("Pemeriksaan keamanan aplikasi gagal.\nSebab: " + sebab
                + "\nPackage: " + getPackageName()
                + "\n\nAplikasi ini dibangun dengan anti tamper. "
                + "Bila aplikasi ini hasil build Anda sendiri, bangun ulang "
                + "dari Kausar APK Builder Plus lalu pasang hasil terbarunya.");
        isi.setTextSize(18);
        isi.setTextIsSelectable(true);
        isi.setPadding(0, 32, 0, 32);
        ScrollView gulir = new ScrollView(this);
        gulir.addView(isi);
        akar.addView(gulir, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, 0, 1f));

        Button tutup = new Button(this);
        tutup.setText("Tutup");
        tutup.setContentDescription("Tutup aplikasi");
        tutup.setMinHeight(144);
        tutup.setOnClickListener(new View.OnClickListener() {
            @Override
            public void onClick(View v) {
                finish();
            }
        });
        akar.addView(tutup);

        setContentView(akar);
        judul.announceForAccessibility(
                "Aplikasi tidak dapat dijalankan. Sebab: " + sebab);
    }
}
