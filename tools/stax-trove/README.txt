Kelas pendukung compiler Kotlin 1.9.24 di Android, di-dex menjadi
classes7.dex di dalam app/src/main/assets/alat/kotlin-compiler-dex.jar,
plus penambal dex compiler-nya.

Kenapa ada:
1. javax.xml.stream (StAX) adalah API JDK yang tidak disediakan Android.
   Implementasi Aalto di dalam compiler sudah ter-bundle, yang hilang hanya
   API-nya: Location, XMLReporter, XMLResolver, XMLStreamConstants,
   XMLStreamException, XMLStreamReader. Tanpa ini membaca
   META-INF/extensions/compiler.xml gagal NoClassDefFoundError
   javax.xml.stream.XMLStreamException. Tanda tangan keenam kelas sama
   persis dengan JDK (dibuktikan javap).
2. gnu.trove dirujuk compiler tetapi tidak ikut ter-dex. Dulu dipakai
   subset buatan sendiri; itu terbukti kurang lengkap di HP Master
   2026-12-28: FileUtil.<clinit> mencari field statis
   TObjectHashingStrategy.CANONICAL yang tidak ada di subset itu
   (NoSuchFieldError). Sekarang dipakai Trove asli versi yang dipakai
   IntelliJ/Kotlin: org.jetbrains.intellij.deps:trove4j:1.0.20200330
   (berkas trove4j-1.0.20200330.jar di folder ini, SHA-256
   c5fd725bffab51846bf3c77db1383c60aaaebfe1b7fe2f00d23fe1b7df0a439d).
   Lisensi GNU LGPL 2.1, sumber https://github.com/JetBrains/intellij-deps-trove4j
   Atribusi ada di NOTICE-trove4j.txt dan ikut di dalam APK sebagai
   assets/alat/NOTICE-trove4j.txt.
3. com.androlua.compilercompat: pengganti API JDK yang tidak ada / belum
   ada di Android 12 (API 31) tetapi dirujuk jalur kompilasi biasa:
   - ClassValueCompat menggantikan java.lang.ClassValue (baru API 34).
   - IntrospectorCompat.decapitalize menggantikan
     java.beans.Introspector.decapitalize (tidak ada di Android).
   - ReadNBytesTemplate: templat badan metode readNBytes(int)
     (InputStream.readNBytes baru API 33); badannya disalin ke
     ChecksumInputStream oleh penambal, kelas templatnya sendiri tidak
     ikut masuk classes7.dex.

4. Stub minimal untuk kelas yang bisa dicapai jalur kompilasi biasa
   tetapi tidak ada di Android: kotlinx.coroutines Job/CompletableJob/
   CompletableDeferred (+ pabriknya, menyimpan keadaan sungguhan),
   javax.swing.Icon (supaya DummyIconManager dkk. bisa dimuat; ikon tidak
   pernah digambar), dan anotasi org.jetbrains.annotations
   NotNull/Nullable. java/awt Component/Graphics hanya untuk kompilasi
   tanda tangan Icon.paintIcon dan tidak ikut di-dex.

Penambal: PatchCompilerDex.java menambal classes.dex..classes6.dex di
kotlin-compiler-dex.jar:
- semua tipe java.lang.ClassValue menjadi ClassValueCompat (superclass,
  field, parameter, return, referensi metode);
- referensi Introspector.decapitalize menjadi IntrospectorCompat;
- metode readNBytes(int) ditambahkan ke ChecksumInputStream dari templat;
- classes7.dex lama diganti classes7.dex pendukung baru.
Lapisan lama dipertahankan: DEX 038, patch getAndAddInt
(UnsafeCompatKausar), PathUtil .class resources, META-INF/services,
compiler.xml, StAX + Aalto.

Cara membangun ulang (dari root repo, butuh JDK 17, Android SDK dengan
platform android-36, build-tools 36.0.0, dan cmdline-tools untuk
smali-dexlib2 + guava):
  tools/stax-trove/bangun-ulang.sh

Audit 2026-12-28: seluruh referensi dex compiler + plugin Compose
diperiksa anggota-per-anggota terhadap android.jar + api-versions
(maxApi 31). Sesudah tambalan ini grup hilang untuk gnu.trove,
javax.xml.stream, java.beans.Introspector, java.lang.ClassValue, dan
InputStream.readNBytes menjadi nol. Grup yang masih tercatat hilang
adalah jalur opsional yang tidak dipakai kompilasi Kotlin/Compose biasa
dengan -no-jdk -no-reflect: JNA/JLine terminal, javac internal
(com.sun.tools.javac, javax.lang.model, javax.annotation.processing,
javax.tools; hanya untuk -Xuse-javac/annotation processing), AWT/Swing
(editor/ikon), java.lang.management + javax.management (statistik),
javax.script (REPL/JSR223), Gson ter-shade (laporan statistik build),
dan sun.misc.Unsafe (LZ4 UnsafeUtils). ConcurrentHashMap.keySet()KeySetView
tercatat hilang hanya karena android.jar stub menulis return Set;
runtime Android sejak API 24 menyediakan keySet()KeySetView.
