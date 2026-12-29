#!/usr/bin/env python3
"""Bangun app/src/main/assets/alat/host-python.jar dari sumber di src/.

Jar ini hanya berisi kelas host minimal untuk APK hasil Python bersih
(struktur Lite): android.content.FileProvider (dideklarasikan manifest
template) dan app.perisai.Perisai/PerisaiAplikasi (anti tamper).
PerisaiAplikasi di sini mewarisi android.app.Application langsung, BUKAN
Aplikasi milik Plus, supaya hasil Python tidak membawa kerangka Plus.

Jalankan dari akar repo: python3 tools/host-python/buat-host-python.py
Butuh JDK (javac) dan app/src/main/assets/alat/android-full.jar.
"""
import os
import subprocess
import sys
import tempfile
import zipfile

AKAR = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
SRC = os.path.join(AKAR, "tools", "host-python", "src")
ANDROID_JAR = os.path.join(AKAR, "app", "src", "main", "assets", "alat", "android-full.jar")
KELUAR = os.path.join(AKAR, "app", "src", "main", "assets", "alat", "host-python.jar")
SUMBER = [
    os.path.join(SRC, "android", "content", "FileProvider.java"),
    os.path.join(SRC, "app", "perisai", "Perisai.java"),
    os.path.join(SRC, "app", "perisai", "PerisaiAplikasi.java"),
    os.path.join(SRC, "app", "perisai", "LayarPerisaiActivity.java"),
]


def main():
    javac = os.environ.get("JAVAC", "javac")
    with tempfile.TemporaryDirectory() as tmp:
        kelas = os.path.join(tmp, "classes")
        os.makedirs(kelas)
        subprocess.run(
            [javac, "-source", "8", "-target", "8", "-encoding", "UTF-8",
             "-cp", ANDROID_JAR, "-d", kelas] + SUMBER,
            check=True)
        berkas = []
        for akar, _dir, nama in os.walk(kelas):
            for n in nama:
                if n.endswith(".class"):
                    penuh = os.path.join(akar, n)
                    berkas.append((os.path.relpath(penuh, kelas), penuh))
        berkas.sort()
        with zipfile.ZipFile(KELUAR, "w", zipfile.ZIP_DEFLATED) as z:
            for rel, penuh in berkas:
                info = zipfile.ZipInfo(rel.replace(os.sep, "/"),
                                       date_time=(1980, 2, 1, 0, 0, 0))
                info.compress_type = zipfile.ZIP_DEFLATED
                info.external_attr = 0o644 << 16
                with open(penuh, "rb") as f:
                    z.writestr(info, f.read())
    print(KELUAR, os.path.getsize(KELUAR), "byte")
    return 0


if __name__ == "__main__":
    sys.exit(main())
