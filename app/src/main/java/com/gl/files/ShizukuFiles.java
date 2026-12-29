package com.gl.files;
import android.os.*;
import java.io.*;
import java.util.*;
/** Scoped Binder service. Protected-path reads AND mutations run under its Shizuku UID. */
public final class ShizukuFiles extends Binder {
 static final String TOKEN="com.gl.files.ShizukuFiles.v2";
 static final int LIST=1,READ=2,INFO=3,STAT=4,WRITE=5,MKDIR=6,RENAME=7,DELETE=8;
 private final ProtectedWriteOps mutations=new ProtectedWriteOps(RestrictedPaths::secure);
 public ShizukuFiles(){attachInterface(null,TOKEN);}
 static Bundle describe(File f){
  Bundle b=new Bundle();b.putString("name",f.getName());b.putString("path",f.getPath());
  b.putBoolean("exists",ProtectedWriteOps.present(f));b.putBoolean("dir",f.isDirectory());b.putLong("size",f.length());b.putLong("modified",f.lastModified());
  boolean writable=false;try{RestrictedPaths.mutable(new File(f,".gl-capability").getPath());writable=f.isDirectory()&&f.canWrite()&&f.canExecute();}catch(IOException ignored){}
  b.putBoolean("write",writable);
  boolean change=false;try{RestrictedPaths.mutable(f.getPath());File parent=f.getParentFile();change=parent!=null&&parent.canWrite()&&parent.canExecute();}catch(IOException ignored){}
  b.putBoolean("change",change);return b;
 }
 static ProtectedWriteOps.Snapshot snapshot(Bundle b)throws IOException{
  if(b==null)throw new IOException("Нет подтверждённого состояния файла");
  return new ProtectedWriteOps.Snapshot(b.getBoolean("exists"),b.getBoolean("dir"),b.getLong("size"),b.getLong("modified"));
 }
 @Override protected boolean onTransact(int code,Parcel in,Parcel out,int flags)throws RemoteException{
  if(code==INTERFACE_TRANSACTION){out.writeString(TOKEN);return true;}
  if(code==16777115){if(out!=null)out.writeNoException();new Thread(()->System.exit(0)).start();return true;}
  if(code<LIST||code>DELETE)return super.onTransact(code,in,out,flags);
  in.enforceInterface(TOKEN);
  try{
   if(code==INFO){out.writeNoException();out.writeInt(android.os.Process.myUid());return true;}
   String path=in.readString();File f=RestrictedPaths.secure(path);
   if(code==STAT){Bundle state=describe(f);out.writeNoException();out.writeBundle(state);return true;}
   if(code==WRITE){
    RestrictedPaths.mutable(path);
    ParcelFileDescriptor descriptor=in.readParcelable(ShizukuFiles.class.getClassLoader());
    if(descriptor==null)throw new IOException("Источник не открыт");
    String backup;
    try(InputStream source=new ParcelFileDescriptor.AutoCloseInputStream(descriptor)){
     long length=in.readLong();Bundle before=in.readBundle(ShizukuFiles.class.getClassLoader());
     backup=mutations.write(path,source,length,snapshot(before));
    }
    out.writeNoException();out.writeString(backup);return true;
   }
   if(code==MKDIR){RestrictedPaths.mutable(path);mutations.mkdir(path);out.writeNoException();return true;}
   if(code==RENAME||code==DELETE){
    RestrictedPaths.mutable(path);String name=code==RENAME?in.readString():null;
    Bundle before=in.readBundle(ShizukuFiles.class.getClassLoader());
    if(code==RENAME)mutations.rename(path,name,snapshot(before));else mutations.delete(path,snapshot(before));
    out.writeNoException();return true;
   }
   if(code==READ){
    if(!f.isFile()||!f.canRead())throw new IOException("Нет права чтения файла");
    try(ParcelFileDescriptor fd=ParcelFileDescriptor.open(f,ParcelFileDescriptor.MODE_READ_ONLY)){
     out.writeNoException();out.writeParcelable(fd,0);
    }return true;
   }
   int offset=in.readInt();if(offset<0)throw new IOException("Неверная страница");
   File[] files=f.listFiles();if(files==null)throw new IOException("Android отказал в чтении папки (либо папка отсутствует). Это не пустая папка.");
   Arrays.sort(files,(a,b)->a.isDirectory()!=b.isDirectory()?(a.isDirectory()?-1:1):a.getName().compareToIgnoreCase(b.getName()));
   ArrayList<Bundle> rows=new ArrayList<>();
   for(int i=offset;i<Math.min(files.length,offset+200);i++){
    // Do not grant traversal or mutations through links returned by a foreign app.
    try{rows.add(describe(RestrictedPaths.secure(files[i].getPath())));}catch(IOException ignored){}
   }
   Bundle page=new Bundle();page.putParcelableArrayList("rows",rows);page.putInt("next",offset+200<files.length?offset+200:-1);
   out.writeNoException();out.writeBundle(page);return true;
  }catch(Exception e){
   out.setDataPosition(0);out.setDataSize(0);out.writeException(new IllegalStateException(e.getMessage()==null?e.toString():e.getMessage()));return true;
  }
 }
 interface Request{void write(Parcel p)throws Exception;}
 static Parcel call(IBinder binder,int code,Request request)throws Exception{
  if(binder==null||!binder.isBinderAlive())throw new IOException("Соединение Shizuku потеряно. Подключись повторно.");
  Parcel in=Parcel.obtain(),out=Parcel.obtain();boolean success=false;
  try{in.writeInterfaceToken(TOKEN);request.write(in);if(!binder.transact(code,in,out,0))throw new IOException("Служба не поддерживает операцию. Подключись заново.");out.readException();success=true;return out;}
  finally{in.recycle();if(!success)out.recycle();}
 }
 static int uid(IBinder b)throws Exception{Parcel p=call(b,INFO,in->{});try{return p.readInt();}finally{p.recycle();}}
 static Bundle stat(IBinder b,String path)throws Exception{Parcel p=call(b,STAT,in->in.writeString(path));try{return p.readBundle(ShizukuFiles.class.getClassLoader());}finally{p.recycle();}}
 static ArrayList<Bundle> children(IBinder b,String path)throws Exception{
  ArrayList<Bundle> all=new ArrayList<>();int offset=0;
  do{final int pageOffset=offset;Parcel p=call(b,LIST,in->{in.writeString(path);in.writeInt(pageOffset);});
   try{Bundle page=p.readBundle(ShizukuFiles.class.getClassLoader());ArrayList<Bundle> rows=page.getParcelableArrayList("rows");if(rows!=null)all.addAll(rows);offset=page.getInt("next",-1);if(all.size()>100000)throw new IOException("Слишком много объектов в папке");}finally{p.recycle();}
  }while(offset>=0);return all;
 }
 static ParcelFileDescriptor readFd(IBinder b,String path)throws Exception{
  Parcel p=call(b,READ,in->in.writeString(path));try{ParcelFileDescriptor fd=p.readParcelable(ShizukuFiles.class.getClassLoader());if(fd==null)throw new IOException("Файл не открыт");return fd;}finally{p.recycle();}
 }
 static InputStream read(IBinder b,String path)throws Exception{return new ParcelFileDescriptor.AutoCloseInputStream(readFd(b,path));}
 static String write(IBinder b,String path,ParcelFileDescriptor fd,long length,Bundle before)throws Exception{
  Parcel p=call(b,WRITE,in->{in.writeString(path);in.writeParcelable(fd,0);in.writeLong(length);in.writeBundle(before);});try{return p.readString();}finally{p.recycle();}
 }
 static void mkdir(IBinder b,String path)throws Exception{Parcel p=call(b,MKDIR,in->in.writeString(path));p.recycle();}
 static void rename(IBinder b,String path,String name,Bundle before)throws Exception{Parcel p=call(b,RENAME,in->{in.writeString(path);in.writeString(name);in.writeBundle(before);});p.recycle();}
 static void delete(IBinder b,String path,Bundle before)throws Exception{Parcel p=call(b,DELETE,in->{in.writeString(path);in.writeBundle(before);});p.recycle();}
}
