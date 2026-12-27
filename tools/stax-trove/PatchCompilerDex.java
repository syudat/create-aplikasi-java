import com.android.tools.smali.dexlib2.Opcodes;
import com.android.tools.smali.dexlib2.DexFileFactory;
import com.android.tools.smali.dexlib2.iface.ClassDef;
import com.android.tools.smali.dexlib2.iface.DexFile;
import com.android.tools.smali.dexlib2.iface.Method;
import com.android.tools.smali.dexlib2.iface.MethodImplementation;
import com.android.tools.smali.dexlib2.iface.reference.MethodReference;
import com.android.tools.smali.dexlib2.immutable.ImmutableClassDef;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod;
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter;
import com.android.tools.smali.dexlib2.immutable.reference.ImmutableMethodReference;
import com.android.tools.smali.dexlib2.rewriter.ClassDefRewriter;
import com.android.tools.smali.dexlib2.rewriter.DexRewriter;
import com.android.tools.smali.dexlib2.rewriter.MethodReferenceRewriter;
import com.android.tools.smali.dexlib2.rewriter.Rewriter;
import com.android.tools.smali.dexlib2.rewriter.RewriterModule;
import com.android.tools.smali.dexlib2.rewriter.Rewriters;
import com.android.tools.smali.dexlib2.rewriter.TypeRewriter;
import com.android.tools.smali.dexlib2.writer.io.MemoryDataStore;
import com.android.tools.smali.dexlib2.writer.pool.DexPool;

import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import java.util.zip.ZipOutputStream;

/**
 * Menambal dex compiler Kotlin 1.9.24 supaya jalan di Android 12 (API 31):
 * 1. java.lang.ClassValue (baru API 34) -> com.androlua.compilercompat.ClassValueCompat
 *    di semua posisi tipe: superclass, field, parameter, return, referensi metode.
 * 2. java.beans.Introspector.decapitalize (tidak ada di Android) ->
 *    com.androlua.compilercompat.IntrospectorCompat.decapitalize.
 * 3. InputStream.readNBytes(int) (baru API 33): referensi dialihkan ke
 *    ChecksumInputStream.readNBytes dan metode itu ditambahkan ke kelas
 *    tersebut dengan badan dari ReadNBytesTemplate.
 * classes7.dex lama dibuang; classes7.dex pendukung baru dimasukkan apa adanya.
 *
 * Pakai: PatchCompilerDex <jar masuk> <jar keluar> <template.dex> <classes7.dex baru>
 */
public class PatchCompilerDex {
    static final String CLASS_VALUE = "Ljava/lang/ClassValue;";
    static final String CLASS_VALUE_COMPAT = "Lcom/androlua/compilercompat/ClassValueCompat;";
    static final String INTROSPECTOR = "Ljava/beans/Introspector;";
    static final String INTROSPECTOR_COMPAT = "Lcom/androlua/compilercompat/IntrospectorCompat;";
    static final String INPUT_STREAM = "Ljava/io/InputStream;";
    static final String CHECKSUM_INPUT_STREAM =
            "Lorg/jetbrains/kotlin/com/intellij/util/io/ChecksumInputStream;";
    static final String TEMPLATE_CLASS = "Lcom/androlua/compilercompat/ReadNBytesTemplate;";
    static final String FILTER_INPUT_STREAM = "Ljava/io/FilterInputStream;";

    static MethodImplementation templateImpl;
    static int patchedClassValue;
    static int patchedIntrospector;
    static int patchedReadNBytesRef;
    static int addedReadNBytesMethod;

