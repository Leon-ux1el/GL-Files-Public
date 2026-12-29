package com.gl.files;
import java.util.*;
/** One directory at a time, including parents omitted by ZIP creators. */
final class ArchiveTree {
 static String path(String name) {
  String n=name.replace('\\','/');while(n.startsWith("./"))n=n.substring(2);return n;
 }
 static List<ArchiveEngine.Item> children(List<ArchiveEngine.Item> items,String prefix) {
  Map<String,ArchiveEngine.Item> children=new LinkedHashMap<>();
  for(ArchiveEngine.Item item:items) {
   String n=path(item.name);if(!n.startsWith(prefix)||n.equals(prefix))continue;
   String tail=n.substring(prefix.length());if(tail.isEmpty())continue;
   int slash=tail.indexOf('/');boolean dir=slash>=0||item.directory;
   String key=prefix+(slash>=0?tail.substring(0,slash+1):tail+(dir?"/":""));
   if(key.equals(prefix)||key.equals("./"))continue;
   if(!children.containsKey(key))children.put(key,new ArchiveEngine.Item(dir?key:item.name,dir,dir?-1:item.size));
  }
  List<ArchiveEngine.Item> result=new ArrayList<>(children.values());
  result.sort((a,b)->a.directory!=b.directory?(a.directory?-1:1):a.name.compareToIgnoreCase(b.name));return result;
 }
 static String parent(String prefix){String s=prefix.endsWith("/")?prefix.substring(0,prefix.length()-1):prefix;int i=s.lastIndexOf('/');return i<0?"":s.substring(0,i+1);}
}
