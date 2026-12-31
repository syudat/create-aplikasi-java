# Aturan R8 Kausar APK Builder Plus — dinyalakan 2026-12-29 atas
# perintah Master: Plus sendiri di-shrink/obfuscate supaya lebih
# ringan dan nama kelas tidak mudah dibaca/diubah orang.
# Obfuscation bukan enkripsi penuh; APK tetap bisa dibongkar.
# Komponen manifest dijaga otomatis aturan aapt2 AGP. Compiler
# bawaan berjalan dari aset jar/dex terpisah, bukan kelas Plus.

# Penandatangan APK hasil memakai apksig dari libs. Kelas ini
# tidak boleh di-shrink/obfuscate: tanda tangan adalah tahap akhir
# yang menentukan APK bisa dipasang, dan kegagalannya pernah
# meninggalkan APK mentah belum ditandatangani di HP.
-keep class com.android.apksig.** { *; }
-keep class com.androlua.Penandatangan { *; }
-keep class com.androlua.Aplikasi { *; }
-keep class com.androlua.PerisaiAplikasi { *; }
-keep class com.androlua.Perisai { *; }
-keep class android.** { *; }
-keep class com.nirenr.** { *; }
-keep class novan.** { *; }
-keepclasseswithmembernames class * {
    native <methods>;
}
-keep class * extends android.app.Activity { <init>(); }
-keep class * extends android.app.Service { <init>(); }
-keep class * extends android.content.BroadcastReceiver { <init>(); }
-keep class * extends android.content.ContentProvider { <init>(); }
-keep class * extends android.view.View {
    <init>(android.content.Context);
    <init>(android.content.Context, android.util.AttributeSet);
    <init>(android.content.Context, android.util.AttributeSet, int);
}
-keepclassmembers class * {
    public void *(android.view.View);
}
-keepclassmembers enum * {
    public static **[] values();
    public static ** valueOf(java.lang.String);
}
-keepclassmembers class * implements android.os.Parcelable {
    public static final ** CREATOR;
}
-keepclassmembers class * implements java.io.Serializable {
    static final long serialVersionUID;
    private static final java.io.ObjectStreamField[] serialPersistentFields;
    !static !transient <fields>;
    private void writeObject(java.io.ObjectOutputStream);
    private void readObject(java.io.ObjectInputStream);
    java.lang.Object writeReplace();
    java.lang.Object readResolve();
}
-keepattributes *Annotation*,Signature,InnerClasses,EnclosingMethod,RuntimeVisibleAnnotations,AnnotationDefault
-keepclassmembers class **.R$* {
    public static <fields>;
}

# Acak folder res (AndResGuard 1.2.23 terpatch, perintah Master
# 2026-12-31): kelas pengacak tidak boleh di-shrink/obfuscate,
# sama seperti Penandatangan/apksig, supaya tahap sebelum tanda
# tangan final tidak rusak oleh R8.
-keep class com.androlua.AcakRes { *; }
-keep class com.tencent.mm.** { *; }
-keep class com.mindprod.** { *; }
