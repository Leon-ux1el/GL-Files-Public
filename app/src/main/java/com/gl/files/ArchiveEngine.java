package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;
import net.lingala.zip4j.ZipFile;import net.lingala.zip4j.model.*;import net.lingala.zip4j.model.enums.*;
import org.apache.commons.compress.archivers.sevenz.*;import org.apache.commons.compress.archivers.tar.*;import org.apache.commons.compress.compressors.gzip.*;import org.apache.commons.compress.compressors.bzip2.*;import org.tukaani.xz.XZInputStream;
import com.github.junrar.Archive;import com.github.junrar.ArchiveOptions;import com.github.junrar.rarfile.FileHeader;

public final class ArchiveEngine {
 public static final long MAX=Long.MAX_VALUE;public static final int ENTRIES=100000;
 public static class Item {public final String name;public final boolean directory;public final long size;Item(String n,boolean d,long s){name=n;directory=d;size=s;}}
 public interface Progress {void update(String name);}
 public static boolean supports(String n){return ArchiveFormat.supports(n);}
 public static boolean supports(File f){return supports(f.getName())||!ArchiveFormat.signature(f).isEmpty();}
 static String kind(File f){String n=ArchiveFormat.cleanName(f.getName()).toLowerCase(Locale.ROOT);String magic=ArchiveFormat.signature(f);
  if(n.endsWith(".tar.gz")||n.endsWith(".tgz")||n.endsWith(".tar.bz2")||n.endsWith(".tbz2")||n.endsWith(".tar.xz")||n.endsWith(".txz"))return "tar";
  if(magic.equals("zip")||magic.equals("rar")||magic.equals("7z")||magic.equals("tar"))return magic;
  if(n.endsWith(".zip"))return "zip";if(n.endsWith(".7z"))return "7z";if(n.endsWith(".rar"))return "rar";if(n.endsWith(".tar"))return "tar";return "stream";
 }
 static SevenZFile seven(File f,char[] password)throws IOException{return SevenZFile.builder().setFile(f).setPassword(password.length==0?null:password).setMaxMemoryLimitKiB(128*1024).get();}
 static InputStream stream(File f)throws IOException{InputStream in=new BufferedInputStream(new FileInputStream(f));try{String n=ArchiveFormat.cleanName(f.getName()).toLowerCase(Locale.ROOT);String magic=ArchiveFormat.signature(f);if(magic.equals("gz")||n.endsWith(".gz")||n.endsWith(".tgz"))return new GzipCompressorInputStream(in);if(magic.equals("bz2")||n.endsWith(".bz2")||n.endsWith(".tbz2"))return new BZip2CompressorInputStream(in);if(magic.equals("xz")||n.endsWith(".xz")||n.endsWith(".txz"))return new XZInputStream(in,128*1024);return in;}catch(IOException e){in.close();throw e;}}
 static String streamName(File f){String n=ArchiveFormat.cleanName(f.getName());int i=n.lastIndexOf('.');return i>0?n.substring(0,i):n+".unpacked";}
 public static final class PasswordNeeded extends IOException {PasswordNeeded(){super("Архив защищён паролем");}}
 public static boolean passwordError(Throwable error){
  Set<Throwable> seen=Collections.newSetFromMap(new IdentityHashMap<Throwable,Boolean>());
  for(Throwable e=error;e!=null&&seen.add(e);e=e.getCause()){
   if(e instanceof PasswordNeeded||e instanceof org.apache.commons.compress.PasswordRequiredException||e instanceof com.github.junrar.exception.WrongPasswordException)return true;
   if(e instanceof net.lingala.zip4j.exception.ZipException&&((net.lingala.zip4j.exception.ZipException)e).getType()==net.lingala.zip4j.exception.ZipException.Type.WRONG_PASSWORD)return true;
  }return false;
 }
 public static void requirePassword(File file,char[] pass)throws Exception{
  String format=kind(file);
  if(format.equals("zip")){try(ZipFile zip=new ZipFile(file,pass)){
   if(zip.isEncrypted()&&pass.length==0)throw new PasswordNeeded();
   if(pass.length>0)for(net.lingala.zip4j.model.FileHeader h:zip.getFileHeaders())if(h.isEncrypted()&&!h.isDirectory()){try(InputStream in=zip.getInputStream(h)){in.read();}break;}
  }}
  else if(format.equals("rar")&&pass.length==0){try(Archive rar=new Archive(file,ArchiveOptions.builder().maxDictionarySize(128L*1024*1024).build())){if(rar.isPasswordProtected())throw new PasswordNeeded();}}
 }
 public static List<Item> list(File archive,char[] pass)throws Exception {ArrayList<Item> items=new ArrayList<>();String kind=kind(archive);
  if(kind.equals("zip")){try(ZipFile z=new ZipFile(archive,pass)){for(net.lingala.zip4j.model.FileHeader h:z.getFileHeaders()){items.add(new Item(h.getFileName(),h.isDirectory(),h.getUncompressedSize()));count(items.size());}}}
  else if(kind.equals("7z")){try(SevenZFile z=seven(archive,pass)){for(SevenZArchiveEntry e:z.getEntries()){items.add(new Item(e.getName(),e.isDirectory(),e.getSize()));count(items.size());}}}
  else if(kind.equals("rar")){try(Archive rar=new Archive(archive,ArchiveOptions.builder().password(pass).maxDictionarySize(128L*1024*1024).build())){for(FileHeader h:rar.getFileHeaders()){items.add(new Item(h.getFileName().replace('\\','/'),h.isDirectory(),h.getFullUnpackSize()));count(items.size());}}}
  else if(kind.equals("tar")){try(TarArchiveInputStream z=new TarArchiveInputStream(stream(archive))){TarArchiveEntry e;while((e=z.getNextEntry())!=null){items.add(new Item(e.getName(),e.isDirectory(),e.getSize()));count(items.size());}}}
  else items.add(new Item(streamName(archive),false,-1));return items;
 }
 static void count(int n)throws IOException {if(n>ENTRIES)throw new IOException("В архиве больше 100 000 записей");}
 static File output(File root,String name,boolean dir)throws IOException {if(name==null)throw new IOException("В архиве нет имени записи");String n=name.replace('\\','/');if(n.startsWith("/")||n.indexOf('\0')>=0||n.matches("^[a-zA-Z]:.*"))throw new IOException("Небезопасный путь архива");for(String part:n.split("/"))if(part.equals(".."))throw new IOException("Путь выходит за папку распаковки");File f=new File(root,n);if(!FileOps.inside(f,root))throw new IOException("Небезопасный путь архива");if(f.getCanonicalFile().equals(root.getCanonicalFile())){if(dir)return root;throw new IOException("Небезопасный путь архива");}File parent=dir?f:f.getParentFile();if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Не удалось создать папку");if(!dir&&!f.createNewFile())throw new IOException("Повторяющееся имя в архиве");return f;}
 static boolean wanted(String n,Set<String> selected){if(selected==null||selected.isEmpty())return true;n=ArchiveTree.path(n);for(String raw:selected){String s=ArchiveTree.path(raw);if(n.equals(s)||(s.endsWith("/")&&(n.startsWith(s)||n.equals(s.substring(0,s.length()-1)))))return true;}return false;}
 static class Limited extends FilterOutputStream {long written=0,limit;Limited(OutputStream o,long l){super(o);limit=l;}public void write(int b)throws IOException{if(++written>limit)throw new IOException("Недостаточно свободного места для распаковки");out.write(b);}public void write(byte[] b,int o,int n)throws IOException{if((written+=n)>limit)throw new IOException("Недостаточно свободного места для распаковки");out.write(b,o,n);}}
 public static long spaceBudget(File folder)throws IOException {long free=folder.getUsableSpace();long budget=free-16L*1024*1024;if(budget<=0)throw new IOException("Недостаточно свободного места");return budget;}
 public static void extract(File archive,File dest,char[] pass,Set<String> selected,Progress progress)throws Exception {
  if(dest.exists())throw new IOException("Папка назначения уже существует");File stage=new File(dest.getParentFile(),".gl-part-"+UUID.randomUUID());if(!stage.mkdir())throw new IOException("Нет доступа к папке назначения");long total=0;int count=0;
  try {long budget=spaceBudget(stage);String kind=kind(archive);
   if(kind.equals("zip")){try(ZipFile z=new ZipFile(archive,pass)){for(net.lingala.zip4j.model.FileHeader h:z.getFileHeaders()){count(++count);if(!wanted(h.getFileName(),selected))continue;progress.update(h.getFileName());File f=output(stage,h.getFileName(),h.isDirectory());if(!h.isDirectory())try(InputStream in=z.getInputStream(h);OutputStream out=new FileOutputStream(f)){total+=FileOps.transfer(in,out,budget-total);}}}}
   else if(kind.equals("7z")){try(SevenZFile z=seven(archive,pass)){SevenZArchiveEntry e;while((e=z.getNextEntry())!=null){count(++count);if(!wanted(e.getName(),selected))continue;progress.update(e.getName());File f=output(stage,e.getName(),e.isDirectory());if(!e.isDirectory())try(OutputStream out=new FileOutputStream(f)){InputStream in=new InputStream(){public int read()throws IOException{return z.read();}public int read(byte[] b,int o,int n)throws IOException{return z.read(b,o,n);}};total+=FileOps.transfer(in,out,budget-total);}}}}
   else if(kind.equals("rar")){try(Archive rar=new Archive(archive,ArchiveOptions.builder().password(pass).maxDictionarySize(128L*1024*1024).build())){for(FileHeader h:rar.getFileHeaders()){count(++count);String name=h.getFileName().replace('\\','/');if(h.getRedirection()!=null)throw new IOException("Ссылки RAR не распаковываются");if(!wanted(name,selected))continue;progress.update(name);File f=output(stage,name,h.isDirectory());if(!h.isDirectory())try(Limited out=new Limited(new FileOutputStream(f),budget-total)){rar.extractFile(h,out);total+=out.written;}}}}
   else if(kind.equals("tar")){try(TarArchiveInputStream z=new TarArchiveInputStream(stream(archive))){TarArchiveEntry e;while((e=z.getNextEntry())!=null){count(++count);if(!wanted(e.getName(),selected))continue;if(!e.isFile()&&!e.isDirectory())throw new IOException("Ссылки и специальные записи TAR не распаковываются");progress.update(e.getName());File f=output(stage,e.getName(),e.isDirectory());if(!e.isDirectory())try(OutputStream out=new FileOutputStream(f)){total+=FileOps.transfer(z,out,budget-total);}}}}
   else {String name=streamName(archive);File f=output(stage,name,false);try(InputStream in=stream(archive);OutputStream out=new FileOutputStream(f)){FileOps.transfer(in,out,budget);}}
   Files.move(stage.toPath(),dest.toPath());
  }finally{if(stage.exists())FileOps.deleteTree(stage);}
 }
 static void collect(File file,String name,List<Map.Entry<File,String>> items)throws IOException {if(Files.isSymbolicLink(file.toPath()))throw new IOException("Ссылки не включаются в архив");items.add(new AbstractMap.SimpleEntry<>(file,name));count(items.size());if(file.isDirectory()){File[] children=file.listFiles();if(children==null)throw new IOException("Нет доступа: "+file.getName());for(File c:children)collect(c,name+"/"+c.getName(),items);}}
 public static void create(List<File> sources,File dest,boolean seven,char[] pass,Progress progress)throws Exception {if(dest.exists())throw new IOException("Архив с таким именем уже есть");ArrayList<Map.Entry<File,String>> entries=new ArrayList<>();HashSet<String> roots=new HashSet<>();for(File f:sources){if(FileOps.inside(dest,f))throw new IOException("Сохрани архив вне выбранной папки");if(!roots.add(f.getName()))throw new IOException("Выбраны объекты с одинаковыми именами");collect(f,f.getName(),entries);}if(seven&&pass.length>0)throw new IOException("Пароль при создании поддерживается для ZIP");File stage=new File(dest.getParentFile(),".gl-part-"+UUID.randomUUID());
  try{if(seven){try(SevenZOutputFile z=new SevenZOutputFile(stage)){z.setContentCompression(SevenZMethod.LZMA2);for(Map.Entry<File,String> item:entries){File f=item.getKey();progress.update(item.getValue());SevenZArchiveEntry e=z.createArchiveEntry(f,item.getValue());z.putArchiveEntry(e);if(f.isFile())try(InputStream in=new FileInputStream(f)){byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1)z.write(b,0,n);}z.closeArchiveEntry();}}}
   else {try(ZipFile z=new ZipFile(stage,pass)){for(Map.Entry<File,String> item:entries){File f=item.getKey();progress.update(item.getValue());ZipParameters p=new ZipParameters();p.setFileNameInZip(item.getValue()+(f.isDirectory()?"/":""));p.setCompressionMethod(CompressionMethod.DEFLATE);p.setCompressionLevel(CompressionLevel.NORMAL);if(pass.length>0&&!f.isDirectory()){p.setEncryptFiles(true);p.setEncryptionMethod(EncryptionMethod.AES);p.setAesKeyStrength(AesKeyStrength.KEY_STRENGTH_256);}try(InputStream in=f.isDirectory()?new ByteArrayInputStream(new byte[0]):new FileInputStream(f)){z.addStream(in,p);}}}}
   Files.move(stage.toPath(),dest.toPath());
  }finally{if(stage.exists())stage.delete();}
 }
}
