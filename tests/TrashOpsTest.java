package com.gl.files;
import java.io.*;import java.nio.file.*;import java.util.*;
public final class TrashOpsTest {
 static int checks;static void yes(boolean ok,String label){checks++;if(!ok)throw new AssertionError(label);}
 static File entry(File volume,String id)throws Exception{File d=new File(volume,TrashOps.NAME+"/"+id);d.mkdirs();Files.write(new File(d,"meta.json").toPath(),new byte[]{1});Files.write(new File(d,"item").toPath(),new byte[]{2});return d;}
 public static void main(String[] args)throws Exception{
  File root=Files.createTempDirectory("gl-trash-").toFile();
  try{
   File a=new File(root,"phone"),b=new File(root,"usb");a.mkdir();b.mkdir();
   File first=entry(a,"one"),second=entry(b,"two"),outside=new File(a,"keep.txt");Files.write(outside.toPath(),new byte[]{9});
   File orphan=new File(a,TrashOps.NAME+"/orphan");orphan.mkdir();
   TrashOps.Snapshot selected=TrashOps.scan(Arrays.asList(a,b,a));yes(selected.entries.size()==3,"All volumes and orphan entries, no duplicate roots");
   File newer=entry(a,"newer");TrashOps.Result result=TrashOps.clear(selected);
   yes(result.deleted==3&&result.errors.isEmpty(),"Clear confirmed items across volumes");yes(!first.exists()&&!second.exists()&&!orphan.exists(),"Items and metadata removed");yes(newer.exists(),"New item after confirmation retained");yes(outside.exists(),"Ordinary files untouched");
   TrashOps.Snapshot stale=TrashOps.scan(Collections.singletonList(a));Files.setLastModifiedTime(newer.toPath(),java.nio.file.attribute.FileTime.fromMillis(System.currentTimeMillis()+10000));
   result=TrashOps.clear(stale);yes(result.deleted==0&&!result.errors.isEmpty()&&newer.exists(),"Changed item skipped");
   File linkVolume=new File(root,"linked-volume");linkVolume.mkdir();Files.createSymbolicLink(new File(linkVolume,TrashOps.NAME).toPath(),a.toPath());
   TrashOps.Snapshot refused=TrashOps.scan(Collections.singletonList(linkVolume));yes(refused.entries.isEmpty()&&!refused.errors.isEmpty(),"Trash directory symlink rejected");yes(outside.exists(),"Symlink target untouched");
   File link=new File(b,TrashOps.NAME+"/link");Files.createSymbolicLink(link.toPath(),outside.toPath());
   result=TrashOps.clear(TrashOps.scan(Collections.singletonList(b)));yes(result.deleted==1&&outside.exists()&&!Files.exists(link.toPath(),LinkOption.NOFOLLOW_LINKS),"Entry symlink removed without following");
   result=TrashOps.clear(TrashOps.scan(Arrays.asList(a,b)));yes(result.errors.isEmpty()&&!newer.exists(),"Remaining confirmed item cleared");
   yes(TrashOps.scan(Arrays.asList(a,b)).entries.isEmpty(),"Empty trash");
   System.out.println("PASS trash cleanup: "+checks+" checks");
  }finally{FileOps.deleteTree(root);}
 }
}
