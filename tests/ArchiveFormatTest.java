package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public final class ArchiveFormatTest {
 static int checks;static void yes(boolean ok,String text){checks++;if(!ok)throw new AssertionError(text);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("gl-format-").toFile();
  try{
   String name="ColorOS-17-PLK110-1789230075256-18092026-AxisGSI.zip.~";
   File archive=new File(root,name);
   try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(archive))){z.putNextEntry(new ZipEntry("folder/test.txt"));z.write("works".getBytes("UTF-8"));z.closeEntry();}
   yes(ArchiveEngine.supports(name),"Exact screenshot filename is archive");
   yes(ArchiveEngine.kind(archive).equals("zip"),"Temporary name uses ZIP engine");
   yes(ArchiveEngine.list(archive,new char[0]).size()==1,"List temporary-name ZIP");
   File out=new File(root,"out");ArchiveEngine.extract(archive,out,new char[0],null,n->{});
   yes(new File(out,"folder/test.txt").length()==5,"Extract temporary-name ZIP");
   File unknown=new File(root,"no-extension");Files.copy(archive.toPath(),unknown.toPath());
   yes(ArchiveEngine.supports(unknown),"Magic recognizes unnamed archive");
   yes(ArchiveEngine.list(unknown,new char[0]).size()==1,"Open by content");
   yes(ArchiveFormat.supports("backup.TAR.GZ.~"),"Compound temporary name");
   yes(!ArchiveFormat.supports("not-an-archive.txt.~"),"No false suffix match");
   yes(!ArchiveFormat.specific("*/*","application/zip"),"Generic wildcard rejected");
   yes(!ArchiveFormat.specific("application/*","application/zip"),"Generic application handler rejected");
   yes(!ArchiveFormat.specific("application/octet-stream","application/zip"),"Binary generic handler rejected");
   yes(ArchiveFormat.specific("application/zip","application/zip"),"ZIP declaration accepted");
   yes(ArchiveFormat.specific("audio","audio/mpeg"),"Audio-category player accepted");
   yes(ArchiveFormat.aliases("application/zip").contains("application/x-zip-compressed"),"ZIP MIME aliases");
   File broken=new File(root,"unfinished.zip.~");Files.write(broken.toPath(),new byte[]{80,75,3,4});
   boolean failed=false;try{ArchiveEngine.list(broken,new char[0]);}catch(Exception e){failed=true;}yes(failed,"Incomplete ZIP rejected as invalid");
   System.out.println("PASS archive format: "+checks+" checks");
  }finally{FileOps.deleteTree(root);}
 }
}
