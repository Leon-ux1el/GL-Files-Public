package com.gl.files;

import java.io.*;
import java.nio.file.*;
import java.security.*;
import java.text.SimpleDateFormat;
import java.util.*;

/** Runs in the Shizuku service. No command strings, chmod or privilege changes. */
final class ProtectedWriteOps {
 interface Guard { File check(String path) throws IOException; }
 static final class Snapshot {
  final boolean exists,directory; final long size,modified;
  Snapshot(File f){exists=Files.exists(f.toPath(),LinkOption.NOFOLLOW_LINKS);directory=f.isDirectory();size=f.length();modified=f.lastModified();}
  Snapshot(boolean e,boolean d,long s,long m){exists=e;directory=d;size=s;modified=m;}
  boolean matches(File f){Snapshot now=new Snapshot(f);return exists==now.exists&&(!exists||(directory==now.directory&&size==now.size&&modified==now.modified));}
 }
 private final Guard guard;
 ProtectedWriteOps(Guard guard){this.guard=guard;}
 File check(File f)throws IOException{return guard.check(f.getPath());}
 static boolean present(File f){return Files.exists(f.toPath(),LinkOption.NOFOLLOW_LINKS);}
 private void writableParent(File f)throws IOException{
  File parent=check(f.getParentFile());
  if(!parent.isDirectory()||!parent.canWrite()||!parent.canExecute())throw new IOException("Android отказал в записи в папку: "+parent);
 }
 private void unchanged(File dest,Snapshot expected)throws IOException{
  check(dest);if(!expected.matches(dest))throw new IOException("Файл назначения изменился после подтверждения. Обнови папку и повтори операцию.");
 }
 static byte[] digest(File file)throws Exception{
  MessageDigest hash=MessageDigest.getInstance("SHA-256");byte[] bytes=new byte[65536];
  try(InputStream in=new FileInputStream(file)){int n;while((n=in.read(bytes))!=-1)hash.update(bytes,0,n);}return hash.digest();
 }
 private File backup(File dest,Snapshot original)throws Exception{
  File base=check(new File(dest.getParentFile(),".GLFilesBackups"));
  if(!present(base))Files.createDirectory(base.toPath());
  if(!base.isDirectory())throw new IOException("Папка резервных копий недоступна");
  String key=new SimpleDateFormat("yyyyMMdd-HHmmss",Locale.ROOT).format(new Date())+"-"+UUID.randomUUID();
  File version=check(new File(base,key));Files.createDirectory(version.toPath());
  File copy=check(new File(version,dest.getName()));
  try{
   try(InputStream in=new FileInputStream(dest);FileOutputStream out=new FileOutputStream(copy)){
    long size=FileOps.transfer(in,out,Long.MAX_VALUE);out.getFD().sync();
    if(size!=original.size)throw new IOException("Исходный файл изменился во время резервного копирования");
   }
   unchanged(dest,original);
   if(!MessageDigest.isEqual(digest(dest),digest(copy)))throw new IOException("Не удалось проверить резервную копию");
   return copy;
  }catch(Exception e){Files.deleteIfExists(copy.toPath());Files.deleteIfExists(version.toPath());throw e;}
 }
 synchronized String write(String path,InputStream source,long expectedLength,Snapshot expected)throws Exception{
  File dest=check(new File(path));writableParent(dest);unchanged(dest,expected);
  if(expected.exists&&(expected.directory||!dest.isFile()||!dest.canRead()))throw new IOException("Нельзя заменить папку или недоступный для чтения файл");
  File stage=File.createTempFile(".gl-part-",".upload",dest.getParentFile());File backup=null;
  try{
   check(stage);
   try(FileOutputStream out=new FileOutputStream(stage)){
    long total=FileOps.transfer(source,out,Long.MAX_VALUE);out.getFD().sync();
    if(expectedLength>=0&&total!=expectedLength)throw new IOException("Размер источника изменился или копирование прервано");
   }
   unchanged(dest,expected);writableParent(dest);
   if(expected.exists)backup=backup(dest,expected);
   unchanged(dest,expected);check(stage);
   try{
    if(expected.exists)Files.move(stage.toPath(),dest.toPath(),StandardCopyOption.ATOMIC_MOVE,StandardCopyOption.REPLACE_EXISTING);
    else Files.move(stage.toPath(),dest.toPath());
   }catch(AtomicMoveNotSupportedException e){throw new IOException("Файловая система не поддерживает безопасную замену. Оригинал сохранён.",e);}
   return backup==null?"":backup.getPath();
  }catch(Exception e){if(backup!=null)throw new IOException((e.getMessage()==null?e.toString():e.getMessage())+"\nРезервная копия: "+backup,e);throw e;}
  finally{Files.deleteIfExists(stage.toPath());}
 }
 synchronized void mkdir(String path)throws IOException{
  File f=check(new File(path));writableParent(f);if(present(f))throw new IOException("Имя уже занято");Files.createDirectory(f.toPath());
 }
 synchronized void rename(String path,String name,Snapshot expected)throws IOException{
  FileOps.validName(name);File src=check(new File(path));unchanged(src,expected);writableParent(src);
  if(!expected.exists)throw new IOException("Объект не найден");if(name.equals(src.getName()))return;File dest=check(new File(src.getParentFile(),name));
  if(present(dest))throw new IOException("Объект с таким именем уже существует. Переименование не заменяет файлы.");
  Files.move(src.toPath(),dest.toPath());
 }
 private int inspectTree(File file,int depth,int count)throws IOException{
  check(file);if(depth>64||++count>100000)throw new IOException("Превышен предел вложенности или количества файлов");writableParent(file);
  if(file.isDirectory()){
   File[] children=file.listFiles();if(children==null)throw new IOException("Нет права чтения папки: "+file);
   for(File child:children)count=inspectTree(child,depth+1,count);
  }return count;
 }
 private void erase(File file)throws IOException{
  check(file);if(file.isDirectory()){
   File[] children=file.listFiles();if(children==null)throw new IOException("Нет доступа к папке: "+file);
   for(File child:children)erase(child);
  }Files.delete(file.toPath());
 }
 synchronized void delete(String path,Snapshot expected)throws IOException{
  File file=check(new File(path));unchanged(file,expected);if(!expected.exists)throw new IOException("Объект не найден");inspectTree(file,0,0);unchanged(file,expected);erase(file);
 }
}
