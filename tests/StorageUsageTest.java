package com.gl.files;
public final class StorageUsageTest {
 static int checks;static void yes(boolean ok,String message){checks++;if(!ok)throw new AssertionError(message);}
 public static void main(String[] args){
  yes(StorageUsage.level(100,100)==0,"Empty drive green");yes(StorageUsage.level(100,51)==0,"49 percent green");
  yes(StorageUsage.level(100,50)==1,"50 percent yellow");yes(StorageUsage.level(100,26)==1,"74 percent yellow");
  yes(StorageUsage.level(100,25)==2,"75 percent orange");yes(StorageUsage.level(100,11)==2,"89 percent orange");
  yes(StorageUsage.level(100,10)==3,"90 percent red");yes(StorageUsage.level(100,0)==3,"Full drive red");
  yes(StorageUsage.level(0,0)==-1,"Unknown capacity neutral");yes(StorageUsage.used(100,200)==0,"Excess free capacity clamped");yes(StorageUsage.used(100,-10)==1,"Negative free capacity clamped");
  for(boolean light:new boolean[]{false,true}){
   java.util.Set<Integer> colors=new java.util.HashSet<>();for(long free:new long[]{100,50,25,10})colors.add(StorageUsage.color(100,free,light));yes(colors.size()==4,"Four distinct colors in theme "+light);
   yes(StorageUsage.color(0,0,light)!=StorageUsage.color(100,100,light),"Unknown not green in theme "+light);
  }
  System.out.println("PASS storage usage: "+checks+" checks");
 }
}
