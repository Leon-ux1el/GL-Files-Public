package com.gl.files;
import java.io.*;import java.nio.file.*;import java.nio.file.attribute.*;import java.util.*;
/** Snapshot the confirmed contents; never follow a trash-directory link or delete newer entries. */
final class TrashOps {
 static final String NAME=".GLFilesTrash";
 static final class Entry {
  final File bin,file;final long modified;final Object key;
  Entry(File b,File f)throws IOException{bin=b;file=f;BasicFileAttributes a=Files.readAttributes(f.toPath(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);modified=a.lastModifiedTime().toMillis();key=a.fileKey();}
 }
 static final class Snapshot {final List<Entry> entries=new ArrayList<>();final List<String> errors=new ArrayList<>();}
 static final class Result {int deleted;final List<String> errors=new ArrayList<>();}
 static Snapshot scan(List<File> roots){
  Snapshot result=new Snapshot();Set<String> seen=new HashSet<>();
  for(File root:roots)try{
   File bin=new File(root.getCanonicalFile(),NAME);if(!seen.add(bin.getPath()))continue;
   if(Files.isSymbolicLink(bin.toPath()))throw new IOException("Корзина является ссылкой: "+bin);
   if(!bin.exists())continue;if(!bin.isDirectory())throw new IOException("Корзина недоступна: "+bin);
   File[] files=bin.listFiles();if(files==null)throw new IOException("Нет доступа к корзине: "+bin);
   for(File f:files)result.entries.add(new Entry(bin,f));
  }catch(Exception e){result.errors.add(e.getMessage()==null?e.toString():e.getMessage());}
  return result;
 }
 static Result clear(Snapshot snapshot){
  Result result=new Result();result.errors.addAll(snapshot.errors);
  for(Entry entry:snapshot.entries)try{
   if(Files.isSymbolicLink(entry.bin.toPath())||!entry.bin.getCanonicalFile().equals(entry.bin))throw new IOException("Путь корзины изменился: "+entry.bin);
   if(!entry.file.getParentFile().equals(entry.bin))throw new IOException("Неверный путь элемента корзины");
   if(!Files.exists(entry.file.toPath(),LinkOption.NOFOLLOW_LINKS))continue;
   BasicFileAttributes now=Files.readAttributes(entry.file.toPath(),BasicFileAttributes.class,LinkOption.NOFOLLOW_LINKS);
   if(now.lastModifiedTime().toMillis()!=entry.modified||(entry.key!=null&&!entry.key.equals(now.fileKey())))throw new IOException("Элемент изменился, пропущен: "+entry.file.getName());
   FileOps.deleteTree(entry.file);result.deleted++;
  }catch(Exception e){result.errors.add(e.getMessage()==null?e.toString():e.getMessage());}
  return result;
 }
}
