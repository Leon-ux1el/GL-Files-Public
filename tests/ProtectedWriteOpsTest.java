package com.gl.files;
import java.io.*;
import java.nio.file.*;
import java.util.*;

public final class ProtectedWriteOpsTest {
 static int checks;
 interface Action {void run()throws Exception;}
 static void yes(boolean ok,String name){checks++;if(!ok)throw new AssertionError(name);}
 static void fails(Action action,String name)throws Exception{boolean failed=false;try{action.run();}catch(Exception e){failed=true;}yes(failed,name);}
 static String read(File f)throws Exception{return new String(Files.readAllBytes(f.toPath()),"UTF-8");}
 static void write(File f,String value)throws Exception{Files.write(f.toPath(),value.getBytes("UTF-8"));}
 static InputStream input(String value)throws Exception{return new ByteArrayInputStream(value.getBytes("UTF-8"));}
 static ProtectedWriteOps.Guard guard(File root){return path->{
  File raw=new File(path).getAbsoluteFile();
  for(File f=raw;f!=null&&FileOps.inside(f,root);f=f.getParentFile())if(Files.isSymbolicLink(f.toPath()))throw new IOException("link");
  File f=raw.getCanonicalFile();if(!FileOps.inside(f,root))throw new IOException("outside scope");return f;
 };}
 static ProtectedWriteOps.Snapshot state(File file){return new ProtectedWriteOps.Snapshot(file);}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("gl-shizuku-write-").toFile();File outside=Files.createTempDirectory("gl-outside-").toFile();
  try{
   ProtectedWriteOps ops=new ProtectedWriteOps(guard(root));File target=new File(root,"dial.bin");
   String backup=ops.write(target.getPath(),input("first"),5,state(target));
   yes(read(target).equals("first"),"Insert new file");yes(backup.isEmpty(),"No backup for new file");
   backup=ops.write(target.getPath(),input("second"),6,state(target));
   yes(read(target).equals("second"),"Replace committed");yes(read(new File(backup)).equals("first"),"Original backup preserved");
   yes(backup.contains(".GLFilesBackups"),"Backup discoverable beside file");
   String secondBackup=ops.write(target.getPath(),input("third"),5,state(target));
   yes(read(new File(secondBackup)).equals("second"),"Each replacement gets separate backup");yes(!backup.equals(secondBackup),"Unique backup versions");
   // Restoring uses the same write operation and backs up the current version again.
   String restoreBackup;try(InputStream original=new FileInputStream(new File(backup))){restoreBackup=ops.write(target.getPath(),original,5,state(target));}
   yes(read(target).equals("first")&&read(new File(restoreBackup)).equals("third"),"Restore plus backup of replaced version");
   ProtectedWriteOps.Snapshot stale=state(target);write(target,"foreign-change");
   fails(()->ops.write(target.getPath(),input("bad"),3,stale),"Reject changed destination after confirmation");yes(read(target).equals("foreign-change"),"Foreign content retained");
   File newFile=new File(root,"new.bin");ProtectedWriteOps.Snapshot absent=state(newFile);write(newFile,"appeared");
   fails(()->ops.write(newFile.getPath(),input("bad"),3,absent),"No surprise overwrite of newly appeared file");yes(read(newFile).equals("appeared"),"New arrival retained");
   fails(()->ops.write(target.getPath(),input("short"),20,state(target)),"Wrong source size rejected");yes(read(target).equals("foreign-change"),"Size mismatch leaves original");
   InputStream broken=new InputStream(){int n;public int read()throws IOException{if(n++>2)throw new IOException("lost provider");return 9;}};
   fails(()->ops.write(target.getPath(),broken,-1,state(target)),"Interrupted source rejected");yes(read(target).equals("foreign-change"),"Source failure leaves original");
   File concurrent=new File(root,"concurrent.bin");write(concurrent,"old");ProtectedWriteOps.Snapshot initial=state(concurrent);
   InputStream changing=new ByteArrayInputStream(new byte[]{1,2,3}){
    boolean changed;public synchronized int read(byte[] b,int off,int len){if(!changed){changed=true;try{write(concurrent,"changed-by-other-app");}catch(Exception e){throw new RuntimeException(e);}}return super.read(b,off,len);}
   };
   fails(()->ops.write(concurrent.getPath(),changing,3,initial),"Reject concurrent change during staging");yes(read(concurrent).equals("changed-by-other-app"),"Concurrent content preserved");
   File noBackup=new File(root,"no-backup");noBackup.mkdir();File old=new File(noBackup,"x.bin");write(old,"original");
   ProtectedWriteOps deniedBackup=new ProtectedWriteOps(path->{File f=guard(root).check(path);if(f.getPath().contains(".GLFilesBackups"))throw new IOException("backup denied");return f;});
   fails(()->deniedBackup.write(old.getPath(),input("new"),3,state(old)),"Backup permission failure cancels replacement");yes(read(old).equals("original"),"Original retained when backup denied");
   File directory=new File(root,"folder");ops.mkdir(directory.getPath());yes(directory.isDirectory(),"Create directory");fails(()->ops.mkdir(directory.getPath()),"No overwrite by mkdir");
   ops.rename(target.getPath(),"renamed.bin",state(target));File renamed=new File(root,"renamed.bin");yes(renamed.isFile()&&!target.exists(),"Rename succeeds");
   fails(()->ops.rename(renamed.getPath(),"new.bin",state(renamed)),"Rename collision rejected");yes(read(newFile).equals("appeared"),"Rename does not replace destination");
   fails(()->ops.rename(renamed.getPath(),"../escape",state(renamed)),"Invalid rename rejected");
   File foreign=new File(outside,"secret");write(foreign,"safe");
   fails(()->ops.write(foreign.getPath(),input("bad"),3,state(foreign)),"Out-of-scope write rejected");yes(read(foreign).equals("safe"),"Outside content preserved");
   File link=new File(root,"link");Files.createSymbolicLink(link.toPath(),foreign.toPath());
   fails(()->ops.write(link.getPath(),input("bad"),3,state(link)),"Symlink write rejected");yes(read(foreign).equals("safe"),"Symlink target retained");
   File child=new File(directory,"one.txt");write(child,"one");File deeper=new File(directory,"deep");deeper.mkdir();write(new File(deeper,"two.txt"),"two");
   ops.delete(directory.getPath(),state(directory));yes(!directory.exists(),"Recursive delete");
   fails(()->ops.delete(foreign.getPath(),state(foreign)),"Out-of-scope deletion rejected");yes(foreign.exists(),"Outside file not deleted");
   File deleteDenied=new File(root,"delete-denied");deleteDenied.mkdir();File keep=new File(deleteDenied,"keep");write(keep,"keep");
   ProtectedWriteOps restrictedDelete=new ProtectedWriteOps(path->{File f=guard(root).check(path);if(f.equals(keep))throw new IOException("denied child");return f;});
   fails(()->restrictedDelete.delete(deleteDenied.getPath(),state(deleteDenied)),"Delete preflight checks all children");yes(keep.exists(),"Delete failure before mutation retains tree");
   yes(root.list((d,n)->n.startsWith(".gl-part-")).length==0&&noBackup.list((d,n)->n.startsWith(".gl-part-")).length==0,"Failed writes clean staging files");
   for(String p:new String[]{"/storage/emulated/0/Android/data/com.app/files/dial.bin","/storage/36FA-85FD/Android/obb/com.app/files"})yes(RestrictedPaths.mutationAllowed(p),"Allowed mutation "+p);
   for(String p:new String[]{"/storage/emulated/0/Android/data","/storage/emulated/0/Android/data/com.app","/storage/emulated/0/Android/data/com.app/../other","/data/user/0/com.app/files","/storage/emulated/0/Download/a"})yes(!RestrictedPaths.mutationAllowed(p),"Blocked mutation "+p);
   System.out.println("PASS protected writes: "+checks+" checks");
  }finally{FileOps.deleteTree(root);FileOps.deleteTree(outside);}
 }
}
