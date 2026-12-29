package com.androlua;

import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.app.Service;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.ServiceInfo;
import android.content.res.AssetFileDescriptor;
import android.media.MediaPlayer;
import android.os.Build;
import android.os.Handler;
import android.os.IBinder;
import android.os.Looper;

import java.io.File;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Pemilik build Plus di latar depan.
 *
 * Activity hanya memulai dan membaca keadaan. Pipeline berjalan di satu
 * antrean layanan ini, sehingga menutup layar proses, berpindah tab, atau
 * Activity dibuat ulang tidak membatalkan dan tidak menggandakan build.
 * Satu build aktif pada satu waktu karena cache compiler lama memakai nama
 * folder tetap; build lain antre dengan posisi yang terlihat.
 */
public class LayananBangun extends Service {

    public static final String EXTRA_ID = "id_bangun";
    public static final String EXTRA_DIR = "dir_proyek";
    private static final String AKSI_MULAI = "com.androlua.bangun.MULAI";
    private static final String AKSI_BATAL = "com.androlua.bangun.BATAL";
    private static final String AKSI_TANDATANGANI = "com.androlua.bangun.TANDATANGANI";
    private static final String AKSI_ULANGI = "com.androlua.bangun.ULANGI";
    private static final String KANAL = "proses_build";
    private static final String KANAL_GAGAL = "build_gagal";
    private static final String PREF = "proses_bangun";
    private static final int NOTIF_DASAR = 73000;

    public static final class Konfigurasi {
        public String dirProyek = "";
        public String namaProyek = "";
        public String namaPaket = "";
        public String versi = "1.0";
        public String tipe = "java";
        public boolean github = false;
        public boolean pisahAbi = false;
        public boolean tandaTanganPribadi = false;
        public boolean antiTamper = false;
        public String namaKeystore = "";
        public String folderSigning = "";
        public int appsdk = 21;
    }

    private static final class Pekerjaan {
        final String id;
        final Konfigurasi cfg;
        final KeadaanBangun keadaan;
        final KeadaanBangun.TokenBatal token = new KeadaanBangun.TokenBatal();
        boolean tandaTanganSaja = false;
        long simpanTerakhir = 0L;
        String p12TandaTangan = "";
        String sandiTandaTangan = "";

        Pekerjaan(String id, Konfigurasi cfg, KeadaanBangun keadaan) {
            this.id = id;
            this.cfg = cfg;
            this.keadaan = keadaan;
        }
    }

    private static final Object KUNCI = new Object();
    private static final Map<String, Pekerjaan> SEMUA =
            new LinkedHashMap<String, Pekerjaan>();
    private static final LinkedList<Pekerjaan> ANTRE = new LinkedList<Pekerjaan>();
    private static Pekerjaan aktif;
    private static LayananBangun instans;

    private final ExecutorService pelaksana = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable denyut = new Runnable() {
        @Override public void run() {
            Pekerjaan p;
            synchronized (KUNCI) { p = aktif; }
            if (p != null && p.keadaan.aktif()) {
                perbaruiNotifikasi(p, true);
                handler.postDelayed(this, 15000L);
            }
        }
    };

    /** Mulai atau sambung ke build proyek yang sama. Mengembalikan id build. */
    public static String mulai(Context ctx, Konfigurasi cfg) {
        String id;
        muatTerakhir(ctx, cfg.dirProyek);
        synchronized (KUNCI) {
            for (Pekerjaan p : SEMUA.values()) {
                if (p.cfg.dirProyek.equals(cfg.dirProyek) && p.keadaan.aktif()) {
                    return p.id;
                }
            }
            id = "bangun-" + System.currentTimeMillis() + "-"
                    + Math.abs(cfg.dirProyek.hashCode());
            KeadaanBangun keadaan = new KeadaanBangun(id, cfg.dirProyek, cfg.namaProyek,
                    cfg.tipe, cfg.github ? KeadaanBangun.Mode.GITHUB
                    : KeadaanBangun.Mode.PERANGKAT, System.currentTimeMillis());
            Pekerjaan p = new Pekerjaan(id, cfg, keadaan);
            SEMUA.put(id, p);
            ANTRE.add(p);
            rapikanAntreLocked();
            simpan(ctx, p);
        }
        Intent it = new Intent(ctx, LayananBangun.class);
        it.setAction(AKSI_MULAI);
        it.putExtra(EXTRA_ID, id);
        mulaiLayanan(ctx, it);
        return id;
    }

