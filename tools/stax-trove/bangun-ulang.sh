#!/bin/sh
# Membangun ulang classes7.dex pendukung + menambal kotlin-compiler-dex.jar.
# Lihat README.txt di folder ini. Jalankan dari root repo.
set -eu
ROOT=$(CDPATH= cd -- "$(dirname -- "$0")/../.." && pwd)
ALAT="$ROOT/tools/stax-trove"
JAR="$ROOT/app/src/main/assets/alat/kotlin-compiler-dex.jar"
JAVA_HOME=${JAVA_HOME:-$HOME/jdk-17}
ANDROID_HOME=${ANDROID_HOME:-$HOME/Android/Sdk}
AJ="$ANDROID_HOME/platforms/android-36/android.jar"
D8="$ANDROID_HOME/build-tools/36.0.0/d8"
EXT="$ANDROID_HOME/cmdline-tools/latest/lib/external"
CP="$EXT/com/android/tools/smali/smali-dexlib2/3.0.3/smali-dexlib2-3.0.3.jar:$EXT/com/google/guava/guava/31.1-jre/guava-31.1-jre.jar"
export PATH="$JAVA_HOME/bin:$PATH"
KERJA=$(mktemp -d)
trap 'rm -rf "$KERJA"' EXIT
mkdir -p "$KERJA/out" "$KERJA/template-out" "$KERJA/dex" "$KERJA/template-dex"
javac --release 8 -cp "$AJ" -d "$KERJA/out" \
  "$ALAT"/javax/xml/stream/*.java \
  "$ALAT"/javax/swing/*.java \
  "$ALAT"/java/awt/*.java \
  "$ALAT"/kotlinx/coroutines/*.java \
  "$ALAT"/org/jetbrains/annotations/*.java \
  "$ALAT/com/androlua/compilercompat/ClassValueCompat.java" \
  "$ALAT/com/androlua/compilercompat/IntrospectorCompat.java"
javac --release 8 -cp "$AJ" -d "$KERJA/template-out" \
  "$ALAT/com/androlua/compilercompat/ReadNBytesTemplate.java"
# java/awt hanya untuk kompilasi tanda tangan Icon; jangan ikut di-dex.
# shellcheck disable=SC2046
"$D8" --min-api 26 --lib "$AJ" --output "$KERJA/dex" \
  $(find "$KERJA/out" -name '*.class' -not -path '*/java/awt/*') \
  "$ALAT/trove4j-1.0.20200330.jar"
"$D8" --min-api 26 --lib "$AJ" --output "$KERJA/template-dex" \
  "$KERJA/template-out/com/androlua/compilercompat/ReadNBytesTemplate.class"
javac -cp "$CP" -d "$KERJA" "$ALAT/PatchCompilerDex.java"
java -Xmx512m -cp "$KERJA:$CP" PatchCompilerDex \
  "$JAR" "$KERJA/kotlin-compiler-dex.jar" \
  "$KERJA/template-dex/classes.dex" "$KERJA/dex/classes.dex"
cp "$KERJA/kotlin-compiler-dex.jar" "$JAR"
ls -l "$JAR"
