Kelas pendukung compiler Kotlin di Android, di-dex menjadi classes7.dex
di dalam app/src/main/assets/alat/kotlin-compiler-dex.jar.

Kenapa ada:
1. javax.xml.stream (StAX) adalah API JDK yang tidak disediakan Android.
   Implementasi Aalto di dalam compiler sudah ter-bundle, yang hilang hanya
   API-nya: Location, XMLReporter, XMLResolver, XMLStreamConstants,
   XMLStreamException, XMLStreamReader. Tanpa ini membaca
   META-INF/extensions/compiler.xml gagal NoClassDefFoundError
   javax.xml.stream.XMLStreamException. Tanda tangan keenam kelas sama
   persis dengan JDK (dibuktikan javap).
2. gnu.trove dirujuk compiler (THashMap, THashSet, TIntObjectHashMap,
   dan kawan-kawan) tetapi tidak ikut ter-dex. Implementasi di sini
   delegasi ke java.util dengan dukungan TObjectHashingStrategy.

Cara membangun ulang:
javac --release 8 -cp android.jar -d out javax/xml/stream/*.java gnu/trove/*.java
d8 --min-api 26 --lib android.jar --output dexout out/javax/xml/stream/*.class out/gnu/trove/*.class
lalu masukkan dexout/classes.dex ke kotlin-compiler-dex.jar sebagai classes7.dex.
