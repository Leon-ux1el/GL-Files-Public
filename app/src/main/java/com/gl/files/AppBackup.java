package com.gl.files;

import java.io.*;import java.nio.file.*;import java.security.*;import java.util.*;import java.util.zip.*;

/** Exports original installed APK bytes; never reads an application's data directory. */
public final class AppBackup {
 public static final class Spec {public String packageName,label,version;public long versionCode;public final List<File> apks=new ArrayList<>();}
 public interface Progress {void update(String filename);}
 public static String safeName(String text){String clean=text==null?"App":text.replaceAll("[\\\\/:*?\"<>|\\p{Cntrl}]","_").trim();if(clean.isEmpty()||clean.equals(".")||clean.equals(".."))clean="App";if(clean.length()>60)clean=clean.substring(0,60);return clean;}
 public static File unique(File parent,String stem,String suffix){File f=new File(parent,stem+suffix);for(int i=2;f.exists();i++)f=new File(parent,stem+"_"+i+suffix);return f;}
 static String hash(byte[] digest){StringBuilder s=new StringBuilder();for(byte b:digest)s.append(String.format(Locale.ROOT,"%02x",b&255));return s.toString();}
 static long copy(InputStream in,OutputStream out,MessageDigest digest)throws IOException {byte[] b=new byte[65536];int n;long length=0;while((n=in.read(b))!=-1){digest.update(b,0,n);out.write(b,0,n);length+=n;}return length;}
 public static File export(Spec spec,File parent,Progress progress)throws Exception {
  if(spec.apks.isEmpty())throw new IOException("У приложения не найдены установочные APK");if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException("Нет доступа к папке резервных копий");
  ArrayList<File> sources=new ArrayList<>();HashSet<String> seen=new HashSet<>();long[] sizes=new long[spec.apks.size()],times=new long[spec.apks.size()];
  for(int i=0;i<spec.apks.size();i++){File f=spec.apks.get(i).getCanonicalFile();if(!f.isFile()||!f.canRead())throw new IOException("Android не разрешил прочитать APK: "+f.getName());if(!seen.add(f.getPath()))throw new IOException("Повторяющийся APK в комплекте");try(ZipFile zip=new ZipFile(f)){if(zip.getEntry("AndroidManifest.xml")==null)throw new IOException("Источник не является APK");}sizes[i]=f.length();times[i]=f.lastModified();sources.add(f);}
  boolean split=sources.size()>1;String suffix=split?"_APK_SET.zip":".apk";String stem=safeName(spec.label)+"_"+safeName(spec.packageName)+"_"+spec.versionCode;File dest=unique(parent,stem,suffix),stage=new File(parent,".gl-part-"+UUID.randomUUID());
  try{if(!split){progress.update(spec.label);try(InputStream in=new FileInputStream(sources.get(0));OutputStream out=new FileOutputStream(stage)){long n=copy(in,out,MessageDigest.getInstance("SHA-256"));if(n!=sizes[0])throw new IOException("Размер APK изменился во время копирования");}}
   else {Properties meta=new Properties();meta.setProperty("format","GL Files APK Set v1");meta.setProperty("package",spec.packageName==null?"":spec.packageName);meta.setProperty("label",spec.label==null?"":spec.label);meta.setProperty("versionName",spec.version==null?"":spec.version);meta.setProperty("versionCode",Long.toString(spec.versionCode));meta.setProperty("content","installation APK files only; no user data");meta.setProperty("apk.count",Integer.toString(sources.size()));
    try(ZipOutputStream out=new ZipOutputStream(new BufferedOutputStream(new FileOutputStream(stage)))){out.setLevel(Deflater.BEST_SPEED);for(int i=0;i<sources.size();i++){File source=sources.get(i);String name=i==0?"base.apk":String.format(Locale.ROOT,"split_%03d_%s.apk",i,safeName(source.getName().replaceFirst("(?i)\\.apk$","")));progress.update(name);out.putNextEntry(new ZipEntry(name));MessageDigest sha=MessageDigest.getInstance("SHA-256");long size;try(InputStream in=new FileInputStream(source)){size=copy(in,out,sha);}out.closeEntry();if(size!=sizes[i])throw new IOException("APK изменился во время копирования");meta.setProperty("apk."+i+".name",name);meta.setProperty("apk."+i+".size",Long.toString(size));meta.setProperty("apk."+i+".sha256",hash(sha.digest()));}
     StringWriter manifest=new StringWriter();meta.store(manifest,"GANS + LEON - installation files backup");out.putNextEntry(new ZipEntry("GL_BACKUP.properties"));out.write(manifest.toString().getBytes("UTF-8"));out.closeEntry();out.putNextEntry(new ZipEntry("README.txt"));out.write(("GL Files / GANS + LEON\n\nThis archive contains the original base.apk and ALL installed split APKs. Their signatures are unchanged.\nTo reinstall, extract the complete APK set and use an installer that supports split APK packages. Installing only base.apk may fail. This ZIP is not a single APK and is not a bundletool .apks archive.\n\nNo settings, accounts, saved games, caches, Android/data or Android/obb are included. Compatibility with another device/Android version is not guaranteed. Android system applications may depend on their original firmware.\n\nGL_BACKUP.properties lists SHA-256 checksums.\n").getBytes("UTF-8"));out.closeEntry();}
   }
   for(int i=0;i<sources.size();i++){File f=sources.get(i);if(!f.exists()||f.length()!=sizes[i]||f.lastModified()!=times[i])throw new IOException("Приложение обновилось во время копирования. Повтори операцию");}
   Files.move(stage.toPath(),dest.toPath());return dest;
  }finally{if(stage.exists())stage.delete();}
 }
}
