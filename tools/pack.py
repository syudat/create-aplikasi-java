#!/usr/bin/env python3
"""Menyiapkan proyek Gradle untuk membangun APK dari satu proyek Pembuat Aplikasi.

Pemakaian: pack.py SLUG FOLDER_PROYEK_GRADLE [FOLDER_REPO]
Membaca  : <repo>/proyek/SLUG/init.lua  (+ semua file proyek)
Mengubah : app/build.gradle, AndroidManifest.xml, app/src/main/assets
"""
import os
import re
import secrets
import shutil
import subprocess
import sys
import tempfile
import xml.etree.ElementTree as ET
from pathlib import Path
from xml.sax.saxutils import escape, quoteattr

MAGIC = b"AES1"


def _openssl(mode, data, key, iv):
    with tempfile.TemporaryDirectory() as td:
        fin, fout = Path(td) / "in", Path(td) / "out"
        fin.write_bytes(data)
        subprocess.run(
            ["openssl", "enc", "-aes-256-cbc", mode, "-K", key.hex(), "-iv", iv.hex(),
             "-nosalt", "-in", str(fin), "-out", str(fout)],
            check=True, capture_output=True,
        )
        return fout.read_bytes()


def enkripsi(data, key):
    """AES-256-CBC, IV acak per berkas, awalan 4 byte 'AES1' (cocok dengan Kripto.java)."""
    iv = secrets.token_bytes(16)
    return MAGIC + iv + _openssl("-e", data, key, iv)


def dekripsi(data, key):
    if data[:4] != MAGIC:
        return data
    iv, ct = data[4:20], data[20:]
    return _openssl("-d", ct, key, iv)


def terenkripsi(data):
    return data[:4] == MAGIC


# ------------------------------------------------------------ validasi res/
# Aturan resource Android (aapt2) — diperiksa SEBELUM penyalinan supaya
# build di GitHub Actions gagal cepat dengan pesan yang jelas, bukan gagal
# belakangan di Gradle dengan pesan yang sulit dibaca.
KATA_KUNCI_JAVA = {
    "abstract", "assert", "boolean", "break", "byte", "case", "catch", "char",
    "class", "const", "continue", "default", "do", "double", "else", "enum",
    "extends", "final", "finally", "float", "for", "goto", "if", "implements",
    "import", "instanceof", "int", "interface", "long", "native", "new",
    "package", "private", "protected", "public", "return", "short", "static",
    "strictfp", "super", "switch", "synchronized", "this", "throw", "throws",
    "transient", "try", "void", "volatile", "while", "true", "false", "null",
    "var", "record", "sealed", "permits", "yield",
}
_EKSTENSI_GAMBAR = {".png", ".webp", ".jpg", ".jpeg", ".gif", ".xml"}
_NAMA_RES = re.compile(r"^[a-z_][a-z0-9_.]*$")


def _saran_nama(nama):
    saran = re.sub(r"[^a-z0-9_.]+", "_", nama.lower().replace(" ", "_").replace("-", "_"))
    saran = re.sub(r"_+", "_", saran).strip("._")
    if not saran or not re.match(r"[a-z_]", saran):
        saran = "berkas_" + saran
    return saran


def _cek_magic(nama, data, rel):
    """Kembalikan pesan kesalahan atau None bila magic bytes cocok."""
    if len(data) == 0:
        return "berkas gambar kosong (0 byte)"
    if nama.endswith(".9.png"):
        if data[:4] != b"\x89PNG":
            return "bukan berkas PNG yang sah (magic bytes tidak cocok)"
        return None
    akhir = Path(nama).suffix
    if akhir == ".png":
        if data[:4] != b"\x89PNG":
            return "bukan berkas PNG yang sah (magic bytes tidak cocok)"
    elif akhir in (".jpg", ".jpeg"):
        if data[:3] != b"\xff\xd8\xff":
            return "bukan berkas JPEG yang sah (magic bytes tidak cocok)"
    elif akhir == ".webp":
        if not (data[:4] == b"RIFF" and len(data) >= 12 and data[8:12] == b"WEBP"):
            return "bukan berkas WebP yang sah (magic bytes tidak cocok)"
    elif akhir == ".gif":
        if data[:4] != b"GIF8":
            return "bukan berkas GIF yang sah (magic bytes tidak cocok)"
    return None


