package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;
public final class ArchivePasswordTest {
 static int checks;static void yes(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("gl-password-").toFile();
  try{
   File source=new File(root,"file.txt");Files.write(source.toPath(),"secret content".getBytes("UTF-8"));
   File plain=new File(root,"plain.zip"),locked=new File(root,"locked.zip");
   ArchiveEngine.create(Collections.singletonList(source),plain,false,new char[0],n->{});
   ArchiveEngine.requirePassword(plain,new char[0]);yes(true,"Plain ZIP opens without password request");
   ArchiveEngine.create(Collections.singletonList(source),locked,false,"123secret".toCharArray(),n->{});
   boolean requested=false;try{ArchiveEngine.requirePassword(locked,new char[0]);}catch(Exception e){requested=ArchiveEngine.passwordError(e);}yes(requested,"Encrypted ZIP automatically requests password");
   ArchiveEngine.requirePassword(locked,"123secret".toCharArray());yes(true,"Entered password passes request gate");
   boolean gateWrong=false;try{ArchiveEngine.requirePassword(locked,"wrong".toCharArray());}catch(Exception e){gateWrong=ArchiveEngine.passwordError(e);}yes(gateWrong,"Wrong password rejected before browsing ZIP");
   File out=new File(root,"out");ArchiveEngine.extract(locked,out,"123secret".toCharArray(),null,n->{});yes(new File(out,"file.txt").length()==source.length(),"Password ZIP roundtrip");
   boolean wrong=false;try{ArchiveEngine.extract(locked,new File(root,"wrong"),"incorrect".toCharArray(),null,n->{});}catch(Exception e){wrong=ArchiveEngine.passwordError(e);}yes(wrong,"Wrong ZIP password classified for retry");yes(!new File(root,"wrong").exists(),"Failed password leaves no output");
   File broken=new File(root,"broken.zip");Files.write(broken.toPath(),new byte[]{80,75,3,4});
   boolean invalid=false;try{ArchiveEngine.requirePassword(broken,new char[0]);ArchiveEngine.list(broken,new char[0]);}catch(Exception e){invalid=!ArchiveEngine.passwordError(e);}yes(invalid,"Broken ZIP does not ask for password");
   yes(!ArchiveEngine.passwordError(new IOException("invalid stored block lengths")),"Compression errors are not password errors");
   File seven=new File(root,"plain.7z");ArchiveEngine.create(Collections.singletonList(source),seven,true,new char[0],n->{});ArchiveEngine.requirePassword(seven,new char[0]);yes(ArchiveEngine.list(seven,new char[0]).size()==1,"Plain 7z unchanged");
   yes(ArchiveEngine.passwordError(new IOException("wrapped",new org.apache.commons.compress.PasswordRequiredException("test.7z"))),"Encrypted 7z header exception detected");
   System.out.println("PASS archive passwords: "+checks+" checks");
  }finally{FileOps.deleteTree(root);}
 }
}
