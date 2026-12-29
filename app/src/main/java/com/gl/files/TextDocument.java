package com.gl.files;

import java.util.Arrays;
import java.util.concurrent.CancellationException;

/** Bounded text pages keep Android layout/selectable text work independent of file size. */
final class TextDocument {
    static final int PAGE_CHARS = 4096;
    static final int PAGE_LINES = 160;
    final String text;
    private final int[] starts;

    TextDocument(String text) {
        this.text = text;
        int[] offsets = new int[Math.max(16, text.length() / PAGE_CHARS + 2)];
        int count = 1, start = 0;
        while (start < text.length()) {
            cancelled();
            int end = Math.min(text.length(), start + PAGE_CHARS);
            int lines = 0, lastBreak = -1;
            for (int i = start; i < end; i++) {
                if (text.charAt(i) == '\n') {
                    lastBreak = i + 1;
                    if (++lines >= PAGE_LINES) { end = lastBreak; break; }
                }
            }
            // Prefer a complete line, but never let a minified line exceed the hard bound.
            if (end < text.length() && lines < PAGE_LINES && lastBreak > start + PAGE_CHARS / 2)
                end = lastBreak;
            if (end < text.length() && Character.isLowSurrogate(text.charAt(end))
                    && Character.isHighSurrogate(text.charAt(end - 1))) end--;
            if (end < text.length() && text.charAt(end - 1) == '\r' && text.charAt(end) == '\n') end--;
            if (end <= start) throw new IllegalStateException("Text page made no progress");
            start = end;
            if (end < text.length()) {
                if (count == offsets.length) offsets = Arrays.copyOf(offsets, offsets.length * 2);
                offsets[count++] = end;
            }
        }
        starts = Arrays.copyOf(offsets, count);
    }

    int pageCount() { return starts.length; }
    int start(int page) { return starts[page]; }
    int end(int page) { return page + 1 < starts.length ? starts[page + 1] : text.length(); }
    String page(int page) { return text.substring(start(page), end(page)); }
    int pageAt(int offset) {
        int pos = Arrays.binarySearch(starts, Math.max(0, Math.min(text.length(), offset)));
        return pos >= 0 ? pos : -pos - 2;
    }

    /** Linear-time, case-insensitive search preserves original UTF-16 highlight offsets. */
    int find(String query, int from) {
        if (query.isEmpty() || query.length() > text.length()) return -1;
        char[] needle = query.toCharArray();
        int[] failure = new int[needle.length];
        for (int i = 0; i < needle.length; i++) needle[i] = fold(needle[i]);
        for (int i = 1, j = 0; i < needle.length; i++) {
            if ((i & 4095) == 0) cancelled();
            while (j > 0 && needle[i] != needle[j]) j = failure[j - 1];
            if (needle[i] == needle[j]) j++;
            failure[i] = j;
        }
        int offset = Math.max(0, Math.min(text.length(), from));
        int hit = search(needle, failure, offset);
        return hit >= 0 || offset == 0 ? hit : search(needle, failure, 0);
    }

    private int search(char[] needle, int[] failure, int from) {
        for (int i = from, j = 0; i < text.length(); i++) {
            if ((i & 4095) == 0) cancelled();
            char next = fold(text.charAt(i));
            while (j > 0 && next != needle[j]) j = failure[j - 1];
            if (next == needle[j]) j++;
            if (j == needle.length) return i - needle.length + 1;
        }
        return -1;
    }

    private static char fold(char value) { return Character.toLowerCase(Character.toUpperCase(value)); }
    private static void cancelled() {
        if (Thread.currentThread().isInterrupted()) throw new CancellationException();
    }
}
