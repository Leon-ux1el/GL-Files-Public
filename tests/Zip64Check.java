package com.gl.files;
import java.io.*;import java.util.*;
public class Zip64Check {
 public static void main(String[] args)throws Exception{
  File file=new File(args[0]),out=new File(args[1]);
  try{
   java.util.List<ArchiveEngine.Item> entries=ArchiveEngine.list(file,new char[0]);
   if(file.length()<=4294967296L||entries.size()!=2||entries.get(0).size!=4294968320L)throw new AssertionError("ZIP64 listing");
   ArchiveEngine.extract(file,out,new char[0],Collections.singleton("folder/tiny.txt"),n->{});
   if(new File(out,"folder/tiny.txt").length()!=19||new File(out,"huge.bin").exists())throw new AssertionError("ZIP64 selection");
   System.out.println("PASS: ZIP64 archive >4 GiB listed and selected file extracted");
  }finally{file.delete();if(out.exists())FileOps.deleteTree(out);}
 }
}