def _cek_xml(data, rel):
    if len(data) == 0:
        return "berkas XML kosong (0 byte)"
    try:
        ET.fromstring(data)
    except ET.ParseError as e:
        return "XML tidak valid (%s)" % e
    return None


def periksa_res(proj):
    """Validasi app/src/main/res/ proyek sebelum disalin ke tree Gradle.

    Hanya memeriksa folder res/ di struktur baru (app/src/main/res/) karena
    hanya itu yang disalin ke tree Gradle; res/ lama di root proyek masuk
    ke assets dan tidak memengaruhi build. Bila ada pelanggaran, mencetak
    ringkasan + rincian berbahasa Indonesia lalu SystemExit (gagal cepat,
    sebelum penyalinan dan sebelum build.gradle/manifest diubah).
    """
    res_dir = proj / "app" / "src" / "main" / "res"
    if not res_dir.is_dir():
        return
    masalah = []  # (rel_tampil, sebab, perbaikan)

    def tambah(rel, sebab, perbaikan):
        masalah.append(("res/" + str(rel), sebab, perbaikan))

    berkas = sorted(p for p in res_dir.rglob("*") if p.is_file())
    # (e) duplikat: nama dasar sama + ekstensi berbeda dalam SATU folder
    _kelompok = {}
    for p in berkas:
        rel = p.relative_to(res_dir)
        if len(rel.parts) >= 2:
            dasar = rel.parts[-1].split(".")[0]
            _kelompok.setdefault((rel.parts[0], dasar), []).append(rel)
    for (_folder, dasar), daftar in sorted(_kelompok.items()):
        if len(daftar) > 1:
            nama_nama = ", ".join("res/" + str(d) for d in daftar)
            tambah(daftar[0],
                   "nama dasar %r dipakai oleh %d berkas dalam folder %s yang sama (%s) — "
                   "nama resource hasil (R.%s.%s) akan bentrok" % (
                       dasar, len(daftar), _folder, nama_nama, _folder.split("-")[0], dasar),
                   "hapus salah satunya, atau gabungkan jadi satu berkas (mis. hanya %s)" % daftar[0].name)

    for p in berkas:
        rel = p.relative_to(res_dir)
        tampil = "res/" + str(rel)
        if len(rel.parts) == 1:
            tambah(rel, "berkas langsung di res/ — berkas resource harus berada di dalam "
                   "folder tipe (drawable/, layout/, values/, ...)",
                   "pindahkan berkas ke folder tipenya, mis. res/drawable/%s" % rel.parts[0])
            continue
        folder, nama = rel.parts[0], rel.parts[-1]
        tipe = folder.split("-")[0]  # drawable-hdpi -> drawable
        # (d) tidak boleh ada subfolder di folder resource (semua tipe datar)
        if len(rel.parts) > 2:
            tambah(rel, "subfolder %r di dalam %s/ tidak diizinkan — semua folder resource "
                   "Android harus datar (tanpa subfolder)" % (rel.parts[1], folder),
                   "pindahkan %s langsung ke %s/ (atau ke folder qualifier seperti %s-hdpi/)"
                   % (nama, folder, folder))
            continue
        dasar = nama.split(".")[0]
        # (f) bukan kata kunci Java (nama resource menjadi pengenal di R.java)
        if dasar in KATA_KUNCI_JAVA:
            tambah(rel, "nama dasar %r adalah kata kunci Java — tidak bisa menjadi "
                   "nama resource di R.java" % dasar,
                   "ganti nama dasarnya, mis. %r" % _saran_nama("x_" + nama))
            continue
        # (a) nama berkas (di luar values/) hanya [a-z0-9_.], diawali huruf/_
        if tipe != "values" and not _NAMA_RES.fullmatch(nama):
            tambah(rel, "nama berkas tidak valid: hanya huruf kecil (a-z), angka, garis bawah, "
                   "dan titik; diawali huruf atau _; tanpa spasi, huruf besar, atau tanda hubung",
                   "ganti namanya menjadi %r" % _saran_nama(nama))
            continue
        akhir = Path(nama).suffix
        # (b) drawable/mipmap: hanya ekstensi gambar yang didukung
        if tipe in ("drawable", "mipmap"):
            if "." not in nama:
                tambah(rel, "berkas di drawable/mipmap tanpa ekstensi — aapt2 butuh ekstensi "
                       "untuk menentukan jenis gambar",
                       "beri ekstensi yang sesuai, mis. %s.png" % nama)
                continue
            if not (nama.endswith(".9.png") or akhir in _EKSTENSI_GAMBAR):
                tambah(rel, "ekstensi %r tidak didukung di drawable/mipmap — yang diterima "
                       "hanya .png, .webp, .jpg, .jpeg, .gif, .9.png, dan .xml "
                       "(ditolak: .svg, .bmp, .ico, .tiff, dan tanpa ekstensi)" % akhir,
                       "ubah berkas ke PNG/WebP/JPEG (mis. %s.png)" % dasar)
                continue
        # layout/xml/values hanya boleh .xml
        elif tipe in ("layout", "xml", "values"):
            if akhir != ".xml":
                tambah(rel, "berkas di %s/ harus berformat .xml" % folder,
                       "pindahkan berkas non-XML keluar dari %s/, atau ubah ke .xml" % folder)
                continue
        try:
            data = p.read_bytes()
        except OSError as e:
            tambah(rel, "berkas tidak bisa dibaca (%s)" % e,
                   "periksa izin/keberadaan berkasnya lalu coba lagi")
            continue
        # (c) gambar bukan 0 byte + magic bytes cocok; XML harus valid
        if tipe in ("drawable", "mipmap"):
            if akhir == ".xml":
                salah = _cek_xml(data, rel)
            else:
                salah = _cek_magic(nama, data, rel)
            if salah:
                tambah(rel, salah,
                       "ganti dengan berkas gambar yang utuh (ekspor ulang dari editor gambar); "
                       "jangan ganti nama berkas gambar yang rusak")
        elif tipe in ("layout", "xml", "values"):
            salah = _cek_xml(data, rel)
            if salah:
                tambah(rel, salah,
                       "perbaiki isi XML-nya (pastikan tag tertutup dan tidak ada karakter liar)")

    if masalah:
        baris = ["Validasi resource GAGAL: %d masalah di app/src/main/res/ — "
                 "build dihentikan sebelum penyalinan." % len(masalah)]
        for rel, sebab, perbaikan in masalah:
            baris.append("  - %s: %s. Perbaiki: %s." % (rel, sebab, perbaikan))
        sys.exit("\n".join(baris))
    print("Validasi resource: OK (%d berkas res diperiksa)." % len(berkas))

