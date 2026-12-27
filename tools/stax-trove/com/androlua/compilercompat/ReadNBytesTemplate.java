package com.androlua.compilercompat;

import java.io.FilterInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.Arrays;

/**
 * Templat badan metode readNBytes(int) (InputStream.readNBytes baru ada
 * di Android API 33). Badan metode ini disalin apa adanya ke
 * ChecksumInputStream oleh PatchCompilerDex; kelas ini sendiri tidak
 * ikut dimasukkan ke classes7.dex.
 */
public class ReadNBytesTemplate extends FilterInputStream {
    protected ReadNBytesTemplate(InputStream in) {
        super(in);
    }

    public byte[] readNBytes(int len) throws IOException {
        if (len < 0) throw new IllegalArgumentException("len < 0");
        byte[] buf = new byte[len];
        int off = 0;
        while (off < len) {
            int n = read(buf, off, len - off);
            if (n < 0) break;
            off += n;
        }
        return off == len ? buf : Arrays.copyOf(buf, off);
    }
}
