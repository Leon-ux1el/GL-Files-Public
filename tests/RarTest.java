package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;
public class RarTest {
 public static void main(String[] args)throws Exception{int checks=0;File root=Files.createTempDirectory("gl-rar-").toFile();try{for(String name:new String[]{"rar4.rar","rar5.rar"}){File f=new File("tests/fixtures",name);List<ArchiveEngine.Item> items=ArchiveEngine.list(f,new char[0]);if(items.isEmpty())throw new AssertionError("Empty list "+name);checks++;File dest=new File(root,name);ArchiveEngine.extract(f,dest,new char[0],null,n->{});for(ArchiveEngine.Item e:items)if(!e.directory){File output=new File(dest,e.name);if(!output.isFile()||output.length()!=e.size)throw new AssertionError("RAR extract "+name+" "+e.name);checks++;}System.out.println(name+" OK: "+items.size()+" entries");}System.out.println("PASS RAR: "+checks+" checks");}finally{FileOps.deleteTree(root);}}
}
