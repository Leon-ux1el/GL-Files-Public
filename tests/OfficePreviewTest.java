package com.gl.files;
import java.io.*;import java.nio.file.*;import java.nio.charset.StandardCharsets;import java.util.*;
public final class OfficePreviewTest {
 static int checks;static void yes(boolean b,String name){checks++;if(!b)throw new AssertionError(name);}
 public static void main(String[] args)throws Exception{
  Path root=Paths.get("tests/office");String word=WordHtml.read(Files.readAllBytes(root.resolve("word.docx"))).html;
  yes(word.contains("<table")&&word.contains("colspan='3'"),"DOCX merged tables");yes(word.contains("data:image/png;base64,"),"DOCX embedded image");yes(word.contains("data:image/svg+xml;base64,"),"DOCX chart");yes(word.contains("Рабочий отчёт")&&word.contains("background:#fff;color:#000"),"DOCX page with black default text");
  String book=BookHtml.read(Files.readAllBytes(root.resolve("book.xlsx")));
  yes(book.contains("Продажи")&&book.contains("Динамика")&&book.contains("Доли"),"All sheet tabs");yes(book.contains("colspan='4'"),"XLSX merged cells");yes(book.contains("02.12.2026"),"Excel date format");yes(book.contains("91")&&book.contains("%"),"Excel percentage format");yes(book.contains("data:image/png;base64,"),"Excel embedded image");
  yes(book.split("data:image/svg\\+xml;base64,",-1).length==4,"Excel bar, line and pie charts using worksheet values");yes(book.contains("-12.50"),"Colour format is not misread as date");yes(book.contains("=SUM(B2:B5)"),"Uncached formula shown explicitly");
  String escaped=WordHtml.read(Files.readAllBytes(root.resolve("escaping.docx"))).html;
  yes(!escaped.contains("<script>window.BAD")&&escaped.contains("&lt;script&gt;window.BAD"),"Escaped DOCX input");yes(OfficeXml.xml("'\"").equals("&#39;&quot;"),"Attribute escaping");
  Map<String,byte[]> malicious=new HashMap<>();malicious.put("bad.xml","<!DOCTYPE x [<!ENTITY e SYSTEM 'file:///etc/passwd'>]><x>&e;</x>".getBytes(StandardCharsets.UTF_8));boolean blocked=false;try{OfficeXml.parse(malicious,"bad.xml");}catch(Exception e){blocked=true;}yes(blocked,"DTD blocked");
  Files.createDirectories(Paths.get("build/office"));String fonts=new String(Files.readAllBytes(Paths.get("app/src/main/assets/office-fonts/office-fonts.css")),StandardCharsets.UTF_8);
  Files.write(Paths.get("build/office/word.html"),word.replace("<style>","<style>"+fonts).getBytes(StandardCharsets.UTF_8));Files.write(Paths.get("build/office/book.html"),book.replace("<style>","<style>"+fonts).getBytes(StandardCharsets.UTF_8));Files.write(Paths.get("build/office/escaping.html"),escaped.getBytes(StandardCharsets.UTF_8));
  System.out.println("PASS office preview: "+checks+" checks");
 }
}