    public static void main(String[] args) throws Exception {
        File inJar = new File(args[0]);
        File outJar = new File(args[1]);
        File templateDex = new File(args[2]);
        File newClasses7 = new File(args[3]);

        DexRewriter rewriter = new DexRewriter(new RewriterModule() {
            @Override
            public Rewriter<String> getTypeRewriter(Rewriters rewriters) {
                return new TypeRewriter() {
                    @Override
                    protected String rewriteUnwrappedType(String type) {
                        if (CLASS_VALUE.equals(type)) {
                            patchedClassValue++;
                            return CLASS_VALUE_COMPAT;
                        }
                        return type;
                    }
                };
            }

            @Override
            public Rewriter<MethodReference> getMethodReferenceRewriter(Rewriters rewriters) {
                return new MethodReferenceRewriter(rewriters) {
                    @Override
                    public MethodReference rewrite(MethodReference ref) {
                        MethodReference r = super.rewrite(ref);
                        if (INTROSPECTOR.equals(r.getDefiningClass())
                                && "decapitalize".equals(r.getName())) {
                            patchedIntrospector++;
                            return new ImmutableMethodReference(INTROSPECTOR_COMPAT,
                                    r.getName(), r.getParameterTypes(), r.getReturnType());
                        }
                        if (TEMPLATE_CLASS.equals(r.getDefiningClass())
                                && "read".equals(r.getName())) {
                            // Badan templat readNBytes: this.read(...) harus
                            // menunjuk FilterInputStream supaya dispatch ke
                            // CheckedInputStream.read milik ChecksumInputStream.
                            return new ImmutableMethodReference(FILTER_INPUT_STREAM,
                                    r.getName(), r.getParameterTypes(), r.getReturnType());
                        }
                        if (INPUT_STREAM.equals(r.getDefiningClass())
                                && "readNBytes".equals(r.getName())
                                && r.getParameterTypes().size() == 1
                                && "I".equals(r.getParameterTypes().get(0).toString())) {
                            patchedReadNBytesRef++;
                            return new ImmutableMethodReference(CHECKSUM_INPUT_STREAM,
                                    r.getName(), r.getParameterTypes(), r.getReturnType());
                        }
                        return r;
                    }
                };
            }

            @Override
            public Rewriter<ClassDef> getClassDefRewriter(Rewriters rewriters) {
                return new ClassDefRewriter(rewriters) {
                    @Override
                    public ClassDef rewrite(ClassDef classDef) {
                        ClassDef r = super.rewrite(classDef);
                        if (!CHECKSUM_INPUT_STREAM.equals(r.getType())) return r;
                        for (Method m : r.getMethods()) {
                            if ("readNBytes".equals(m.getName())) return r;
                        }
                        List<Method> methods = new ArrayList<>();
                        for (Method m : r.getMethods()) methods.add(m);
                        methods.add(new ImmutableMethod(
                                CHECKSUM_INPUT_STREAM,
                                "readNBytes",
                                Collections.singletonList(new ImmutableMethodParameter(
                                        "I", Collections.emptySet(), "len")),
                                "[B",
                                0x0001, // public
                                Collections.emptySet(),
                                Collections.emptySet(),
                                templateImpl));
                        addedReadNBytesMethod++;
                        List<com.android.tools.smali.dexlib2.iface.Field> fields =
                                new ArrayList<>();
                        for (com.android.tools.smali.dexlib2.iface.Field f : r.getFields()) {
                            fields.add(f);
                        }
                        return new ImmutableClassDef(
                                r.getType(),
                                r.getAccessFlags(),
                                r.getSuperclass(),
                                new ArrayList<String>(r.getInterfaces()),
                                r.getSourceFile(),
                                new ArrayList<com.android.tools.smali.dexlib2.iface.Annotation>(r.getAnnotations()),
                                fields,
                                methods);
                    }
                };
            }
        });

        templateImpl = loadTemplateImpl(templateDex, rewriter);

        try (ZipInputStream zin = new ZipInputStream(new FileInputStream(inJar));
             ZipOutputStream zout = new ZipOutputStream(new FileOutputStream(outJar))) {
            ZipEntry entry;
            byte[] buf = new byte[65536];
            while ((entry = zin.getNextEntry()) != null) {
                String name = entry.getName();
                if ("classes7.dex".equals(name)) continue;
                byte[] data = readAll(zin, buf);
                if (name.matches("classes[0-9]*\\.dex")) {
                    data = patchDex(name, data, rewriter);
                }
                ZipEntry out = new ZipEntry(name);
                out.setTime(entry.getTime());
                zout.putNextEntry(out);
                zout.write(data);
                zout.closeEntry();
            }
            ZipEntry seven = new ZipEntry("classes7.dex");
            zout.putNextEntry(seven);
            try (InputStream in = new FileInputStream(newClasses7)) {
                int n;
                while ((n = in.read(buf)) > 0) zout.write(buf, 0, n);
            }
            zout.closeEntry();
        }
        System.out.println("ClassValue->compat type rewrites: " + patchedClassValue);
        System.out.println("Introspector.decapitalize refs: " + patchedIntrospector);
        System.out.println("readNBytes refs: " + patchedReadNBytesRef);
        System.out.println("readNBytes method added: " + addedReadNBytesMethod);
    }

    static byte[] readAll(InputStream in, byte[] buf) throws Exception {
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        int n;
        while ((n = in.read(buf)) > 0) out.write(buf, 0, n);
        return out.toByteArray();
    }

    static MethodImplementation loadTemplateImpl(File templateDex, DexRewriter rewriter)
            throws Exception {
        DexFile dex = rewriter.getDexFileRewriter().rewrite(
                DexFileFactory.loadDexFile(templateDex, Opcodes.forApi(26)));
        for (ClassDef cd : dex.getClasses()) {
            if (TEMPLATE_CLASS.equals(cd.getType())) {
                for (Method m : cd.getMethods()) {
                    if ("readNBytes".equals(m.getName())) return m.getImplementation();
                }
            }
        }
        throw new IllegalStateException("readNBytes template tidak ketemu di " + templateDex);
    }

    static byte[] patchDex(String name, byte[] data, DexRewriter rewriter) throws Exception {
        File tmp = File.createTempFile("patch-", ".dex");
        try {
            try (FileOutputStream fos = new FileOutputStream(tmp)) {
                fos.write(data);
            }
            DexFile dex = DexFileFactory.loadDexFile(tmp, Opcodes.forApi(26));
            DexFile rewritten = rewriter.getDexFileRewriter().rewrite(dex);
            MemoryDataStore store = new MemoryDataStore();
            DexPool.writeTo(store, rewritten);
            byte[] out = store.getData();
            System.out.println(name + ": " + data.length + " -> " + out.length
                    + " dexVersion=" + new String(out, 4, 3, "US-ASCII"));
            return out;
        } finally {
            tmp.delete();
        }
    }
}
