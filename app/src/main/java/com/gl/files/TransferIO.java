package com.gl.files;

import java.io.FilterInputStream;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.util.function.LongConsumer;

final class TransferIO {
    private TransferIO() {}

    static InputStream countReads(InputStream input, LongConsumer progress) {
        if (progress == null) return input;
        return new FilterInputStream(input) {
            @Override public int read() throws IOException {
                int value = in.read();
                if (value >= 0) progress.accept(1);
                return value;
            }

            @Override public int read(byte[] buffer, int offset, int length) throws IOException {
                int count = in.read(buffer, offset, length);
                if (count > 0) progress.accept(count);
                return count;
            }
        };
    }

    static OutputStream countWrites(OutputStream output, LongConsumer progress) {
        if (progress == null) return output;
        return new FilterOutputStream(output) {
            @Override public void write(int value) throws IOException {
                out.write(value);
                progress.accept(1);
            }

            @Override public void write(byte[] buffer, int offset, int length) throws IOException {
                out.write(buffer, offset, length);
                if (length > 0) progress.accept(length);
            }
        };
    }

    static int percent(long transferred, long total) {
        return total > 0 ? Math.min(99, (int) (100.0 * transferred / total)) : -1;
    }
}
