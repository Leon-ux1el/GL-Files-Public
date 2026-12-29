package com.gl.files;
import java.io.*;import java.util.*;import java.nio.file.*;
public class RemoteTest {
 static int checks=0;static void yes(boolean b,String n){checks++;if(!b)throw new AssertionError(n);}interface Action{void run()throws Exception;}static void fails(Action a,String n)throws Exception{boolean failed=false;try{a.run();}catch(Exception e){failed=true;}yes(failed,n);}
 public static void main(String[] args)throws Exception{
  File local=File.createTempFile("gl-transfer-",".txt");Files.write(local.toPath(),"Сеть: Ганс + Леон".getBytes("UTF-8"));String suffix=UUID.randomUUID().toString().substring(0,8);
  try{for(String type:new String[]{"FTP","SMB","WebDAV HTTP"}){RemoteClient.Profile p=new RemoteClient.Profile();p.type=type;p.host="127.0.0.1";p.port=type.equals("FTP")?2121:type.equals("SMB")?1445:18080;p.user="leon";p.pass="test-pass";String base=type.equals("SMB")?"/TEST/":"/";
   try(RemoteClient c=new RemoteClient(p)){List<RemoteClient.Entry> list=c.list(base);yes(list.stream().anyMatch(x->x.name.equals("hello.txt")),type+" list");ByteArrayOutputStream out=new ByteArrayOutputStream();c.download(base+"hello.txt",out);yes(out.toString("UTF-8").equals("hello network"),type+" download");String name="Unicode_Леон_"+type.replace(' ','_')+suffix+".txt";long[] uploaded={0};c.upload(base+name,local,bytes->uploaded[0]+=bytes);yes(uploaded[0]==local.length(),type+" upload byte count");out.reset();c.download(base+name,out);yes(out.toString("UTF-8").equals("Сеть: Ганс + Леон"),type+" Unicode upload roundtrip");fails(()->c.upload(base+name,local),type+" collision rejected");String folder=base+"folder_"+type.replace(' ','_')+suffix;c.mkdir(folder);yes(c.list(base).stream().anyMatch(x->x.name.equals("folder_"+type.replace(' ','_')+suffix)&&x.directory),type+" mkdir");}
   p.pass="wrong";fails(()->{try(RemoteClient c=new RemoteClient(p)){c.list(base);}},type+" wrong password");
  }}finally{local.delete();}System.out.println("PASS network: "+checks+" checks");
 }
}
