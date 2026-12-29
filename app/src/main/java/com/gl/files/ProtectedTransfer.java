package com.gl.files;

import android.content.*;
import android.database.Cursor;
import android.net.Uri;
import android.os.*;
import android.provider.*;
import java.io.*;
import java.nio.file.*;
import java.util.*;

/** App-side planning and source reads; all protected destinations use Binder operations. */
final class ProtectedTransfer {
 static final class Source {
  final String name;final boolean directory;final long size;final File local;final Uri uri;final String remote;
  Source(String n,boolean d,long s,File f,Uri u,String r){name=n;directory=d;size=s;local=f;uri=u;remote=r;}
  static Source local(File f){return new Source(f.getName(),f.isDirectory(),f.length(),f,null,null);}
  static Source remote(Bundle b){return new Source(b.getString("name"),b.getBoolean("dir"),b.getLong("size"),null,null,b.getString("path"));}
 }
 private static List<Source> clipboard=new ArrayList<>();
 static synchronized void copyLocal(List<File> files){List<Source> sources=new ArrayList<>();for(File f:files)sources.add(Source.local(f));clipboard=sources;}
 static synchronized void copyRemote(Bundle node){clipboard=new ArrayList<>(Collections.singletonList(Source.remote(node)));}
 static synchronized void copySources(List<Source> sources){clipboard=new ArrayList<>(sources);}
 static synchronized List<Source> clipboard(){return new ArrayList<>(clipboard);}
 static Source document(Context context,Uri uri)throws IOException{
  String[] columns={OpenableColumns.DISPLAY_NAME,OpenableColumns.SIZE,DocumentsContract.Document.COLUMN_MIME_TYPE};
  try(Cursor c=context.getContentResolver().query(uri,columns,null,null,null)){
   if(c==null||!c.moveToFirst())throw new IOException("Источник недоступен");
   String name=c.getString(0);FileOps.validName(name);String mime=c.getString(2);
   return new Source(name,DocumentsContract.Document.MIME_TYPE_DIR.equals(mime),c.isNull(1)?-1:c.getLong(1),null,uri,null);
  }catch(RuntimeException e){throw new IOException("Не удалось прочитать сведения об источнике",e);}
 }
 static final class Entry {
  final Source source;final String dest;final Bundle before;
  Entry(Source s,String d,Bundle b){source=s;dest=d;before=b;}
 }
 static final class Plan {
  final ArrayList<Entry> entries=new ArrayList<>();final Set<String> names=new HashSet<>();
  int files,replacements,folders;long bytes;
 }
 static List<Source> children(Context context,IBinder binder,Source source)throws Exception{
  List<Source> result=new ArrayList<>();
  if(source.local!=null){
   if(Files.isSymbolicLink(source.local.toPath()))throw new IOException("Копирование ссылок не поддерживается");
   File[] files=source.local.listFiles();if(files==null)throw new IOException("Нет доступа к источнику: "+source.local);
   for(File f:files)result.add(Source.local(f));
  }else if(source.remote!=null){for(Bundle node:ShizukuFiles.children(binder,source.remote))result.add(Source.remote(node));}
  else{
   Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(source.uri,DocumentsContract.getDocumentId(source.uri));
   String[] cols={DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE};
   try(Cursor c=context.getContentResolver().query(children,cols,null,null,null)){
    if(c==null)throw new IOException("Нет доступа к папке источника");
    while(c.moveToNext()){
     String name=c.getString(1);FileOps.validName(name);
     result.add(new Source(name,DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2)),c.isNull(3)?-1:c.getLong(3),null,DocumentsContract.buildDocumentUriUsingTree(source.uri,c.getString(0)),null));
    }
   }
  }return result;
 }
 static void add(Context c,IBinder binder,Plan plan,Source source,String parent,int depth)throws Exception{
  if(depth>64||plan.entries.size()>=100000)throw new IOException("Превышен предел вложенности или количества файлов");
  FileOps.validName(source.name);String dest=parent+"/"+source.name;
  if(source.local!=null&&Files.isSymbolicLink(source.local.toPath()))throw new IOException("Копирование ссылок не поддерживается");
  if(source.local!=null&&FileOps.inside(new File(dest),source.local))throw new IOException("Нельзя копировать объект в себя");
  if(source.remote!=null&&(dest.equals(source.remote)||dest.startsWith(source.remote+"/")))throw new IOException("Нельзя копировать объект в себя");
  if(!plan.names.add(dest))throw new IOException("Выбраны источники с одинаковыми именами: "+source.name);
  Bundle before=ShizukuFiles.stat(binder,dest);
  if(before.getBoolean("exists")&&before.getBoolean("dir")!=source.directory)throw new IOException("Имя занято объектом другого типа: "+dest);
  plan.entries.add(new Entry(source,dest,before));
  if(source.directory){if(!before.getBoolean("exists"))plan.folders++;for(Source child:children(c,binder,source))add(c,binder,plan,child,dest,depth+1);}
  else{plan.files++;if(before.getBoolean("exists"))plan.replacements++;if(source.size>0)plan.bytes+=source.size;}
 }
 static Plan plan(Context c,IBinder binder,List<Source> sources,String folder)throws Exception{
  if(sources.isEmpty())throw new IOException("Сначала выбери файлы для копирования");
  if(!ShizukuFiles.stat(binder,folder).getBoolean("write"))throw new IOException("Android не разрешает запись в эту папку через Shizuku");
  Plan plan=new Plan();for(Source source:sources)add(c,binder,plan,source,folder,0);return plan;
 }
 static ParcelFileDescriptor sourceFd(Context c,IBinder binder,Source source)throws Exception{
  if(source.remote!=null)return ShizukuFiles.readFd(binder,source.remote);
  if(source.local!=null){if(Files.isSymbolicLink(source.local.toPath()))throw new IOException("Источник стал ссылкой");return ParcelFileDescriptor.open(source.local,ParcelFileDescriptor.MODE_READ_ONLY);}
  ParcelFileDescriptor fd=c.getContentResolver().openFileDescriptor(source.uri,"r");if(fd==null)throw new IOException("Нет доступа к источнику");return fd;
 }
 interface Tick {void update(int finished,int total,String name);}
 static String execute(Context c,IBinder binder,Plan plan,Tick tick)throws Exception{
  int done=0,created=0;List<String> backups=new ArrayList<>();
  try{
   for(Entry entry:plan.entries){
    Source source=entry.source;tick.update(done,plan.files,source.name);
    if(source.directory){
     if(!entry.before.getBoolean("exists")){ShizukuFiles.mkdir(binder,entry.dest);created++;}
     else{Bundle now=ShizukuFiles.stat(binder,entry.dest);if(!now.getBoolean("exists")||!now.getBoolean("dir"))throw new IOException("Папка назначения изменилась: "+entry.dest);}
    }else{
     try(ParcelFileDescriptor fd=sourceFd(c,binder,source)){
      String backup=ShizukuFiles.write(binder,entry.dest,fd,source.size,entry.before);
      if(backup!=null&&!backup.isEmpty())backups.add(backup);
     }done++;
    }
   }
  }catch(Exception e){throw new IOException("Скопировано файлов: "+done+" из "+plan.files+". Создано папок: "+created+".\n"+(e.getMessage()==null?e.toString():e.getMessage())+backupMessage(backups),e);}
  tick.update(done,plan.files,"");return "Скопировано файлов: "+done+"\nСоздано папок: "+created+backupMessage(backups);
 }
 static String backupMessage(List<String> backups){
  if(backups.isEmpty())return "";StringBuilder s=new StringBuilder("\n\nРезервные копии старых файлов: ");s.append(backups.size());
  for(int i=0;i<Math.min(5,backups.size());i++)s.append("\n").append(backups.get(i));
  if(backups.size()>5)s.append("\n…");return s.toString();
 }
}
