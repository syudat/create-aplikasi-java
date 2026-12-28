#!/usr/bin/env python3
"""Membuat app/src/main/assets/alat/r8-dex.jar dari R8 upstream 8.1.56.

Sumber resmi: https://dl.google.com/dl/android/maven2/com/android/tools/r8/8.1.56/r8-8.1.56.jar
SHA-256 jar upstream: 57a696749695a09381a87bc2f08c3a8ed06a717a5caa3ef878a3077e0d3af19d
Alasan versi: R8 4.0.63 lama tidak bisa membaca metadata Kotlin 1.9
(gagal com.android.tools.r8.kotlin.H di HP). 8.1.56 membaca metadata
1.9, mendukung R8 shrink/obfuscate, dan anggota Java 11 yang dipakainya
ada di Android 12/API 31 (diperiksa terhadap android.jar API 31;
yang tidak ada hanya jalur opsional javax.annotation.processing dan
management yang tidak dipakai build biasa).

Cara membuat ulang (butuh JDK 17 + android.jar API 31):
  java -cp r8-8.1.56.jar com.android.tools.r8.D8 --release --min-api 21 \
      --lib android-31.jar --output keluar r8-8.1.56.jar
  # lalu zip classes.dex hasil + resources/new_api_database.ser +
  # META-INF/services/* + *.kotlin_builtins + r8-version.properties + LICENSE
Hasil dex035 satu classes.dex supaya bisa dimuat Android lama juga.
"""