slug = sys.argv[1]
gradle_dir = Path(sys.argv[2]).resolve()
repo_dir = Path(sys.argv[3]).resolve() if len(sys.argv) > 3 else Path.cwd()

if not re.fullmatch(r"[A-Za-z0-9_.]+", slug):
    sys.exit("Slug tidak valid: %r" % slug)

proj = repo_dir / "proyek" / slug
if not (proj / "init.lua").is_file():
    sys.exit("init.lua tidak ditemukan di %s" % proj)

periksa_res(proj)

init = (proj / "init.lua").read_text(encoding="utf-8")
init_nocomment = re.sub(r"--[^\n]*", "", init)


def lua_str(key, default):
    m = re.search(r'(?m)^\s*%s\s*=\s*"((?:[^"\\]|\\.)*)"' % key, init_nocomment)
    if not m:
        return default
    return re.sub(r"\\(.)", lambda x: {"n": "\n"}.get(x.group(1), x.group(1)), m.group(1))


def lua_int(key, default):
    m = re.search(r"(?m)^\s*%s\s*=\s*(\d+)" % key, init_nocomment)
    return int(m.group(1)) if m else default


def lua_bool(key, default):
    m = re.search(r"(?m)^\s*%s\s*=\s*(true|false)" % key, init_nocomment)
    return m.group(1) == "true" if m else default