    /** Coba lagi dari notifikasi error: hanya build gagal/batal tanpa
     *  tanda tangan pribadi (tidak melewati pilihan/kata sandi) dan
     *  mulai() mencegah build ganda proyek yang sama. */
    public static void ulangi(Context ctx, String id) {
        Konfigurasi cfg;
        synchronized (KUNCI) {
            Pekerjaan p = SEMUA.get(id);
            if (p == null) p = muat(ctx, id);
            if (p == null || p.cfg.tandaTanganPribadi) return;
            if (p.keadaan.status != KeadaanBangun.Status.GAGAL
                    && p.keadaan.status != KeadaanBangun.Status.DIBATALKAN) return;
            cfg = p.cfg;
        }
        hapusNotifikasi(ctx, id);
        mulai(ctx, cfg);
    }

    public static void batalkan(Context ctx, String id) {
        Pekerjaan p;
        boolean antre = false;
        boolean menunggu = false;
        synchronized (KUNCI) {
            p = SEMUA.get(id);
            if (p == null) return;
            if (ANTRE.remove(p)) antre = true;
            menunggu = p.keadaan.status == KeadaanBangun.Status.MENUNGGU_TANDA_TANGAN;
            if (antre || menunggu) {
                p.token.batalkan();
                p.keadaan.status = KeadaanBangun.Status.DIBATALKAN;
                p.keadaan.selesaiPada = System.currentTimeMillis();
                p.keadaan.pesan = TeksUI.t("Build dibatalkan sebelum tahap berikutnya.");
            } else if (p.keadaan.aktif()) {
                p.keadaan.status = KeadaanBangun.Status.MEMBATALKAN;
                p.token.batalkan();
            }
            rapikanAntreLocked();
            simpan(ctx, p);
        }
        if (antre || menunggu) {
            LayananBangun layanan = instans;
            if (layanan != null) layanan.selesaiPekerjaan(p, false);
            else tampilkanNotifikasi(ctx, p, false);
        } else {
            tampilkanNotifikasi(ctx, p, p == aktif);
        }
    }

    /** Lanjutkan tanda tangan sesudah pengguna memilih keystore/kunci bawaan. */
    public static void tandatangani(Context ctx, String id, String p12, String sandi,
                                    String namaKeystore) {
        Pekerjaan p;
        synchronized (KUNCI) {
            p = SEMUA.get(id);
            if (p == null) p = muat(ctx, id);
            if (p == null) return;
            if (p.keadaan.status != KeadaanBangun.Status.MENUNGGU_TANDA_TANGAN) return;
            p.tandaTanganSaja = true;
            p.p12TandaTangan = p12 == null ? "" : p12;
            p.sandiTandaTangan = sandi == null ? "" : sandi;
            if (namaKeystore != null) p.cfg.namaKeystore = namaKeystore;
            p.keadaan.status = KeadaanBangun.Status.ANTRE;
            p.keadaan.pesan = "";
            if (!ANTRE.contains(p) && aktif != p) ANTRE.add(p);
            rapikanAntreLocked();
            simpan(ctx, p);
        }
        Intent it = new Intent(ctx, LayananBangun.class);
        it.setAction(AKSI_TANDATANGANI);
        it.putExtra(EXTRA_ID, id);
        mulaiLayanan(ctx, it);
    }

    public static KeadaanBangun ambilKeadaan(Context ctx, String id, String dirProyek) {
        synchronized (KUNCI) {
            if (id != null && SEMUA.containsKey(id)) return SEMUA.get(id).keadaan;
            Pekerjaan terakhir = null;
            for (Pekerjaan p : SEMUA.values()) {
                if (dirProyek != null && dirProyek.equals(p.cfg.dirProyek)) terakhir = p;
            }
            if (terakhir != null) return terakhir.keadaan;
            Pekerjaan dimuat = muat(ctx, id);
            if (dimuat == null && dirProyek != null) dimuat = muatTerakhir(ctx, dirProyek);
            return dimuat == null ? null : dimuat.keadaan;
        }
    }

    public static Konfigurasi ambilKonfigurasi(Context ctx, String id) {
        synchronized (KUNCI) {
            Pekerjaan p = SEMUA.get(id);
            if (p == null) p = muat(ctx, id);
            return p == null ? null : p.cfg;
        }
    }

    public static Intent intentProses(Context ctx, String id, String dirProyek) {
        Intent it = new Intent(ctx, LayarProsesBangunActivity.class);
        it.putExtra(EXTRA_ID, id);
        it.putExtra(EXTRA_DIR, dirProyek);
        it.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TOP
                | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        return it;
    }

    private static void mulaiLayanan(Context ctx, Intent it) {
        if (Build.VERSION.SDK_INT >= 26) ctx.startForegroundService(it);
        else ctx.startService(it);
    }

