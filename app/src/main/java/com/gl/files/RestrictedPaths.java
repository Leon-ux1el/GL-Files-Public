package com.gl.files;
import java.io.*;
/** Only shared Android/data and Android/obb. Canonicalization rejects escaping symlinks. */
public final class RestrictedPaths {
 public static boolean allowed(String p){return p!=null&&p.matches("/storage/(?:emulated/[0-9]+|[A-Za-z0-9]+-[A-Za-z0-9]+)/Android/(?:data|obb)(?:/[^\\x00]*)?")&&!p.contains("/../")&&!p.endsWith("/..")&&!p.contains("/./")&&!p.endsWith("/.");}
 public static File check(String path)throws IOException {File f=new File(path).getCanonicalFile();if(!allowed(f.getPath()))throw new IOException("Разрешены только Android/data и Android/obb общих накопителей");return f;}

 public static boolean mutationAllowed(String path){
  if(!allowed(path))return false;
  String tail=path.replaceFirst("^/storage/(?:emulated/[0-9]+|[A-Za-z0-9]+-[A-Za-z0-9]+)/Android/(?:data|obb)/?","");
  String[] parts=tail.split("/");return parts.length>=2&&!parts[0].isEmpty()&&!parts[1].isEmpty();
 }
 public static File secure(String path)throws IOException{
  if(!allowed(path))throw new IOException("Недопустимый путь");
  File raw=new File(path).getAbsoluteFile();
  for(File cursor=raw;cursor!=null&&!cursor.getName().equals("Android");cursor=cursor.getParentFile())
   if(java.nio.file.Files.isSymbolicLink(cursor.toPath()))throw new IOException("Изменение через символическую ссылку запрещено");
  return check(path);
 }
 public static File mutable(String path)throws IOException{
  File file=secure(path);
  if(!mutationAllowed(file.getPath()))throw new IOException("Изменять можно содержимое папки приложения внутри Android/data или Android/obb. Корни накопителей и папки приложений защищены.");
  return file;
 }
}