appname = lua_str("appname", slug)
appver = lua_str("appver", "1.0")
package = lua_str("packagename", slug)
appcode = lua_int("appcode", 1)
min_sdk = max(21, lua_int("appsdk", 21))
target_sdk = min(36, lua_int("targetsdk", 34))
tipe = lua_str("tipe", "java")
split_abi = lua_bool("split_abi", False)
if tipe == "python":
    min_sdk = max(24, min_sdk)
if target_sdk < min_sdk:
    target_sdk = min_sdk
if not re.fullmatch(r"[a-z][a-z0-9_]*(\.[a-z][a-z0-9_]*)+", package):
    sys.exit("Nama paket tidak valid: %r" % package)
MAIN_ACTIVITY = package + ".MainActivity"

display = proj / "app" / "src" / "main" / "AndroidManifest.xml"
if not display.is_file():
    display = proj / "AndroidManifest.xml"
perms = []
extra_components = ""
if display.is_file():
    xml = display.read_text(encoding="utf-8")
    perms = list(dict.fromkeys(
        n[len("android.permission."):] if n.startswith("android.permission.") else n
        for n in re.findall(r'<uses-permission\s+android:name="([^"]+)"', xml)))
    bagian = []
    for blok in re.findall(r"<service\b[^>]*?(?:/\s*>|>.*?</service>)", xml, re.S):
        akses = "AccessibilityService" in blok or "BIND_ACCESSIBILITY_SERVICE" in blok
        if akses and "ACCESSIBILITY_SERVICE" not in perms:
            continue
        bagian.append(blok)
    for tag in ("activity", "receiver", "provider"):
        for blok in re.findall(r"<%s\b[^>]*?(?:/\s*>|>.*?</%s>)" % (tag, tag), xml, re.S):
            m = re.search(r'android:name="([^"]+)"', blok)
            nama = m.group(1) if m else ""
            penuh = package + nama if nama.startswith(".") else (
                nama if "." in nama else package + "." + nama)
            if tag == "activity" and penuh == MAIN_ACTIVITY:
                continue
            if nama in ("android.content.FileProvider",
                        "android.support.v4.content.FileProvider",
                        "androidx.core.content.FileProvider"):
                continue
            bagian.append(blok)
    extra_components = "\n".join(bagian)
else:
    m = re.search(r"user_permission\s*=\s*\{(.*?)\}", init_nocomment, re.S)
    if m:
        perms = re.findall(r'"([A-Za-z0-9_.]+)"', m.group(1))

print("Aplikasi : %s" % appname)
print("Paket    : %s" % package)
print("Tipe     : %s" % tipe)
print("Versi    : %s (kode %d)" % (appver, appcode))
print("SDK      : min %d / target %d" % (min_sdk, target_sdk))

# ------------------------------------------------------------ proyek mandiri
# APK hasil online bersih sama seperti build di perangkat: proyek
# Gradle mandiri namespace paket proyek, R8 shrink/obfuscate, tanpa
# source/kerangka Plus, panduan, kuncilua, atau androlua.
out = gradle_dir.resolve()
# Pengaman: folder keluaran harus folder khusus hasil-proyek, bukan
# akar repo/home/drive. Menolak menghapus folder penting.
if out.name != "hasil-proyek" or out.parent == out or len(out.parts) < 3:
    raise SystemExit("Folder keluaran pack.py harus bernama hasil-proyek: %s" % out)
if (out / ".git").exists() or (out / "app" / "src" / "main" / "assets" / "alat").exists():
    raise SystemExit("Folder keluaran pack.py tampak seperti repo Plus, ditolak: %s" % out)
