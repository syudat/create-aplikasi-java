import com.androlua.KeadaanBangun;

public class UjiKeadaanBangun {
    private static void cek(boolean kondisi, String pesan) {
        if (!kondisi) throw new AssertionError(pesan);
    }

    private static KeadaanBangun buat(String tipe) {
        return new KeadaanBangun("uji-" + tipe, "/tmp/" + tipe, "Contoh " + tipe,
                tipe, KeadaanBangun.Mode.PERANGKAT, 1000L);
    }

    public static void main(String[] args) throws Exception {
        String[] tipe = {"java", "html", "situs", "kotlin", "compose", "python"};
        int[] total = {11, 11, 11, 12, 12, 12};
        for (int i = 0; i < tipe.length; i++) {
            KeadaanBangun k = buat(tipe[i]);
            cek(k.totalLangkah() == total[i], tipe[i] + " total " + k.totalLangkah());
            cek(k.teksLangkah().startsWith("Langkah 1 dari " + total[i] + ":"),
                    tipe[i] + " langkah awal " + k.teksLangkah());
            cek(k.terimaKemajuan("Mengompilasi XML dan resource: 9 berkas (aapt2)...", 2000L),
                    tipe[i] + " XML tidak terpetakan");
            cek(k.nomorLangkah() == 3, tipe[i] + " XML bukan langkah 3");
            cek(k.rincian.contains("9 berkas"), tipe[i] + " hitungan XML hilang");
        }

        KeadaanBangun compose = buat("compose");
        compose.terimaKemajuan("Menyiapkan compiler Kotlin + plugin Compose (kotlinc 1.9.24 + Compose 1.5.14)...", 2000L);
        cek(compose.nomorLangkah() == 5, "Compose siapkan compiler");
        compose.terimaKemajuan("Mengompilasi 37 berkas .java (ECJ)...", 3000L);
        cek(compose.nomorLangkah() == 6 && compose.rincian.contains("37 berkas"),
                "Compose ECJ");
        compose.terimaKemajuan("Mengompilasi 4 berkas .kt (kotlinc + plugin Compose)...", 4000L);
        cek(compose.nomorLangkah() == 7 && compose.rincian.contains("4 berkas"),
                "Compose kotlinc");
        compose.terimaKemajuan("Mengompilasi DEX (D8) dari 9570 berkas .class...", 5000L);
        cek(compose.nomorLangkah() == 8 && compose.rincian.contains("9570 berkas"),
                "Compose DEX");
        compose.terimaKemajuan("Merakit APK: menggabungkan 9 berkas DEX (123 bita)...", 6000L);
        cek(compose.nomorLangkah() == 9, "Compose rakit");
        // Pesan lama yang datang terlambat tidak boleh memundurkan langkah.
        compose.terimaKemajuan("Mengompilasi 37 berkas .java (ECJ)...", 7000L);
        cek(compose.nomorLangkah() == 9, "Langkah mundur");

        KeadaanBangun python = buat("python");
        python.terimaKemajuan("Mengompilasi DEX (R8) dari 34 berkas .class...", 2000L);
        cek(python.nomorLangkah() == 7, "Python DEX");
        python.terimaKemajuan("Menyiapkan runtime Python (Chaquopy)...", 3000L);
        cek(python.nomorLangkah() == 8, "Python runtime");

        KeadaanBangun github = new KeadaanBangun("uji-github", "/tmp/github",
                "Contoh", "compose", KeadaanBangun.Mode.GITHUB, 1000L);
        cek(github.totalLangkah() == 9, "GitHub total");
        github.terimaKemajuan("Mengunggah MainActivity.kt (3/12)", 2000L);
        cek(github.nomorLangkah() == 4 && github.rincian.contains("3/12"),
                "GitHub unggah");

        KeadaanBangun antre = buat("java");
        antre.posisiAntre = 2;
        cek(antre.teksStatus().contains("Posisi antre 2"), "Status antre");
        antre.status = KeadaanBangun.Status.MENUNGGU_TANDA_TANGAN;
        cek(antre.aktif(), "Menunggu tanda tangan harus aktif");
        antre.status = KeadaanBangun.Status.DIBATALKAN;
        cek(!antre.aktif(), "Dibatalkan tidak aktif");

        KeadaanBangun.TokenBatal token = new KeadaanBangun.TokenBatal();
        Process proses = new ProcessBuilder("sleep", "30").start();
        token.catatProses(proses);
        token.batalkan();
        cek(token.dibatalkan(), "Token batal");
        cek(proses.waitFor() != 0 || !proses.isAlive(), "Proses tidak dihentikan");
        boolean dilempar = false;
        try {
            token.periksa();
        } catch (KeadaanBangun.DibatalkanException e) {
            dilempar = true;
        }
        cek(dilempar, "Token tidak melempar DibatalkanException");

        StringBuilder besar = new StringBuilder();
        for (int i = 0; i < 20000; i++) besar.append("baris error ").append(i).append('\n');
        String dipotong = KeadaanBangun.potongTengah(besar.toString(), 4000);
        cek(dipotong.length() <= 4000, "Log tidak dibatasi");
        cek(dipotong.contains("baris error 0"), "Awal log hilang");
        cek(dipotong.contains("baris error 19999"), "Error akhir hilang");
        KeadaanBangun gagal = buat("compose");
        gagal.status = KeadaanBangun.Status.GAGAL;
        gagal.pesan = besar.toString();
        cek(gagal.ringkasan(10000L).length() < 6000, "Ringkasan gagal terlalu besar");
        cek(!gagal.aktif(), "Gagal tidak boleh mengunci sebagai aktif");

        System.out.println("UJI_KEADAAN_BANGUN_OK");
    }
}
