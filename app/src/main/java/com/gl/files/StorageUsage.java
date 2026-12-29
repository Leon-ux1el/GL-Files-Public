package com.gl.files;
/** Shared thresholds for phone, SD and USB: based on used capacity, not remaining space. */
final class StorageUsage {
 static double used(long total,long free){return total<=0?0:(double)(total-Math.max(0,Math.min(total,free)))/total;}
 static int level(long total,long free){if(total<=0)return -1;double used=used(total,free);return used>=.90?3:used>=.75?2:used>=.50?1:0;}
 static int color(long total,long free,boolean light){
  switch(level(total,free)){
   case 0:return light?0xff128065:0xff50e3b0;
   case 1:return light?0xff8b7200:0xffffd65c;
   case 2:return light?0xffb45108:0xffffa34d;
   case 3:return light?0xffbd263d:0xffff5b66;
   default:return light?0xff677584:0xff94a3b8;
  }
 }
}