if out.exists():
    shutil.rmtree(out)
main = out / "app" / "src" / "main"
main.mkdir(parents=True)

def salin_pohon(asal, tujuan, ubah_r=False):
    if not asal.is_dir():
        return
    for f in sorted(asal.rglob("*")):
        if f.is_dir():
            continue
        rel = f.relative_to(asal)
        if rel.parts and rel.parts[0] in ("bin", "build", ".git", ".gradle"):
            continue
        t = tujuan / rel
        t.parent.mkdir(parents=True, exist_ok=True)
        if ubah_r and f.suffix in (".java", ".kt"):
            isi = f.read_text(encoding="utf-8", errors="replace")
            isi = isi.replace("import com.androlua.R;", "import %s.R;" % package)
            isi = isi.replace("import com.androlua.R\n", "import %s.R\n" % package)
            isi = isi.replace("com.androlua.R.", package + ".R.")
            t.write_text(isi, encoding="utf-8")
        else:
            shutil.copy2(f, t)

salin_pohon(proj / "app" / "src" / "main" / "java", main / "java", ubah_r=True)
salin_pohon(proj / "app" / "src" / "main" / "kotlin", main / "java", ubah_r=True)
salin_pohon(proj / "app" / "src" / "main" / "res", main / "res")
salin_pohon(proj / "app" / "src" / "main" / "assets", main / "assets")
salin_pohon(proj / "app" / "src" / "main" / "jniLibs", main / "jniLibs")
if tipe == "python":
    salin_pohon(proj / "app" / "src" / "main" / "python", main / "python")
# Berkas root legacy yang memang aset pengguna.
for f in sorted(proj.iterdir()):
    if f.is_file() and f.name not in (
            "init.lua", "settings.gradle", "build.gradle", "gradle.properties",
            "local.properties", "README.txt", "README.md", "AndroidManifest.xml") \
            and f.suffix not in (".java", ".kt", ".py"):
        t = main / "assets" / f.name
        t.parent.mkdir(parents=True, exist_ok=True)
        if not t.exists():
            shutil.copy2(f, t)

# Stub resource bersih bila proyek tidak menyediakannya.
res = main / "res"
(res / "xml").mkdir(parents=True, exist_ok=True)
if not list(res.glob("drawable*/icon.*")) and not list(res.glob("mipmap*/ic_launcher.*")):
    (res / "drawable").mkdir(parents=True, exist_ok=True)
    (res / "drawable" / "icon.png").write_bytes(bytes.fromhex(
        "89504e470d0a1a0a0000000d49484452000000010000000108060000001f15c489"
        "0000000a49444154789c6360000000020001e221bc330000000049454e44ae426082"))
ada_app_theme = any("app_theme" in f.read_text(encoding="utf-8", errors="ignore")
                    for f in (res / "values").glob("*.xml")) if (res / "values").is_dir() else False
if not ada_app_theme:
    (res / "values").mkdir(parents=True, exist_ok=True)
    (res / "values" / "app_theme_stub.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n<resources>'
        '<style name="app_theme" parent="android:style/Theme.Material.Light.NoActionBar"/>'
        '</resources>\n', encoding="utf-8")
if not (res / "xml" / "file_paths.xml").is_file():
    (res / "xml" / "file_paths.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<paths xmlns:android="http://schemas.android.com/apk/res/android">'
        '<files-path name="files" path="."/><cache-path name="cache" path="."/>'
        '<external-files-path name="external" path="."/>'
        '<external-cache-path name="external_cache" path="."/></paths>\n',
        encoding="utf-8")
if not (res / "xml" / "accessibility_service_config.xml").is_file():
    (res / "xml" / "accessibility_service_config.xml").write_text(
        '<?xml version="1.0" encoding="utf-8"?>\n'
        '<accessibility-service xmlns:android="http://schemas.android.com/apk/res/android"/>\n',
        encoding="utf-8")
if "androlua_filepaths" in extra_components and not (res / "xml" / "androlua_filepaths.xml").is_file():
    shutil.copy2(res / "xml" / "file_paths.xml", res / "xml" / "androlua_filepaths.xml")

