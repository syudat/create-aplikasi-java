#!/usr/bin/env python3
"""Selaraskan DebugKausar dengan tabel string dan panduan saat ini.

Jalankan setiap kali TeksUI/TeksBahasa_* atau assets/panduan berubah secara
sah. Script ini mempertahankan nama unik lama sebanyak mungkin, menambah
nama unik untuk kunci baru, lalu menghitung ulang HASH_STRING dan
HASH_PANDUAN. Pemeriksaan sertifikat di Aplikasi.java tidak diubah.
"""

from __future__ import annotations

import base64
import hashlib
import os
from pathlib import Path
import re
import shutil
import subprocess
import tempfile


ROOT = Path(__file__).resolve().parents[1]
JAVA_DIR = ROOT / "app/src/main/java/com/androlua"
DEBUG_FILE = JAVA_DIR / "DebugKausar.java"
GUIDE_DIR = ROOT / "app/src/main/assets/panduan"


def java_tool(name: str) -> str:
    java_home = os.environ.get("JAVA_HOME")
    candidates = []
    if java_home:
        candidates.append(Path(java_home) / "bin" / name)
    candidates.append(Path.home() / "jdk-17/bin" / name)
    found = shutil.which(name)
    if found:
        candidates.append(Path(found))
    for candidate in candidates:
        if candidate.is_file() and os.access(candidate, os.X_OK):
            return str(candidate)
    raise SystemExit(f"{name} tidak ditemukan; atur JAVA_HOME atau PATH")


def array_values(source: str, array_name: str) -> list[str]:
    match = re.search(
        rf"public static final String\[\] {array_name} = \{{(.*?)\n    \}};",
        source,
        re.DOTALL,
    )
    if not match:
        raise SystemExit(f"Array {array_name} tidak ditemukan")
    return re.findall(r'"([^"]*)"', match.group(1))


def replace_array(source: str, array_name: str, values: list[str]) -> str:
    body = "\n".join(f'            "{value}",' for value in values)
    replacement = (
        f"public static final String[] {array_name} = {{\n{body}\n    }};"
    )
    updated, count = re.subn(
        rf"public static final String\[\] {array_name} = \{{.*?\n    \}};",
        replacement,
        source,
        count=1,
        flags=re.DOTALL,
    )
    if count != 1:
        raise SystemExit(f"Array {array_name} tidak dapat diganti")
    return updated


def compile_and_run(harness_source: str, args: list[str]) -> str:
    sources = [
        JAVA_DIR / "Bahasa.java",
        JAVA_DIR / "TeksUI.java",
        JAVA_DIR / "DebugKausar.java",
        *sorted(JAVA_DIR.glob("TeksBahasa_*.java")),
    ]
    with tempfile.TemporaryDirectory(prefix="gen-debugkausar-") as tmp:
        tmp_path = Path(tmp)
        harness = tmp_path / "GenDebugKausar.java"
        harness.write_text(harness_source, encoding="utf-8")
        classes = tmp_path / "classes"
        classes.mkdir()
        subprocess.run(
            [
                java_tool("javac"),
                "-encoding",
                "UTF-8",
                "-d",
                str(classes),
                *[str(path) for path in sources],
                str(harness),
            ],
            check=True,
        )
        result = subprocess.run(
            [java_tool("java"), "-cp", str(classes), "GenDebugKausar", *args],
            check=True,
            text=True,
            stdout=subprocess.PIPE,
        )
        return result.stdout


def current_keys() -> list[str]:
    output = compile_and_run(
        """
import com.androlua.TeksUI;
import java.nio.charset.StandardCharsets;
import java.util.Base64;

public class GenDebugKausar {
    public static void main(String[] args) {
        for (String key : TeksUI.KUNCI) {
            System.out.println(Base64.getEncoder().encodeToString(
                    key.getBytes(StandardCharsets.UTF_8)));
        }
    }
}
""",
        [],
    )
    return [
        base64.b64decode(line).decode("utf-8")
        for line in output.splitlines()
        if line.strip()
    ]


def string_hashes(names: list[str]) -> list[str]:
    with tempfile.NamedTemporaryFile(
        "w", encoding="utf-8", delete=False, prefix="nama-string-", suffix=".txt"
    ) as handle:
        handle.write("\n".join(names))
        names_path = handle.name
    try:
        output = compile_and_run(
            """
import com.androlua.DebugKausar;
import com.androlua.TeksUI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

public class GenDebugKausar {
    public static void main(String[] args) throws Exception {
        List<String> names = Files.readAllLines(
                Paths.get(args[0]), StandardCharsets.UTF_8);
        String[] nama = names.toArray(new String[0]);
        String[][] data = TeksUI.semuaData();
        for (int i = 0; i < data.length; i++) {
            String hash = DebugKausar.sidikBahasa(nama, data[i]);
            if (hash == null) throw new IllegalStateException(
                    "sidik bahasa null pada indeks " + i);
            System.out.println(hash);
        }
    }
}
""",
            [names_path],
        )
    finally:
        os.unlink(names_path)
    return [line.strip() for line in output.splitlines() if line.strip()]


def guide_hashes(codes: list[str], guide_names: list[str]) -> list[str]:
    hashes = []
    for code, guide_name in zip(codes, guide_names):
        guide = GUIDE_DIR / f"panduan-{code}.txt"
        digest = hashlib.sha256()
        digest.update((guide_name + "\n").encode("utf-8"))
        digest.update(guide.read_bytes())
        hashes.append(digest.hexdigest())
    return hashes


def main() -> None:
    source = DEBUG_FILE.read_text(encoding="utf-8")
    codes = array_values(source, "KODE")
    old_names = array_values(source, "NAMA_STRING")
    guide_names = array_values(source, "NAMA_PANDUAN")
    keys = current_keys()

    names = old_names[: len(keys)]
    used = set(names)
    for index in range(len(names), len(keys)):
        seed = f"{index}\n{keys[index]}".encode("utf-8")
        suffix = hashlib.sha256(seed).hexdigest()[:6]
        name = f"string_kausar_{suffix}"
        counter = 1
        while name in used:
            suffix = hashlib.sha256(seed + str(counter).encode()).hexdigest()[:6]
            name = f"string_kausar_{suffix}"
            counter += 1
        names.append(name)
        used.add(name)

    if len(names) != len(keys) or len(set(names)) != len(names):
        raise SystemExit("Nama string tidak unik atau jumlahnya tidak cocok")
    if len(codes) != len(guide_names):
        raise SystemExit("Jumlah kode bahasa dan nama panduan tidak cocok")

    hashes = string_hashes(names)
    if len(hashes) != len(codes):
        raise SystemExit("Jumlah hash string tidak cocok dengan jumlah bahasa")

    source = replace_array(source, "NAMA_STRING", names)
    source = replace_array(source, "HASH_STRING", hashes)
    source = replace_array(
        source, "HASH_PANDUAN", guide_hashes(codes, guide_names)
    )
    source = source.replace(
        " * JANGAN sunting berkas ini dengan tangan — jalankan gen_debugkausar.py\n"
        " * di folder terjemahan-panduan bila ada string/panduan yang berubah.\n"
        " * Nama unik dicatat di nama-string-kausar.json supaya bisa diaudit.",
        " * JANGAN sunting array hash berkas ini dengan tangan — jalankan\n"
        " * tools/gen_debugkausar.py bila ada string/panduan yang berubah sah.",
    )
    DEBUG_FILE.write_text(source, encoding="utf-8")
    print(
        f"DebugKausar diselaraskan: {len(keys)} string, "
        f"{len(codes)} bahasa/panduan."
    )


if __name__ == "__main__":
    main()
