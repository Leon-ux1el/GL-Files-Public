package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public final class ArchiveBrowserTest {
 static void yes(boolean ok,String message){if(!ok)throw new AssertionError(message);}
 public static void main(String[] args)throws Exception{
  List<ArchiveEngine.Item> entries=new ArrayList<>();
  entries.add(new ArchiveEngine.Item("./Музыка/Альбом/song.mp3",false,19));
  entries.add(new ArchiveEngine.Item("Музыка/empty/",true,0));
  entries.add(new ArchiveEngine.Item("hello.txt",false,5));
  for(int i=0;i<12000;i++)entries.add(new ArchiveEngine.Item("many/"+i+".txt",false,i));
  List<ArchiveEngine.Item> roots=ArchiveTree.children(entries,"");
  yes(roots.size()==3,"Implicit parents deduplicated");
  yes(ArchiveTree.children(entries,"many/").size()==12000,"No 10000-row truncation");
  yes(ArchiveTree.children(entries,"Музыка/").size()==2,"Unicode nested folders");
  yes(ArchiveTree.children(entries,"Музыка/Альбом/").get(0).name.equals("./Музыка/Альбом/song.mp3"),"Original file path preserved");
  yes(ArchiveTree.parent("Музыка/Альбом/").equals("Музыка/"),"Parent navigation");
  yes(ArchiveTree.parent("Музыка/").equals(""),"Return to root");
  File root=Files.createTempDirectory("gl-browser-").toFile();
  try{
   File zip=new File(root,"implicit.zip");
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(zip))){
    z.putNextEntry(new ZipEntry("./Музыка/Альбом/song.mp3"));z.write(new byte[]{1,2,3});z.closeEntry();
    z.putNextEntry(new ZipEntry("other.txt"));z.write(5);z.closeEntry();
   }
   File out=new File(root,"chosen");ArchiveEngine.extract(zip,out,new char[0],Collections.singleton("Музыка/"),n->{});
   yes(new File(out,"Музыка/Альбом/song.mp3").length()==3,"Extract implicit folder with ./ prefix");
   yes(!new File(out,"other.txt").exists(),"Other files not extracted");
   File preview=new File(root,"preview");ArchiveEngine.extract(zip,preview,new char[0],Collections.singleton("./Музыка/Альбом/song.mp3"),n->{});
   yes(new File(preview,"Музыка/Альбом/song.mp3").length()==3,"Single-entry preview");
   // Force output budget failure without filling disk; transactional cleanup remains mandatory.
   ArchiveEngine.Limited limited=new ArchiveEngine.Limited(new ByteArrayOutputStream(),2);
   boolean rejected=false;try{limited.write(new byte[3]);}catch(IOException e){rejected=true;}yes(rejected,"Budget failure");
  }finally{FileOps.deleteTree(root);}
  System.out.println("PASS archive browser: 10 checks");
 }
}
