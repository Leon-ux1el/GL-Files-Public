package com.gl.files;
import android.content.*;import android.database.*;import android.net.Uri;import android.provider.DocumentsContract;
import java.io.*;import java.util.*;

/** Uses only direct application access or URI grants issued by Android. */
public final class ProtectedFolders {
 public static final String AUTH="com.android.externalstorage.documents";
 public static class Node {public Uri uri;public String name;public boolean directory;public long size;public int flags;Node(Uri u,String n,boolean d,long s,int f){uri=u;name=n;directory=d;size=s;flags=f;}}
 public static boolean restricted(File file){try{String p=file.getCanonicalPath();for(String suffix:new String[]{"/Android/data","/Android/obb"})if(p.endsWith(suffix))return true;}catch(IOException ignored){}return false;}
 public static String id(File target,Context c)throws IOException {for(File root:MainActivity.storageRoots(c))if(FileOps.inside(target,root)){String volume=root.equals(android.os.Environment.getExternalStorageDirectory())?"primary":root.getName();String suffix=target.getCanonicalPath().substring(root.getCanonicalPath().length());return volume+":"+(suffix.startsWith("/")?suffix.substring(1):suffix);}throw new IOException("Неизвестный накопитель");}
 public static Uri initial(String id){return DocumentsContract.buildDocumentUri(AUTH,id);}
 public static Uri granted(Context c,String target){Uri best=null;int length=-1;for(UriPermission permission:c.getContentResolver().getPersistedUriPermissions()){Uri tree=permission.getUri();if(!permission.isReadPermission()||!AUTH.equals(tree.getAuthority())||!DocumentsContract.isTreeUri(tree))continue;try{String parent=DocumentsContract.getTreeDocumentId(tree);if((target.equals(parent)||target.startsWith(parent+"/"))&&parent.length()>length){best=DocumentsContract.buildDocumentUriUsingTree(tree,target);length=parent.length();}}catch(Exception ignored){}}return best;}
 public static ArrayList<Node> children(Context context,Uri folder)throws IOException {
  String id=DocumentsContract.getDocumentId(folder);Uri children=DocumentsContract.buildChildDocumentsUriUsingTree(folder,id);ArrayList<Node> out=new ArrayList<>();
  try(Cursor c=context.getContentResolver().query(children,new String[]{DocumentsContract.Document.COLUMN_DOCUMENT_ID,DocumentsContract.Document.COLUMN_DISPLAY_NAME,DocumentsContract.Document.COLUMN_MIME_TYPE,DocumentsContract.Document.COLUMN_SIZE,DocumentsContract.Document.COLUMN_FLAGS},null,null,null)){
   if(c==null)throw new IOException("Провайдер не вернул список папки");while(c.moveToNext()){String child=c.getString(0),name=c.getString(1);if(child==null||name==null)continue;boolean dir=DocumentsContract.Document.MIME_TYPE_DIR.equals(c.getString(2));out.add(new Node(DocumentsContract.buildDocumentUriUsingTree(folder,child),name,dir,c.isNull(3)?-1:c.getLong(3),c.getInt(4)));}
  }catch(SecurityException e){throw new IOException("Android не предоставил доступ к этой папке",e);}catch(RuntimeException e){throw new IOException("Системный провайдер отказал в чтении: "+e.getMessage(),e);}
  out.sort((a,b)->a.directory!=b.directory?(a.directory?-1:1):a.name.compareToIgnoreCase(b.name));return out;
 }
 public static void copyToLocal(Context c,Node source,File destination)throws Exception {
  if(destination.exists())throw new IOException("Файл или папка с таким именем уже есть");File stage=new File(destination.getParentFile(),".gl-part-"+UUID.randomUUID());
  try{copyNode(c,source,stage,new HashSet<>(),0);java.nio.file.Files.move(stage.toPath(),destination.toPath());}finally{if(stage.exists())FileOps.deleteTree(stage);}
 }
 static void copyNode(Context c,Node source,File destination,Set<String> seen,int depth)throws Exception {
  if(depth>128||!seen.add(source.uri.toString()))throw new IOException("Слишком глубокая или повторяющаяся структура папок");
  if(source.directory){if(!destination.mkdir())throw new IOException("Не удалось создать папку");for(Node child:children(c,source.uri)){FileOps.validName(child.name);copyNode(c,child,new File(destination,child.name),seen,depth+1);}}
  else try(InputStream in=c.getContentResolver().openInputStream(source.uri);OutputStream out=new FileOutputStream(destination)){if(in==null)throw new IOException("Файл недоступен");FileOps.transfer(in,out,Long.MAX_VALUE);}
 }
}
