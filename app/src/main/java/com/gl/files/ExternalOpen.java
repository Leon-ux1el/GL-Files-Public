package com.gl.files;
import android.app.Activity;
import android.content.*;
import android.content.pm.*;
import android.net.Uri;
import android.widget.Toast;
import java.io.File;
import java.util.*;
import static com.gl.files.Ui.tr;

final class ExternalOpen {
 static void show(Activity host,Uri uri,String mime,String name){
  File local=host.getPackageName().concat(".share").equals(uri.getAuthority())&&uri.getPath()!=null?new File(uri.getPath()):null;
  boolean namedArchive=ArchiveFormat.supports(name);
  boolean reader=ReaderActivity.supports(ArchiveFormat.cleanName(name));
  String magic=local==null||(!namedArchive&&reader)?"":ArchiveFormat.signature(local);
  String detected=ArchiveFormat.mime(magic);
  String type=detected!=null?detected:(mime==null?"application/octet-stream":mime);
  boolean archive=ArchiveFormat.supports(name)||!magic.isEmpty();
  PackageManager pm=host.getPackageManager();
  ArrayList<ResolveInfo> apps=new ArrayList<>();ArrayList<Intent> targets=new ArrayList<>();Set<String> seen=new HashSet<>();
  for(String alias:ArchiveFormat.aliases(type)){
   Intent base=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,alias).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   base.setClipData(ClipData.newRawUri(name,uri));
   for(ResolveInfo r:pm.queryIntentActivities(base,PackageManager.MATCH_DEFAULT_ONLY|PackageManager.GET_RESOLVED_FILTER)){
    ActivityInfo a=r.activityInfo;
    if(a==null||!a.exported||a.packageName.equals(host.getPackageName()))continue;
    boolean supports=false;
    if(r.filter!=null)for(int i=0;i<r.filter.countDataTypes();i++)if(ArchiveFormat.specific(r.filter.getDataType(i),alias)){supports=true;break;}
    if(!supports||!seen.add(a.packageName+"/"+a.name))continue;
    apps.add(r);targets.add(new Intent(base).setComponent(new ComponentName(a.packageName,a.name)));
   }
  }
  ArrayList<Integer> order=new ArrayList<>();for(int i=0;i<apps.size();i++)order.add(i);
  order.sort((a,b)->apps.get(a).loadLabel(pm).toString().compareToIgnoreCase(apps.get(b).loadLabel(pm).toString()));
  ArrayList<String> labels=new ArrayList<>();boolean builtin=archive||reader;
  if(builtin)labels.add(archive?tr("GL Архиватор (встроенный)"):tr("GL Files — встроенный просмотр"));
  for(int i:order)labels.add(apps.get(i).loadLabel(pm).toString());
  if(labels.isEmpty()){
   new GlDialog.Builder(host).setTitle(tr("Открыть с помощью")).setMessage(tr("Не найдено установленных приложений, заявляющих поддержку этого формата.")).setPositiveButton(tr("Понятно"),null).show();return;
  }
  new GlDialog.Builder(host).setTitle(tr("Открыть с помощью")+" · "+name)
   .setItems(labels.toArray(new String[0]),(dialog,index)->{
    try{
     if(builtin&&index==0){
      if(archive&&host instanceof ArchiveActivity)return;
      Intent internal=new Intent(host,archive?ArchiveActivity.class:ReaderActivity.class);
      if(archive&&local!=null)internal.putExtra("path",local.getPath());
      else internal.setDataAndType(uri,type).putExtra("name",name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
      host.startActivity(internal);return;
     }
     host.startActivity(targets.get(order.get(index-(builtin?1:0))));
    }catch(Exception e){Toast.makeText(host,tr("Не удалось открыть: ")+Ui.error(e),Toast.LENGTH_LONG).show();}
   }).setNegativeButton(tr("Отмена"),null).show();
 }
}