ikon = "@mipmap/ic_launcher" if list(res.glob("mipmap*/ic_launcher.*")) else "@drawable/icon"
tema = "@style/app_theme"
themes = res / "values" / "themes.xml"
if themes.is_file() and 'name="Theme.App"' in themes.read_text(encoding="utf-8", errors="ignore"):
    tema = "@style/Theme.App"
perm_lines = []
for p in dict.fromkeys(perms):
    if p == "ACCESSIBILITY_SERVICE":
        continue
    full = p if "." in p else "android.permission." + p
    perm_lines.append('    <uses-permission android:name="%s" />' % escape(full))
manifest = """<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android">
%s
    <application
        android:icon="%s"
        android:label=%s
        android:extractNativeLibs="true"
        android:theme="%s">
        <activity
            android:name="%s"
            android:configChanges="orientation|screenSize|keyboardHidden"
            android:label=%s
            android:launchMode="singleTask"
            android:exported="true">
            <intent-filter>
                <action android:name="android.intent.action.MAIN" />
                <category android:name="android.intent.category.LAUNCHER" />
            </intent-filter>
        </activity>
        <provider
            android:name="android.content.FileProvider"
            android:authorities="%s"
            android:exported="false"
            android:grantUriPermissions="true">
            <meta-data
                android:name="android.support.FILE_PROVIDER_PATHS"
                android:resource="@xml/file_paths" />
        </provider>
%s
    </application>
</manifest>
""" % ("\n".join(perm_lines), ikon, quoteattr(appname), tema,
       MAIN_ACTIVITY, quoteattr(appname), package, extra_components)
(main / "AndroidManifest.xml").write_text(manifest, encoding="utf-8")

# Host minimal FileProvider dari engine (bukan kerangka Plus).
host_asal = None
for kandidat in (repo_dir / "app/src/main/assets/alat/host-python.jar",
                 gradle_dir.parent / "app/src/main/assets/alat/host-python.jar",
                 Path(__file__).resolve().parent.parent / "app/src/main/assets/alat/host-python.jar"):
    if kandidat.is_file():
        host_asal = kandidat
        break
libs = out / "app" / "libs"
libs.mkdir(parents=True, exist_ok=True)
if not host_asal:
    raise SystemExit("host-python.jar tidak ditemukan; engine.zip tidak lengkap")
shutil.copy2(host_asal, libs / "host.jar")

(out / "settings.gradle").write_text(
    "pluginManagement { repositories { google(); mavenCentral(); gradlePluginPortal() } }\n"
    "dependencyResolutionManagement { repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS); "
    "repositories { google(); mavenCentral() } }\n"
    "rootProject.name = \"HasilProyek\"\ninclude ':app'\n", encoding="utf-8")
plugins_root = ["    id 'com.android.application' version '8.5.2' apply false"]
if tipe in ("kotlin", "compose"):
    plugins_root.append("    id 'org.jetbrains.kotlin.android' version '1.9.24' apply false")
if tipe == "python":
    plugins_root.append("    id 'com.chaquo.python' version '17.2.0' apply false")
(out / "build.gradle").write_text("plugins {\n%s\n}\n" % "\n".join(plugins_root), encoding="utf-8")

plugins_app = ["    id 'com.android.application'"]
if tipe in ("kotlin", "compose"):
    plugins_app.append("    id 'org.jetbrains.kotlin.android'")
if tipe == "python":
    plugins_app.append("    id 'com.chaquo.python'")
deps = ["    implementation files('libs/host.jar')"]
if tipe in ("kotlin", "compose"):
    deps.append("    implementation 'org.jetbrains.kotlin:kotlin-stdlib:1.9.24'")
if tipe == "compose":
    deps += [
        "    implementation platform('androidx.compose:compose-bom:2023.06.01')",
        "    implementation 'androidx.activity:activity-compose:1.7.2'",
        "    implementation 'androidx.compose.ui:ui'",
        "    implementation 'androidx.compose.foundation:foundation'",
        "    implementation 'androidx.compose.material3:material3'",
    ]
