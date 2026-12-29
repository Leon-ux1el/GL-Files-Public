package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public final class LargeArchiveTest {
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("gl-large-").toFile();
  long size=2L*1024*1024*1024+1024*1024;
  try{
   File gz=new File(root,"large.bin.gz");byte[] block=new byte[1024*1024];
   try(GZIPOutputStream z=new GZIPOutputStream(new FileOutputStream(gz),65536)){for(long n=0;n<size;n+=block.length)z.write(block);}
   File out=new File(root,"out");ArchiveEngine.extract(gz,out,new char[0],null,n->{});
   if(new File(out,"large.bin").length()!=size)throw new AssertionError("Extraction >2 GiB failed");
   FileOps.deleteTree(out);
   // Sparse TAR has a payload exceeding the old 2 GiB listing limit.
   File tar=new File(root,"large.tar");org.apache.commons.compress.archivers.tar.TarArchiveEntry entry=new org.apache.commons.compress.archivers.tar.TarArchiveEntry("large.bin");entry.setSize(size);byte[] header=new byte[512];entry.writeEntryHeader(header);
   try(RandomAccessFile f=new RandomAccessFile(tar,"rw")){f.write(header);f.seek(512+size);f.write(new byte[1024]);}
   if(ArchiveEngine.list(tar,new char[0]).get(0).size!=size)throw new AssertionError("Large TAR listing failed");
   System.out.println("PASS large archives: extracted "+size+" bytes; listed TAR >2 GiB");
  }finally{FileOps.deleteTree(root);}
 }
}