    @Override public void onCreate() {
        super.onCreate();
        instans = this;
        buatKanal(this);
        // Keadaan aktif dari proses lama tidak boleh diklaim masih berjalan.
        synchronized (KUNCI) {
            List<Pekerjaan> lama = muatSemua(this);
            for (Pekerjaan p : lama) {
                if (!SEMUA.containsKey(p.id)) SEMUA.put(p.id, p);
            }
        }
    }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        instans = this;
        buatKanal(this);
        String aksi = intent == null ? AKSI_MULAI : intent.getAction();
        String id = intent == null ? null : intent.getStringExtra(EXTRA_ID);
        if (AKSI_BATAL.equals(aksi) && id != null) {
            batalkan(this, id);
            return START_STICKY;
        }
        if (AKSI_ULANGI.equals(aksi) && id != null) {
            ulangi(this, id);
            return START_STICKY;
        }
        jalankanBerikutnya();
        return START_STICKY;
    }

    @Override public IBinder onBind(Intent intent) {
        return null;
    }

    @Override public void onDestroy() {
        handler.removeCallbacks(denyut);
        if (instans == this) instans = null;
        super.onDestroy();
    }

    private void jalankanBerikutnya() {
        final Pekerjaan p;
        synchronized (KUNCI) {
            if (aktif != null) {
                perbaruiNotifikasi(aktif, true);
                return;
            }
            p = ANTRE.poll();
            if (p == null) {
                stopForeground(false);
                stopSelf();
                return;
            }
            aktif = p;
            p.keadaan.posisiAntre = 0;
            p.keadaan.status = KeadaanBangun.Status.BERJALAN;
            if (p.keadaan.mulaiPada == 0L) p.keadaan.mulaiPada = System.currentTimeMillis();
            p.keadaan.tahapMulaiPada = System.currentTimeMillis();
            rapikanAntreLocked();
            simpan(this, p);
        }
        perbaruiNotifikasi(p, true);
        handler.removeCallbacks(denyut);
        handler.postDelayed(denyut, 15000L);
        pelaksana.execute(new Runnable() {
            @Override public void run() {
                jalankanPekerjaan(p);
            }
        });
    }

    private void jalankanPekerjaan(Pekerjaan p) {
        boolean bunyi = false;
        try {
            if (p.tandaTanganSaja) {
                tandatanganiDanSelesai(p, p.p12TandaTangan, p.sandiTandaTangan);
                bunyi = true;
                return;
            }

            String mentah;
            BangunLokal.Listener pendengar = pendengar(p);
            if (p.cfg.github) {
                String token = GithubSettings.bacaToken(this);
                File fdir = getFilesDir();
                mentah = Pengemas.bangunSinkron(p.cfg.dirProyek, p.cfg.namaPaket, token,
                        new File(fdir, "bangun-proyek.yml").getAbsolutePath(),
                        new File(fdir, "engine.zip").getAbsolutePath(),
                        new Pengemas.Listener() {
                            @Override public void onEvent(int type, String message) {
                                if (type == Pengemas.PROGRESS) terimaKemajuan(p, message);
                            }
                        }, PengaturanActivity.keamananGithub(this), p.token);
            } else {
                mentah = BangunLokal.bangunSinkron(this, p.cfg.dirProyek, pendengar, p.token,
                        Boolean.valueOf(p.cfg.antiTamper));
            }
            p.token.periksa();
            p.keadaan.apkMentah = mentah;
            simpan(this, p);

            if (!p.cfg.tandaTanganPribadi) {
                tandatanganiDanSelesai(p, "", "");
                bunyi = true;
                return;
            }

            List<String> daftar = daftarKeystore(p.cfg.folderSigning);
            String nama = p.cfg.namaKeystore == null ? "" : p.cfg.namaKeystore;
            if ((nama.isEmpty() || !daftar.contains(nama)) && daftar.size() == 1) {
                nama = daftar.get(0);
                p.cfg.namaKeystore = nama;
            }
            if (!nama.isEmpty() && daftar.contains(nama)
                    && PengaturanActivity.simpanKataSandiBangun(this)) {
                String sandi = PengaturanActivity.bacaKataSandiKeystore(this, nama);
                if (sandi != null && !sandi.isEmpty()) {
                    tandatanganiDanSelesai(p,
                            new File(new File(p.cfg.folderSigning, nama), "kunci.p12")
                                    .getAbsolutePath(), sandi);
                    bunyi = true;
                    return;
                }
            }

            p.keadaan.status = KeadaanBangun.Status.MENUNGGU_TANDA_TANGAN;
            p.keadaan.pindahTahap("tanda-tangan",
                    TeksUI.t("APK sudah dirakit. Menunggu pilihan tanda tangan."),
                    System.currentTimeMillis());
            p.keadaan.pesan = daftar.isEmpty()
                    ? TeksUI.t("Project ini memakai tanda tangan pribadi, tetapi belum ada keystore. Buka proses build untuk memakai kunci bawaan atau buat keystore dulu.")
                    : TeksUI.t("Buka proses build untuk memilih tanda tangan dan memasukkan kata sandi.");
            simpan(this, p);
        } catch (KeadaanBangun.DibatalkanException e) {
            p.keadaan.status = KeadaanBangun.Status.DIBATALKAN;
            p.keadaan.selesaiPada = System.currentTimeMillis();
            p.keadaan.pesan = TeksUI.t("Build dibatalkan. Tahap terakhir: ")
                    + p.keadaan.labelTahap();
            simpan(this, p);
        } catch (Throwable e) {
            if (p.token.dibatalkan()) {
                p.keadaan.status = KeadaanBangun.Status.DIBATALKAN;
                p.keadaan.pesan = TeksUI.t("Build dibatalkan. Tahap terakhir: ")
                        + p.keadaan.labelTahap();
            } else {
                p.keadaan.status = KeadaanBangun.Status.GAGAL;
                String pesan = e.getMessage();
                if (pesan == null && e.getCause() != null) pesan = e.getCause().toString();
                if (pesan == null) pesan = e.toString();
                StringBuilder rincianGalat = new StringBuilder();
                for (Throwable t = e; t != null; t = t.getCause()) {
                    if (rincianGalat.length() > 0) rincianGalat.append(" <- ");
                    rincianGalat.append(t.getClass().getName())
                            .append(": ").append(t.getMessage());
                    if (t.getCause() == t) break;
                }
                catatLogBangun(p, TeksUI.t("Build gagal: ") + rincianGalat);
                p.keadaan.pesan = KeadaanBangun.potongTengah(pesan, 8000)
                        + (p.keadaan.apkMentah != null
                                && !p.keadaan.apkMentah.isEmpty()
                                ? "\n\n" + TeksUI.t("APK mentah belum ditandatangani, jangan dipasang: ")
                                        + p.keadaan.apkMentah
                                : "")
                        + "\n\n" + TeksUI.t("Rincian: ")
                        + new File(new File(p.cfg.dirProyek, "bin"), "log-build.txt");
            }
            p.keadaan.selesaiPada = System.currentTimeMillis();
            simpan(this, p);
            bunyi = p.keadaan.status == KeadaanBangun.Status.GAGAL;
        } finally {
            p.sandiTandaTangan = "";
            selesaiPekerjaan(p, bunyi);
        }
    }

    private BangunLokal.Listener pendengar(final Pekerjaan p) {
        return new BangunLokal.Listener() {
            @Override public void onEvent(int type, String msg) {
                if (type == BangunLokal.PROGRESS) terimaKemajuan(p, msg);
            }
        };
    }

    /** Kemajuan tanda tangan juga masuk log-build.txt, bukan hanya layar. */
    private BangunLokal.Listener pendengarTandaTangan(final Pekerjaan p) {
        return new BangunLokal.Listener() {
            @Override public void onEvent(int type, String msg) {
                if (type == BangunLokal.PROGRESS) {
                    catatLogBangun(p, msg);
                    terimaKemajuan(p, msg);
                }
            }
        };
    }

    private void catatLogBangun(Pekerjaan p, String baris) {
        try {
            File bin = new File(p.cfg.dirProyek, "bin");
            bin.mkdirs();
            java.io.FileOutputStream out = new java.io.FileOutputStream(
                    new File(bin, "log-build.txt"), true);
            try {
                out.write((baris + "\n").getBytes("UTF-8"));
            } finally {
                out.close();
            }
        } catch (Throwable ignored) {
            // Log gagal ditulis tidak boleh menggagalkan tanda tangan.
        }
    }

    private void terimaKemajuan(Pekerjaan p, String pesan) {
        long sekarang = System.currentTimeMillis();
        boolean berubah = p.keadaan.terimaKemajuan(pesan, sekarang);
        // Jangan tulis SharedPreferences untuk tiap berkas: UI membaca
        // keadaan hidup dari memori, penyimpanan cukup saat tahap berubah
        // atau tiap lima detik untuk penyambungan ulang.
        if (berubah || sekarang - p.simpanTerakhir >= 5000L) {
            p.simpanTerakhir = sekarang;
            simpan(this, p);
        }
        if (berubah) perbaruiNotifikasi(p, p == aktif);
    }

    private void tandatanganiDanSelesai(Pekerjaan p, String p12, String sandi) throws Exception {
        p.token.periksa();
        p.keadaan.status = KeadaanBangun.Status.BERJALAN;
        p.keadaan.pindahTahap("tanda-tangan", TeksUI.t("Menandatangani APK..."),
                System.currentTimeMillis());
        perbaruiNotifikasi(p, p == aktif);
        String slug = namaFile(p.cfg.namaProyek, p.cfg.versi);
        String hasil = Penandatangan.tandatanganiSinkron(this, p.keadaan.apkMentah,
                new File(new File(p.cfg.dirProyek), "bin").getAbsolutePath(), slug,
                p.cfg.pisahAbi, p12 == null ? "" : p12, sandi == null ? "" : sandi,
                p.cfg.appsdk, p.cfg.antiTamper, p.cfg.dirProyek,
                pendengarTandaTangan(p), p.token);
        catatLogBangun(p, TeksUI.t("APK final tertanda tangan dan terverifikasi: ")
                + hasil);
        p.token.periksa();
        p.keadaan.apkHasil = hasil;
        p.keadaan.pindahTahap("selesai", TeksUI.t("Build selesai."),
                System.currentTimeMillis());
        p.keadaan.status = KeadaanBangun.Status.SELESAI;
        p.keadaan.selesaiPada = System.currentTimeMillis();
        p.keadaan.pesan = TeksUI.t("APK siap dipasang. APK sudah ditandatangani dan tersimpan. Tekan Pasang untuk memasang.");
        catatHistory(p);
        simpanSetelan(p);
        simpan(this, p);
    }

    private void selesaiPekerjaan(Pekerjaan p, boolean bunyi) {
        boolean adaBerikutnya;
        boolean adaAktifLain;
        synchronized (KUNCI) {
            if (aktif == p) aktif = null;
            adaAktifLain = aktif != null;
            adaBerikutnya = !ANTRE.isEmpty();
            rapikanAntreLocked();
            simpan(this, p);
        }
        if (bunyi) putarSuara(p.keadaan.status == KeadaanBangun.Status.SELESAI);
        if (adaAktifLain) {
            tampilkanNotifikasi(this, p, false);
            return;
        }
        if (adaBerikutnya) {
            tampilkanNotifikasi(this, p, false);
            jalankanBerikutnya();
        } else {
            handler.removeCallbacks(denyut);
            // Notifikasi hasil/menunggu tetap tinggal sampai dibuka pengguna.
            try { stopForeground(false); } catch (Throwable ignored) { }
            tampilkanNotifikasi(this, p, false);
            stopSelf();
        }
    }

    private void catatHistory(Pekerjaan p) {
        try {
            if (p.cfg.github) {
                if (PengaturanActivity.simpanHistoryGithub(this)) {
                    RiwayatBuild.tambah(this, RiwayatBuild.JENIS_GITHUB,
                            p.cfg.namaProyek, "berhasil", TeksUI.t("GitHub Actions"));
                }
            } else if (PengaturanActivity.simpanHistoryBangun(this)) {
                RiwayatBuild.tambah(this, RiwayatBuild.JENIS_PERANGKAT,
                        p.cfg.namaProyek, "berhasil", "perangkat");
            }
        } catch (Throwable ignored) { }
    }

    private void simpanSetelan(Pekerjaan p) {
        try {
            SetelanProyek.Setelan s = new SetelanProyek.Setelan();
            s.arsitekturTerpisah = p.cfg.pisahAbi;
            s.tandaTanganPribadi = p.cfg.tandaTanganPribadi;
            s.antiTamper = p.cfg.antiTamper;
            s.namaKeystore = p.cfg.namaKeystore == null ? "" : p.cfg.namaKeystore;
            s.appsdk = p.cfg.appsdk;
            SetelanProyek.tulis(new File(p.cfg.dirProyek), s, true);
        } catch (Throwable ignored) { }
    }

    private void putarSuara(boolean sukses) {
        try {
            boolean aktifBunyi = getSharedPreferences(PengaturanActivity.NAMA_PREF, MODE_PRIVATE)
                    .getBoolean(PengaturanActivity.KUNCI_BUNYI_BUILD, true);
            if (!aktifBunyi) return;
            final MediaPlayer mp = new MediaPlayer();
            AssetFileDescriptor afd = getAssets().openFd(
                    sukses ? "suara/build_sukses.mp3" : "suara/build_gagal.mp3");
            mp.setDataSource(afd.getFileDescriptor(), afd.getStartOffset(), afd.getLength());
            afd.close();
            mp.setOnCompletionListener(new MediaPlayer.OnCompletionListener() {
                @Override public void onCompletion(MediaPlayer m) { m.release(); }
            });
            mp.setOnErrorListener(new MediaPlayer.OnErrorListener() {
                @Override public boolean onError(MediaPlayer m, int what, int extra) {
                    m.release();
                    return true;
                }
            });
            mp.prepare();
            mp.start();
        } catch (Throwable ignored) { }
    }

    private static List<String> daftarKeystore(String folderSigning) {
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

    static String namaFile(String appname, String appver) {
        String n = appname == null ? "aplikasi" : appname.toLowerCase(java.util.Locale.US);
        n = n.replaceAll("\\s+", ".").replaceAll("[^a-zA-Z0-9.\\-_]", "")
                .replaceAll("\\.{2,}", ".").replaceAll("^\\.+", "")
                .replaceAll("\\.+$", "");
        if (n.isEmpty()) n = "aplikasi";
        String v = appver == null ? "1.0" : appver.replaceAll("\\s+", "")
                .replaceAll("[^a-zA-Z0-9.\\-_]", "")
                .replaceAll("\\.{2,}", ".")
                .replaceAll("^\\.+", "").replaceAll("\\.+$", "");
        if (v.isEmpty()) v = "1.0";
        return n + "-" + v;
    }

    private static void rapikanAntreLocked() {
        int posisi = 1;
        for (Pekerjaan p : ANTRE) {
            p.keadaan.posisiAntre = posisi++;
            if (p.keadaan.status != KeadaanBangun.Status.MEMBATALKAN) {
                p.keadaan.status = KeadaanBangun.Status.ANTRE;
            }
        }
    }

    // ------------------------------------------------------------ notifikasi

    private void perbaruiNotifikasi(Pekerjaan p, boolean latarDepan) {
        Notification notif = buatNotifikasi(this, p);
        if (latarDepan) {
            try {
                if (Build.VERSION.SDK_INT >= 29) {
                    startForeground(idNotifikasi(p.id), notif,
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC);
                } else {
                    startForeground(idNotifikasi(p.id), notif);
                }
                return;
            } catch (Throwable ignored) {
                // Izin/aturan perangkat dapat menolak FGS; build tetap jalan
                // dan notifikasi biasa dicoba di bawah.
            }
        }
        tampilkanNotifikasi(this, p, false);
    }

    private static void tampilkanNotifikasi(Context ctx, Pekerjaan p, boolean latarDepan) {
        buatKanal(ctx);
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (p.keadaan.status == KeadaanBangun.Status.GAGAL) {
            // Id terpisah supaya error benar-benar memberi tahu sekali,
            // bukan pembaruan diam notifikasi proses yang sama.
            nm.cancel(idNotifikasi(p.id));
            nm.notify(idNotifikasi(p.id) + 50000, buatNotifikasi(ctx, p));
        } else {
            nm.notify(idNotifikasi(p.id), buatNotifikasi(ctx, p));
        }
    }

    public static void hapusNotifikasi(Context ctx, String id) {
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm != null && id != null) {
            nm.cancel(idNotifikasi(id));
            nm.cancel(idNotifikasi(id) + 50000);
        }
    }

    private static int idNotifikasi(String id) {
        return NOTIF_DASAR + Math.abs(id == null ? 0 : id.hashCode() % 10000);
    }

    private static void buatKanal(Context ctx) {
        if (Build.VERSION.SDK_INT < 26) return;
        NotificationManager nm = (NotificationManager)
                ctx.getSystemService(Context.NOTIFICATION_SERVICE);
        if (nm == null) return;
        if (nm.getNotificationChannel(KANAL) == null) {
            NotificationChannel kanal = new NotificationChannel(KANAL,
                    TeksUI.t("Proses build"), NotificationManager.IMPORTANCE_LOW);
            kanal.setDescription(TeksUI.t("Kemajuan build APK di latar belakang"));
            nm.createNotificationChannel(kanal);
        }
        if (nm.getNotificationChannel(KANAL_GAGAL) == null) {
            NotificationChannel gagal = new NotificationChannel(KANAL_GAGAL,
                    TeksUI.t("Build gagal"), NotificationManager.IMPORTANCE_DEFAULT);
            gagal.setDescription(TeksUI.t("Kemajuan build APK di latar belakang"));
            nm.createNotificationChannel(gagal);
        }
    }

    private static Notification buatNotifikasi(Context ctx, Pekerjaan p) {
        KeadaanBangun k = p.keadaan;
        boolean gagal = k.status == KeadaanBangun.Status.GAGAL;
        String judul = (gagal ? TeksUI.t("Build gagal") + ": " : "")
                + k.namaProyek + " (" + KeadaanBangun.labelBahasa(k.tipe) + ")";
        String isi = k.teksStatus();
        if (gagal && k.pesan != null && !k.pesan.isEmpty()) {
            String ringkas = k.pesan.split("\\n")[0].trim();
            if (ringkas.length() > 300) ringkas = ringkas.substring(0, 300);
            if (!isi.contains(ringkas)) isi += "\n" + ringkas;
        }
        if (k.rincian != null && !k.rincian.isEmpty() && !isi.contains(k.rincian)) {
            isi += "\n" + k.rincian;
        }
        if (k.mulaiPada > 0L) {
            isi += "\n" + TeksUI.t("Waktu berjalan: ")
                    + KeadaanBangun.formatLama(k.lamaBerjalan(System.currentTimeMillis()));
        }

        Notification.Builder b;
        if (Build.VERSION.SDK_INT >= 26) b = new Notification.Builder(ctx, gagal ? KANAL_GAGAL : KANAL);
        else b = new Notification.Builder(ctx);
        b.setSmallIcon(R.drawable.icon)
                .setContentTitle(judul)
                .setContentText(isi.replace('\n', ' '))
                .setStyle(new Notification.BigTextStyle().bigText(isi))
                .setOngoing(k.aktif())
                .setAutoCancel(false)
                .setOnlyAlertOnce(true)
                .setContentIntent(PendingIntent.getActivity(ctx, idNotifikasi(p.id),
                        intentProses(ctx, p.id, p.cfg.dirProyek), benderaPending()));

        if (k.aktif()) {
            b.setProgress(k.totalLangkah(), k.nomorLangkah(), false);
            Intent buka = intentProses(ctx, p.id, p.cfg.dirProyek);
            b.addAction(android.R.drawable.ic_menu_view, TeksUI.t("Buka"),
                    PendingIntent.getActivity(ctx, idNotifikasi(p.id) + 20000,
                            buka, benderaPending()));
            Intent batal = new Intent(ctx, LayananBangun.class);
            batal.setAction(AKSI_BATAL);
            batal.putExtra(EXTRA_ID, p.id);
            PendingIntent batalIntent = Build.VERSION.SDK_INT >= 26
                    ? PendingIntent.getForegroundService(ctx, idNotifikasi(p.id) + 30000,
                            batal, benderaPending())
                    : PendingIntent.getService(ctx, idNotifikasi(p.id) + 30000,
                            batal, benderaPending());
            b.addAction(android.R.drawable.ic_menu_close_clear_cancel,
                    TeksUI.t("Batalkan build"), batalIntent);
        } else if (gagal) {
            b.addAction(android.R.drawable.ic_menu_view, TeksUI.t("Buka"),
                    PendingIntent.getActivity(ctx, idNotifikasi(p.id) + 20000,
                            intentProses(ctx, p.id, p.cfg.dirProyek), benderaPending()));
            if (!p.cfg.tandaTanganPribadi) {
                Intent ulangi = new Intent(ctx, LayananBangun.class);
                ulangi.setAction(AKSI_ULANGI);
                ulangi.putExtra(EXTRA_ID, p.id);
                PendingIntent ulangiIntent = Build.VERSION.SDK_INT >= 26
                        ? PendingIntent.getForegroundService(ctx, idNotifikasi(p.id) + 40000,
                                ulangi, benderaPending())
                        : PendingIntent.getService(ctx, idNotifikasi(p.id) + 40000,
                                ulangi, benderaPending());
                b.addAction(android.R.drawable.ic_menu_rotate, TeksUI.t("Coba lagi"),
                        ulangiIntent);
            }
        }
        return b.build();
    }

    private static int benderaPending() {
        int flags = PendingIntent.FLAG_UPDATE_CURRENT;
        if (Build.VERSION.SDK_INT >= 23) flags |= PendingIntent.FLAG_IMMUTABLE;
        return flags;
    }

    // ------------------------------------------------------------ penyimpanan

    private static SharedPreferences pref(Context ctx) {
        return ctx.getSharedPreferences(PREF, Context.MODE_PRIVATE);
    }

    private static synchronized void simpan(Context ctx, Pekerjaan p) {
        try {
            String a = "b." + p.id + ".";
            SharedPreferences.Editor e = pref(ctx).edit();
            e.putString(a + "dir", p.cfg.dirProyek);
            e.putString(a + "nama", p.cfg.namaProyek);
            e.putString(a + "paket", p.cfg.namaPaket);
            e.putString(a + "versi", p.cfg.versi);
            e.putString(a + "tipe", p.cfg.tipe);
            e.putBoolean(a + "github", p.cfg.github);
            e.putBoolean(a + "pisah", p.cfg.pisahAbi);
            e.putBoolean(a + "pribadi", p.cfg.tandaTanganPribadi);
            e.putBoolean(a + "antitamper", p.cfg.antiTamper);
            e.putString(a + "keystore", p.cfg.namaKeystore);
            e.putString(a + "foldersigning", p.cfg.folderSigning);
            e.putInt(a + "appsdk", p.cfg.appsdk);
            e.putString(a + "status", p.keadaan.status.name());
            e.putInt(a + "tahap", p.keadaan.indeksTahap);
            e.putString(a + "rincian", p.keadaan.rincian);
            e.putString(a + "pesan", p.keadaan.pesan);
            e.putString(a + "log", p.keadaan.logTerakhir);
            e.putString(a + "mentah", p.keadaan.apkMentah);
            e.putString(a + "hasil", p.keadaan.apkHasil);
            e.putLong(a + "dibuat", p.keadaan.dibuatPada);
            e.putLong(a + "mulai", p.keadaan.mulaiPada);
            e.putLong(a + "selesai", p.keadaan.selesaiPada);
            e.putLong(a + "tahapmulai", p.keadaan.tahapMulaiPada);
            e.putString("terakhir." + Math.abs(p.cfg.dirProyek.hashCode()), p.id);
            e.apply();
        } catch (Throwable ignored) { }
    }

    private static Pekerjaan muat(Context ctx, String id) {
        if (id == null) return null;
        synchronized (KUNCI) {
            if (SEMUA.containsKey(id)) return SEMUA.get(id);
        }
        SharedPreferences sp = pref(ctx);
        String a = "b." + id + ".";
        String dir = sp.getString(a + "dir", null);
        if (dir == null) return null;
        Konfigurasi cfg = new Konfigurasi();
        cfg.dirProyek = dir;
        cfg.namaProyek = sp.getString(a + "nama", "");
        cfg.namaPaket = sp.getString(a + "paket", "");
        cfg.versi = sp.getString(a + "versi", "1.0");
        cfg.tipe = sp.getString(a + "tipe", "java");
        cfg.github = sp.getBoolean(a + "github", false);
        cfg.pisahAbi = sp.getBoolean(a + "pisah", false);
        cfg.tandaTanganPribadi = sp.getBoolean(a + "pribadi", false);
        cfg.antiTamper = sp.getBoolean(a + "antitamper", false);
        cfg.namaKeystore = sp.getString(a + "keystore", "");
        cfg.folderSigning = sp.getString(a + "foldersigning", "");
        cfg.appsdk = sp.getInt(a + "appsdk", 21);
        KeadaanBangun k = new KeadaanBangun(id, dir, cfg.namaProyek, cfg.tipe,
                cfg.github ? KeadaanBangun.Mode.GITHUB : KeadaanBangun.Mode.PERANGKAT,
                sp.getLong(a + "dibuat", System.currentTimeMillis()));
        try {
            k.status = KeadaanBangun.Status.valueOf(sp.getString(a + "status", "TERPUTUS"));
        } catch (Throwable ignored) {
            k.status = KeadaanBangun.Status.TERPUTUS;
        }
        // Proses aplikasi baru tidak memiliki thread compiler lama.
        if (k.status == KeadaanBangun.Status.ANTRE
                || k.status == KeadaanBangun.Status.BERJALAN
                || k.status == KeadaanBangun.Status.MEMBATALKAN) {
            k.status = KeadaanBangun.Status.TERPUTUS;
            k.selesaiPada = System.currentTimeMillis();
            k.pesan = TeksUI.t("Proses build terputus karena aplikasi berhenti. Tahap terakhir tetap tercatat; jalankan build lagi.");
        }
        k.indeksTahap = Math.max(0, Math.min(k.tahap.size() - 1, sp.getInt(a + "tahap", 0)));
        k.rincian = sp.getString(a + "rincian", "");
        if (k.pesan == null || k.pesan.isEmpty()) k.pesan = sp.getString(a + "pesan", "");
        k.logTerakhir = sp.getString(a + "log", "");
        k.apkMentah = sp.getString(a + "mentah", "");
        k.apkHasil = sp.getString(a + "hasil", "");
        k.mulaiPada = sp.getLong(a + "mulai", 0L);
        if (k.selesaiPada == 0L) k.selesaiPada = sp.getLong(a + "selesai", 0L);
        k.tahapMulaiPada = sp.getLong(a + "tahapmulai", 0L);
        Pekerjaan p = new Pekerjaan(id, cfg, k);
        synchronized (KUNCI) { SEMUA.put(id, p); }
        simpan(ctx, p);
        return p;
    }

    private static Pekerjaan muatTerakhir(Context ctx, String dirProyek) {
        String id = pref(ctx).getString(
                "terakhir." + Math.abs(dirProyek.hashCode()), null);
        return muat(ctx, id);
    }

    private static List<Pekerjaan> muatSemua(Context ctx) {
        List<Pekerjaan> hasil = new ArrayList<Pekerjaan>();
        Map<String, ?> semua = pref(ctx).getAll();
        for (String kunci : semua.keySet()) {
            if (kunci.startsWith("b.") && kunci.endsWith(".dir")) {
                String id = kunci.substring(2, kunci.length() - 4);
                Pekerjaan p = muat(ctx, id);
                if (p != null) hasil.add(p);
            }
        }
        return hasil;
    }
}