split_blok = ""
if split_abi:
    split_blok = """
    splits {
        abi {
            enable true
            reset()
            include 'arm64-v8a', 'armeabi-v7a'
            universalApk false
        }
    }
"""
compose_blok = ""
if tipe == "compose":
    compose_blok = """
    buildFeatures { compose true }
    composeOptions { kotlinCompilerExtensionVersion '1.5.14' }
"""
chaquopy_blok = ""
if tipe == "python":
    chaquopy_blok = """
chaquopy {
    defaultConfig {
        version = "3.11"
        ndk { abiFilters 'arm64-v8a', 'armeabi-v7a' }
    }
}
"""
app_gradle = """plugins {
%s
}

android {
    namespace '%s'
    compileSdk 36

    defaultConfig {
        applicationId '%s'
        minSdk %d
        targetSdk %d
        versionCode %d
        versionName '%s'
    }
%s%s
    buildTypes {
        debug {
            debuggable false
            minifyEnabled true
            shrinkResources true
            proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
        }
        release {
            minifyEnabled true
            shrinkResources true
            proguardFiles getDefaultProguardFile('proguard-android-optimize.txt'), 'proguard-rules.pro'
        }
    }
    compileOptions {
        sourceCompatibility JavaVersion.VERSION_17
        targetCompatibility JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = '17' }
}
%s
dependencies {
%s
}
""" % ("\n".join(plugins_app), package, package, min_sdk, target_sdk,
       appcode, appver.replace("'", ""), split_blok, compose_blok,
       chaquopy_blok, "\n".join(deps))
(out / "app" / "build.gradle").write_text(app_gradle, encoding="utf-8")

aturan = """-keep class %s { <init>(); }
-keep class android.content.FileProvider { <init>(); }
-keep class * extends android.app.Application { <init>(); }
-keep class * extends android.app.Activity { <init>(); }
-keep class * extends android.app.Service { <init>(); }
-keep class * extends android.content.BroadcastReceiver { <init>(); }
-keep class * extends android.content.ContentProvider { <init>(); }
-keep class * extends android.accessibilityservice.AccessibilityService { <init>(); }
-keep class * extends android.view.View { <init>(android.content.Context); <init>(android.content.Context, android.util.AttributeSet); <init>(android.content.Context, android.util.AttributeSet, int); }
-keepclassmembers class * { public void *(android.view.View); }
-keepclassmembers class * { @android.webkit.JavascriptInterface <methods>; }
-keepclasseswithmembernames class * { native <methods>; }
-keepclassmembers enum * { public static **[] values(); public static ** valueOf(java.lang.String); }
-keep class * implements android.os.Parcelable { public static final android.os.Parcelable$Creator *; }
-keepclassmembers class * implements java.io.Serializable { static final long serialVersionUID; private static final java.io.ObjectStreamField[] serialPersistentFields; !static !transient <fields>; private void writeObject(java.io.ObjectOutputStream); private void readObject(java.io.ObjectInputStream); java.lang.Object writeReplace(); java.lang.Object readResolve(); }
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class **.R$* { public static <fields>; }
-dontwarn org.jetbrains.annotations.**
""" % MAIN_ACTIVITY
if tipe in ("kotlin", "compose"):
    aturan += "-keep class kotlin.Metadata { *; }\n-keepclassmembers class **$WhenMappings { <fields>; }\n-dontwarn kotlin.**\n"
if tipe == "python":
    aturan += "-keep class com.chaquo.python.** { *; }\n"
aturan_proyek = proj / "app" / "proguard-rules.pro"
if aturan_proyek.is_file():
    aturan += "\n" + aturan_proyek.read_text(encoding="utf-8", errors="ignore")
(out / "app" / "proguard-rules.pro").write_text(aturan, encoding="utf-8")
print("Proyek Gradle mandiri bersih siap di %s" % out)
