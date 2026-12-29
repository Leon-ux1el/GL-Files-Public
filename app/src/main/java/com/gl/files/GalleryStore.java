package com.gl.files;
import android.content.Context;
import org.json.*;
import java.io.*;
import java.util.*;

/** Private snapshot avoids passing large photo lists through Android Binder. */
public final class GalleryStore {
 public static boolean image(File f){return f.isFile()&&f.getName().toLowerCase(Locale.ROOT).matches(".*\\.(jpg|jpeg|png|webp|gif|bmp|heic|heif|avif)$");}
 public static String save(Context c,List<File> ordered,File current)throws Exception {
  JSONArray paths=new JSONArray();boolean present=false;
  for(File f:ordered)if(image(f)){paths.put(f.getAbsolutePath());if(f.equals(current))present=true;}
  if(!present)paths.put(current.getAbsolutePath());
  File result=File.createTempFile("gl-gallery-",".json",c.getCacheDir());
  try(Writer out=new OutputStreamWriter(new FileOutputStream(result),"UTF-8")){out.write(paths.toString());}
  return result.getPath();
 }
 public static ArrayList<File> load(Context c,String path)throws Exception {
  File source=new File(path).getCanonicalFile();if(!FileOps.inside(source,c.getCacheDir())||!source.getName().startsWith("gl-gallery-"))throw new IOException("Недоступный список фотографий");
  byte[] bytes;try(InputStream in=new FileInputStream(source)){bytes=TextCodec.read(in,16*1024*1024);}
  JSONArray list=new JSONArray(new String(bytes,"UTF-8"));ArrayList<File> files=new ArrayList<>();HashSet<String> seen=new HashSet<>();
  for(int i=0;i<list.length();i++){File f=new File(list.getString(i)).getCanonicalFile();boolean allowed=false;for(File root:MainActivity.storageRoots(c))if(FileOps.inside(f,root))allowed=true;if(allowed&&seen.add(f.getPath())&&image(f))files.add(f);}
  return files;
 }
}
