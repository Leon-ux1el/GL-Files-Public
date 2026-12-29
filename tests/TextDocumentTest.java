package com.gl.files;

import java.util.Random;
import java.util.concurrent.CancellationException;

public final class TextDocumentTest {
    private static int checks;
    private static void check(boolean value, String message) {
        checks++; if (!value) throw new AssertionError(message);
    }
    private static String repeated(String value, int length) {
        StringBuilder out = new StringBuilder(length);
        while (out.length() < length) out.append(value);
        return out.substring(0,length);
    }
    private static void pages(String text) {
        TextDocument doc = new TextDocument(text);
        StringBuilder rebuilt = new StringBuilder();
        int max = 0;
        for (int page = 0; page < doc.pageCount(); page++) {
            String part = doc.page(page);
            max = Math.max(max,part.length());
            if (part.length() > TextDocument.PAGE_CHARS) throw new AssertionError("unbounded page");
            long lines = part.chars().filter(c -> c == '\n').count();
            if (lines > TextDocument.PAGE_LINES) throw new AssertionError("unbounded lines");
            if (page > 0 && !part.isEmpty() && Character.isLowSurrogate(part.charAt(0)))
                throw new AssertionError("split surrogate");
            if (page > 0 && part.startsWith("\n") && rebuilt.charAt(rebuilt.length()-1) == '\r')
                throw new AssertionError("split CRLF");
            if (doc.pageAt(doc.start(page)) != page) throw new AssertionError("wrong page lookup");
            rebuilt.append(part);
        }
        check(text.contentEquals(rebuilt),"lost or duplicated text");
        check(doc.pageAt(text.length()) == doc.pageCount()-1,"end of document");
        check(doc.pageAt(-1) == 0,"negative offset");
        check(doc.pageAt(Integer.MAX_VALUE) == doc.pageCount()-1,"oversized offset");
        System.out.println("pages: " + text.length() + " chars / " + doc.pageCount() + " pages / max " + max);
    }
    public static void main(String[] args) {
        long started = System.nanoTime();
        pages(""); pages("short text");
        pages(repeated("a",4096)); pages(repeated("a",4097));
        pages(repeated("a",363944));
        pages(repeated(".layout{display:flex;color:#123456;}\n",363944));
        pages(repeated("x\n",100000)); pages(repeated("x\r\n",100000));
        pages(repeated("a",4095)+"\r\nend");
        pages(repeated("a",4095)+"\uD83D\uDE00end");
        pages(repeated("text\n",8*1024*1024));
        TextDocument doc = new TextDocument("İx HELLO привет world Hello ПРИВЕТ");
        check(doc.find("hello",0)==3,"Unicode folding changed offsets");
        check(doc.find("hello",8)==22,"next match");
        check(doc.find("hello",27)==3,"wrapped match");
        check(doc.find("ПРИВЕТ",0)==9,"Cyrillic case folding");
        check(doc.find("missing",0)==-1,"missing match");
        check(doc.find("",0)==-1,"empty query");
        check(doc.find(repeated("x",100),0)==-1,"query longer than document");
        TextDocument boundary = new TextDocument(repeated("a",4094)+"NeEdLe"+repeated("z",300));
        check(boundary.find("needle",0)==4094,"match across page boundary");
        check(boundary.pageAt(4094)==0 && boundary.pageAt(4097)==1,"boundary pages");
        String source = repeated("a",363944)+"b";
        check(new TextDocument(source).find(repeated("a",4096)+"b",0)==source.length()-4097,"linear repeated-prefix search");
        Random random = new Random(23);
        String alphabet = "abcXYZ ПрИвет012\n";
        for (int test=0;test<100;test++) {
            StringBuilder text=new StringBuilder();
            for(int i=0;i<1000;i++)text.append(alphabet.charAt(random.nextInt(alphabet.length())));
            String query=text.substring(300,307); int from=random.nextInt(1001);
            String lower=text.toString().toLowerCase(java.util.Locale.ROOT);
            int expected=lower.indexOf(query.toLowerCase(java.util.Locale.ROOT),from);
            if(expected<0)expected=lower.indexOf(query.toLowerCase(java.util.Locale.ROOT));
            check(new TextDocument(text.toString()).find(query,from)==expected,"random search");
        }
        Thread.currentThread().interrupt();
        try { boundary.find("needle",0); throw new AssertionError("search ignored cancellation"); }
        catch(CancellationException expected) { checks++; }
        finally { Thread.interrupted(); }
        Thread.currentThread().interrupt();
        try { new TextDocument("content"); throw new AssertionError("pagination ignored cancellation"); }
        catch(CancellationException expected) { checks++; }
        finally { Thread.interrupted(); }
        System.out.println("PASS text document: " + checks + " checks in " + ((System.nanoTime()-started)/1000000) + " ms");
    }
}
