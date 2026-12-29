package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;import java.util.zip.*;
public class FileOpsTest {
 static int checks=0;static void yes(boolean b,String n){checks++;if(!b)throw new AssertionError(n);}
 interface Action{void run()throws Exception;}
 static void fails(Action a,String n)throws Exception{boolean failed=false;try{a.run();}catch(IOException e){failed=true;}yes(failed,n);}
 static void write(File f,String s)throws Exception{Files.write(f.toPath(),s.getBytes("UTF-8"));}
 static String read(File f)throws Exception{return new String(Files.readAllBytes(f.toPath()),"UTF-8");}
 public static void main(String[] a)throws Exception{
  File root=Files.createTempDirectory("gl-fileops-").toFile();try{
   File src=new File(root,"original");src.mkdir();File nested=new File(src,"nested");nested.mkdir();write(new File(nested,"текст.txt"),"Леон + Ганс 🤝");
   File copy=new File(root,"copy");FileOps.copy(src,copy,s->{});yes(read(new File(copy,"nested/текст.txt")).equals("Леон + Ганс 🤝"),"Unicode copy");
   fails(()->FileOps.copy(src,copy,s->{}),"Never overwrite");yes(read(new File(copy,"nested/текст.txt")).contains("Ганс"),"Existing destination intact");
   fails(()->FileOps.copy(src,new File(src,"self"),s->{}),"Self copy rejected");
   fails(()->FileOps.move(src,new File(src,"self"),s->{}),"Self move rejected");
   File archive=new File(root,"pack.zip");FileOps.zip(Arrays.asList(src),archive,s->{});File out=new File(root,"out");FileOps.unzip(archive,out,s->{});yes(read(new File(out,"original/nested/текст.txt")).contains("Леон"),"ZIP round trip");
   fails(()->FileOps.zip(Arrays.asList(src),new File(src,"inside.zip"),s->{}),"Archive recursion rejected");
   File evil=new File(root,"evil.zip");try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(evil))){z.putNextEntry(new ZipEntry("../escaped"));z.write(1);z.closeEntry();}
   File evilOut=new File(root,"evil-out");fails(()->FileOps.unzip(evil,evilOut,s->{}),"Zip slip rejected");yes(!new File(root,"escaped").exists()&&!evilOut.exists(),"ZIP cleanup");
   File invalid=new File(root,"bad.zip");write(invalid,"not zip");fails(()->FileOps.unzip(invalid,new File(root,"bad-out"),s->{}),"Invalid ZIP rejected");
   File empty=new File(root,"empty.zip");try(ZipOutputStream z=new ZipOutputStream(new FileOutputStream(empty))){}File emptyOut=new File(root,"empty");FileOps.unzip(empty,emptyOut,s->{});yes(emptyOut.isDirectory(),"Empty ZIP accepted");
   File symlink=new File(src,"link");Files.createSymbolicLink(symlink.toPath(),new File(root,"copy").toPath());File failedCopy=new File(root,"failed-copy");fails(()->FileOps.copy(src,failedCopy,s->{}),"Symlink rejected");yes(!failedCopy.exists(),"Failed copy cleans staging");Files.delete(symlink.toPath());
   File moved=new File(root,"moved");FileOps.move(copy,moved,s->{});yes(moved.isDirectory()&&!copy.exists(),"Move preserves tree");
   for(String n:new String[]{"",".","..","a/b","a\\b","x\0y"})fails(()->FileOps.validName(n),"Invalid name rejected");
   FileOps.validName("Документы 2026");yes(true,"Russian names accepted");
   File missing=new File(src,"missing");File failed=new File(root,"failed");fails(()->FileOps.copy(missing,failed,s->{}),"Missing source rejected");yes(!failed.exists(),"Missing copy creates no output");
   File dest=new File(root,"occupied");write(dest,"keep");fails(()->FileOps.move(src,dest,s->{}),"Move collision rejected");yes(read(dest).equals("keep")&&src.exists(),"Collision leaves both intact");
   if (a.length == 1) {
    // Supply a writable directory on another filesystem to exercise the copy-and-delete fallback.
    File other = Files.createTempDirectory(new File(a[0]).toPath(), "gl-cross-volume-").toFile();
    try {
     File moving = new File(root, "My_Sbor");
     Files.createDirectories(new File(moving, "nested/empty").toPath());
     write(new File(moving, "nested/текст.txt"), "folder transfer");
     File target = new File(other, moving.getName());
     yes(!Files.getFileStore(moving.toPath()).equals(Files.getFileStore(other.toPath())), "Distinct filesystems");
     List<File> progressPaths = new ArrayList<>();
     long[] bytes = {0};
     FileOps.moveWithProgress(moving, target, new FileOps.TransferProgress() {
      @Override public void current(File file) { progressPaths.add(file); }
      @Override public void written(long count) { bytes[0] += count; }
      @Override public void removing(File source) {
       yes(source.equals(moving) && source.isDirectory() && target.isDirectory(),
               "Source removal starts after destination is written");
      }
     });
     yes(progressPaths.contains(new File(moving, "nested/текст.txt"))
             && progressPaths.contains(new File(moving, "nested/empty")), "Full nested paths reported");
     yes(bytes[0] == "folder transfer".length(), "Folder progress reports exact bytes written");
     yes(!moving.exists() && read(new File(target, "nested/текст.txt")).equals("folder transfer"),
             "Cross-volume move preserves contents and removes source");
     yes(new File(target, "nested/empty").isDirectory(), "Cross-volume move preserves empty folders");
     File large = new File(root, "large.bin");
     byte[] payload = new byte[180000];
     new Random(10).nextBytes(payload);
     Files.write(large.toPath(), payload);
     File largeTarget = new File(other, large.getName());
     List<Long> chunks = new ArrayList<>();
     FileOps.moveWithProgress(large, largeTarget, new FileOps.TransferProgress() {
      @Override public void current(File file) { yes(file.equals(large), "Full file path reported"); }
      @Override public void written(long count) { chunks.add(count); }
     });
     yes(chunks.size() > 1 && chunks.stream().mapToLong(Long::longValue).sum() == payload.length,
             "Cross-volume regular file reports multiple chunks");
     yes(!large.exists() && Arrays.equals(payload, Files.readAllBytes(largeTarget.toPath())),
             "Cross-volume regular file contents preserved");
     File broken = new File(root, "blocked");
     broken.mkdir();
     write(new File(broken, "keep.txt"), "keep");
     Files.createSymbolicLink(new File(broken, "unsupported-link").toPath(), target.toPath());
     File failedTarget = new File(other, broken.getName());
     fails(() -> FileOps.moveWithProgress(broken, failedTarget, file -> {}), "Cross-volume move fails on unsupported child");
     yes(read(new File(broken, "keep.txt")).equals("keep") && !failedTarget.exists(),
             "Failed cross-volume move keeps source and rolls back destination");
    } finally {
     FileOps.deleteTree(other);
    }
   }
   String[] leftovers=root.list((d,n)->n.startsWith(".gl-part-"));yes(leftovers.length==0,"No staging leftovers");
   System.out.println("PASS: "+checks+" checks");
  }finally{FileOps.deleteTree(root);}
 }
}
