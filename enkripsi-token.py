#!/usr/bin/env python3
import os
import re
import sys

NAMA_PLACEHOLDER = "https://github.com/syudat/nama-repo"


def cari_berkas(dasar, nama):
    for akar, folder, berkas in os.walk(dasar):
        if "build" in akar.split(os.sep):
            continue
        if nama in berkas:
            return os.path.join(akar, nama)
    return None


def main():
    dasar = os.path.dirname(os.path.abspath(__file__))
    jalan_kunci = os.path.join(dasar, "app", "src", "main", "assets", "kunci")
    jalan_token = cari_berkas(dasar, "TokenPembaruan.kt")
    if jalan_token is None:
        jalan_token = cari_berkas(dasar, "TokenPembaruan.java")
    if jalan_token is None:
        print("token pembaruan tidak ditemukan, dilewati.")
        return 0
    if not os.path.isfile(jalan_kunci):
        print("Gagal: berkas kunci tidak ditemukan:", jalan_kunci)
        return 1
    with open(jalan_kunci, "rb") as f:
        kunci = f.read().decode("utf-8").strip().encode("utf-8")
    if len(kunci) == 0:
        print("Gagal: berkas kunci kosong.")
        return 1
    isi = open(jalan_token, encoding="utf-8").read()
    pola = re.compile(r'((?:TOKEN_GITHUB|TAUTAN_REPO)\s*=\s*")([^"]*)(")')
    diubah = [0]

    def ganti(cocok):
        nama = cocok.group(1)
        nilai = cocok.group(2)
        akhir = cocok.group(3)
        if nilai == "" or nilai.startswith("X:") or nilai == NAMA_PLACEHOLDER:
            return cocok.group(0)
        data = nilai.encode("utf-8")
        hasil = bytes(b ^ kunci[i % len(kunci)] for i, b in enumerate(data))
        diubah[0] += 1
        return nama + "X:" + hasil.hex() + akhir

    baru = pola.sub(ganti, isi)
    if diubah[0] == 0:
        print("Tidak ada nilai baru untuk dienkripsi (kosong, placeholder, atau sudah terenkripsi).")
        return 0
    open(jalan_token, "w", encoding="utf-8").write(baru)
    print("Selesai. Nilai dienkripsi:", diubah[0])
    return 0


if __name__ == "__main__":
    sys.exit(main())
