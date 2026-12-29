package com.gl.files;
import java.io.*;
import java.util.*;
final class ArchiveFormat {
 static String cleanName(String name){
  if(name==null)return "";
  String n=name;
  if(n.endsWith(".~"))n=n.substring(0,n.length()-2);
  else if(n.endsWith("~"))n=n.substring(0,n.length()-1);
  return n;
 }
 static boolean supports(String name){return cleanName(name).toLowerCase(Locale.ROOT).matches(".*\\.(zip|7z|rar|tar|gz|tgz|bz2|tbz2|xz|txz)$");}
 static String signature(File file){
  byte[] b=new byte[512];int n=0;
  try(InputStream in=new FileInputStream(file)){int got;while(n<b.length&&(got=in.read(b,n,b.length-n))>0)n+=got;}catch(IOException|SecurityException e){return "";}
  if(n>=4&&b[0]=='P'&&b[1]=='K'&&((b[2]==3&&b[3]==4)||(b[2]==5&&b[3]==6)||(b[2]==7&&b[3]==8)))return "zip";
  if(n>=7&&b[0]=='R'&&b[1]=='a'&&b[2]=='r'&&b[3]=='!'&&b[4]==26&&b[5]==7)return "rar";
  if(n>=6&&(b[0]&255)==0x37&&(b[1]&255)==0x7a&&(b[2]&255)==0xbc&&(b[3]&255)==0xaf&&(b[4]&255)==0x27&&(b[5]&255)==0x1c)return "7z";
  if(n>=2&&(b[0]&255)==31&&(b[1]&255)==139)return "gz";
  if(n>=3&&b[0]=='B'&&b[1]=='Z'&&b[2]=='h')return "bz2";
  if(n>=6&&(b[0]&255)==253&&b[1]=='7'&&b[2]=='z'&&b[3]=='X'&&b[4]=='Z'&&b[5]==0)return "xz";
  if(n>=262&&b[257]=='u'&&b[258]=='s'&&b[259]=='t'&&b[260]=='a'&&b[261]=='r')return "tar";
  return "";
 }
 static String mime(String kind){
  switch(kind){case "zip":return "application/zip";case "7z":return "application/x-7z-compressed";case "rar":return "application/vnd.rar";case "tar":return "application/x-tar";case "gz":return "application/gzip";case "bz2":return "application/x-bzip2";case "xz":return "application/x-xz";default:return null;}
 }
 static List<String> aliases(String mime){
  switch(mime){
   case "application/zip":case "application/x-zip-compressed":return Arrays.asList("application/zip","application/x-zip-compressed");
   case "application/vnd.rar":case "application/x-rar-compressed":return Arrays.asList("application/vnd.rar","application/x-rar-compressed","application/x-rar");
   case "application/gzip":case "application/x-gzip":return Arrays.asList("application/gzip","application/x-gzip");
   default:return Collections.singletonList(mime);
  }
 }
 // A universal */* handler does not demonstrate support for an archive or document.
 static boolean specific(String declared,String actual){
  if(declared==null||declared.equals("*/*")||declared.equals("*"))return false;
  if(declared.equals(actual))return true;
  // IntentFilter stores a type wildcard as just its major type on some Android releases.
  int slash=actual.indexOf('/');String major=slash<0?actual:actual.substring(0,slash);
  return !major.equals("application")&&(declared.equals(major)||declared.equals(major+"/*"));
 }
}
