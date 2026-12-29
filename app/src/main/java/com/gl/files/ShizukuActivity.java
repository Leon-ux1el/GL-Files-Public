package com.gl.files;
import static com.gl.files.Ui.tr;
import android.app.*;import android.content.*;import android.content.pm.PackageManager;import android.net.Uri;import android.os.*;import android.view.*;import android.widget.*;import java.io.*;import java.nio.file.*;import java.util.*;import java.util.concurrent.*;import rikka.shizuku.Shizuku;

public class ShizukuActivity extends ThemedActivity {
 LinearLayout root,body;TextView status,pathLabel;String base,current;IBinder remote;volatile boolean closed=false,busy=false;boolean binding=false;int generation=0;final ExecutorService io=Executors.newSingleThreadExecutor();final Handler handler=new Handler(Looper.getMainLooper());
 Shizuku.UserServiceArgs args;final Shizuku.OnBinderReceivedListener received=()->runOnUiThread(this::state);final Shizuku.OnBinderDeadListener dead=()->runOnUiThread(()->{remote=null;binding=false;state();});final Shizuku.OnRequestPermissionResultListener permission=(code,result)->{if(code==90)runOnUiThread(()->{if(result==PackageManager.PERMISSION_GRANTED)connect();else message(tr("Разрешение Shizuku не выдано. Его можно изменить в Shizuku → Авторизованные приложения."));});};
 final ServiceConnection connection=new ServiceConnection(){public void onServiceConnected(ComponentName name,IBinder binder){runOnUiThread(()->{if(closed)return;binding=false;remote=binder;state();load();});}public void onServiceDisconnected(ComponentName name){runOnUiThread(()->{remote=null;binding=false;state();});}};
 int dp(int n){return(int)(getResources().getDisplayMetrics().density*n+.5f);}TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setPadding(dp(8),dp(8),dp(8),dp(8));return t;}TextView button(String s,Runnable r){TextView t=UiKit.command(this,s,()->{if(!busy)r.run();});if(s.equals("⋮")){t.setCompoundDrawables(null,null,null,null);Art.buttonIcon(t,"more");}return t;}

 private final ArrayDeque<String> forward = new ArrayDeque<>();
 private Art.Icon forwardButton;

 private void openFolder(String path) {
  forward.clear();
  current = path;
  load();
 }

 private void goForward() {
  if (busy || remote == null || forward.isEmpty()) return;
  current = forward.pop();
  load();
 }
 @Override public void onCreate(Bundle saved){super.onCreate(saved);String path=getIntent().getStringExtra("path");if(path==null||!RestrictedPaths.allowed(path)){finish();return;}base=path;current=saved==null?base:saved.getString("current",base);if(!current.equals(base)&&!current.startsWith(base+"/"))current=base;args=new Shizuku.UserServiceArgs(new ComponentName(this,ShizukuFiles.class)).tag("gl-protected-files").version(27).daemon(false).processNameSuffix("protected_files");root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(12),dp(6),dp(12),0);root.setBackgroundColor(Ui.colors.background);setContentView(root);forwardButton=Art.nav(this,"forward",this::goForward);root.addView(Art.header(this,tr("Доступ через Shizuku"),this::onBackPressed,forwardButton,()->!busy));status=text(tr("Проверка Shizuku…"),12,Ui.colors.muted);root.addView(status);UiKit.addPanel(root,UiKit.toolbar(this,
 UiKit.tool(this,tr("Подключить"),"check",()->{if(!busy)connect();}),
 UiKit.tool(this,tr("Открыть Shizuku"),"Приложения",()->{if(!busy)openManager();}),
 UiKit.tool(this,tr("Настройка"),"settings",this::connectionMenu)));
 pathLabel=text(current,11,Ui.colors.muted);root.addView(pathLabel);ScrollView scroll=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));Shizuku.addBinderReceivedListenerSticky(received);Shizuku.addBinderDeadListener(dead);Shizuku.addRequestPermissionResultListener(permission);state();}
 void connectionMenu(){if(busy)return;new GlDialog.Builder(this).setTitle("Shizuku").setItems(new String[]{tr("Настройка"),tr("Отключить службу GL Files")},(d,w)->{if(w==0)guide();else{disconnect();state();}}).show();}
 void state(){if(closed)return;Art.enableNavigation(forwardButton,remote!=null&&!forward.isEmpty());try{status.setText(remote!=null&&remote.isBinderAlive()?tr("Подключено · операции через Shizuku"):binding?tr("Подключаем службу…"):!Shizuku.pingBinder()?tr("Shizuku не запущен. Открой настройку."):Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED?tr("Shizuku работает · GL Files ещё не авторизован"):tr("Shizuku работает · нажми «Подключить»"));}catch(Exception e){status.setText(tr("Shizuku недоступен: ")+Ui.error(e));}if(remote==null&&!busy){generation++;body.removeAllViews();body.addView(text(tr("Для проверки запусти Shizuku, затем разреши доступ GL Files. Этот режим работает только с Android/data и Android/obb общих накопителей. Чтение и запись зависят от прав службы; Shizuku с UID 2000 не даёт root. Системный корень и приватные /data/user/0 не открываются."),14,Ui.colors.muted));}}
 void connect(){if(binding||closed)return;try{if(!Shizuku.pingBinder()){guide();return;}if(Shizuku.isPreV11()||Shizuku.getVersion()<12){message(tr("Обнови Shizuku с официального сайта."));return;}if(Shizuku.checkSelfPermission()!=PackageManager.PERMISSION_GRANTED){if(Shizuku.shouldShowRequestPermissionRationale()){message(tr("Включи разрешение GL Files в Shizuku → Авторизованные приложения."));openManager();}else Shizuku.requestPermission(90);return;}if(remote!=null&&remote.isBinderAlive()){load();return;}binding=true;state();Shizuku.bindUserService(args,connection);handler.postDelayed(()->{if(!closed&&binding){binding=false;state();message(tr("Служба не ответила за 15 секунд. Проверь, что Shizuku работает, затем подключись повторно."));}},15000);}catch(Exception e){binding=false;state();message(tr("Не удалось подключиться: ")+Ui.error(e));}}
 void openManager(){Intent intent=getPackageManager().getLaunchIntentForPackage("moe.shizuku.privileged.api");try{if(intent!=null)startActivity(intent);else startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://shizuku.rikka.app/download/")));}catch(Exception e){message(tr("Открой Shizuku вручную. Официальный сайт: shizuku.rikka.app"));}}
 void guide(){new GlDialog.Builder(this).setTitle(tr("Shizuku без root и компьютера")).setMessage(tr("1. Установи Shizuku с официального сайта.\n2. Подключись к Wi-Fi. В параметрах разработчика включи беспроводную отладку.\n3. В Shizuku выбери сопряжение по коду и выполни инструкцию, затем нажми «Запустить».\n4. Вернись сюда, нажми «Подключить» и разреши доступ GL Files.\n\nПосле перезагрузки телефона Shizuku нужно запустить заново. Доступ зависит от прошивки: если Android откажет даже службе, приложение покажет отказ.")).setPositiveButton(tr("Открыть Shizuku"),(d,w)->openManager()).setNeutralButton(tr("Официальная инструкция"),(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse("https://shizuku.rikka.app/guide/setup/")));}catch(Exception ignored){}}).setNegativeButton(tr("Закрыть"),null).show();}
 void load(){
  Art.enableNavigation(forwardButton,remote!=null&&!forward.isEmpty());if(remote==null){state();return;}
  int id=++generation;String folder=current;IBinder binder=remote;
  body.removeAllViews();body.addView(new Art.Scan(this,false),new LinearLayout.LayoutParams(-1,dp(90)));pathLabel.setText(folder);
  io.execute(()->{try{
   int uid=ShizukuFiles.uid(binder);Bundle caps=ShizukuFiles.stat(binder,folder);ArrayList<Bundle> nodes=ShizukuFiles.children(binder,folder);
   runOnUiThread(()->{
    if(closed||generation!=id)return;body.removeAllViews();boolean writable=caps.getBoolean("write");
    status.setText(tr("Подключено · UID ")+uid+tr(writable?" · запись доступна по правам системы":" · запись не разрешена системой"));
    List<ProtectedTransfer.Source> copied=ProtectedTransfer.clipboard();
    TextView refresh=UiKit.tool(this,tr("Обновить"),"refresh",()->{if(!busy)load();});
    if(writable){
     TextView paste=UiKit.tool(this,copied.isEmpty()?tr("Выбрать файлы"):tr("Вставить сюда: ")+copied.size(),"copy",()->{if(!busy){if(ProtectedTransfer.clipboard().isEmpty())pickSource(false);else preparePaste(ProtectedTransfer.clipboard());}});
     TextView more=UiKit.tool(this,tr("Действия"),"more",()->{if(busy)return;new GlDialog.Builder(this).setTitle(tr("Действия")).setItems(new String[]{tr("Выбрать файлы для вставки…"),tr("Скопировать папку сюда…"),tr("Создать папку")},(d,w)->{if(w==0)pickSource(false);if(w==1)pickSource(true);if(w==2)newFolder();}).show();});
     UiKit.addPanel(body,UiKit.toolbar(this,refresh,paste,more));
     body.addView(text(tr("Перед заменой требуется подтверждение. Копия старого файла сохраняется рядом в .GLFilesBackups. Операции выполняет служба Shizuku."),12,Ui.colors.muted));
    }else{
     UiKit.addPanel(body,UiKit.toolbar(this,refresh));
     body.addView(text(tr("Открой папку конкретного приложения. Если запись всё равно недоступна, прошивка запрещает её и для службы Shizuku."),12,Ui.colors.muted));
    }
    if(nodes.isEmpty())body.addView(text(tr("Служба вернула 0 объектов. Если здесь должны быть файлы, прошивка может скрывать их и от Shizuku."),14,Ui.colors.muted));
    for(Bundle n:nodes){
     LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);UiKit.rowTouch(row);
     row.addView(Art.fileIcon(this,n.getString("name"),n.getBoolean("dir")),new LinearLayout.LayoutParams(dp(28),dp(28)));
     row.addView(text(n.getString("name")+(n.getBoolean("dir")?"":"\n"+MainActivity.size(n.getLong("size"))),13,Ui.colors.link),new LinearLayout.LayoutParams(0,-2,1));
     row.addView(button("⋮",()->actions(n)),new LinearLayout.LayoutParams(dp(40),dp(44)));
     row.setOnClickListener(v->{if(!busy){if(n.getBoolean("dir"))openFolder(n.getString("path"));else prepare(n,false,false);}});
     row.setOnLongClickListener(v->{if(!busy)actions(n);return true;});
     LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.bottomMargin=dp(5);body.addView(row,lp);
    }
   });
  }catch(Exception e){runOnUiThread(()->{if(closed||generation!=id)return;body.removeAllViews();body.addView(text(tr("Не удалось прочитать папку:\n")+Ui.error(e),14,Ui.colors.error));body.addView(button(tr("Повторить"),this::load));if(!current.equals(base))body.addView(button(tr("Назад"),this::onBackPressed));});}});
 }
 void actions(Bundle n){
  boolean dir=n.getBoolean("dir");List<String> labels=new ArrayList<>();List<Runnable> jobs=new ArrayList<>();
  labels.add(tr(dir?"Открыть папку":"Открыть файл"));jobs.add(()->{if(dir)openFolder(n.getString("path"));else prepare(n,false,false);});
  labels.add(tr("Копировать"));jobs.add(()->{ProtectedTransfer.copyRemote(n);load();message(tr("Скопировано в буфер GL Files. Открой папку назначения через Shizuku и нажми «Вставить сюда»."));});
  labels.add(tr("Скопировать в загрузки"));jobs.add(()->prepare(n,true,false));
  if(!dir){labels.add(tr("Поделиться"));jobs.add(()->prepare(n,false,true));labels.add(tr("Открыть с помощью"));jobs.add(()->prepare(n,false,false,true));}
  if(n.getBoolean("change")){
   labels.add(tr("Переименовать"));jobs.add(()->renameNode(n));
   labels.add(tr("Удалить"));jobs.add(()->deleteNode(n));
  }
  new GlDialog.Builder(this).setTitle(n.getString("name")).setItems(labels.toArray(new String[0]),(d,w)->jobs.get(w).run()).show();
 }
 interface Work {String run()throws Exception;}
 void operation(String title,Work work){
  if(busy||remote==null)return;busy=true;generation++;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  GlDialog progress=new GlDialog.Builder(this).setTitle(title).setMessage(tr("Операцию выполняет служба Shizuku…")).setCancelable(false).show();
  io.execute(()->{
   String result;try{result=work.run();}catch(Exception e){result=tr("Не выполнено: ")+Ui.error(e);}
   String message=result;runOnUiThread(()->{busy=false;progress.dismiss();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(closed){disconnect();return;}load();message(message);});
  });
 }
 void pickSource(boolean folder){
  Intent intent=new Intent(folder?Intent.ACTION_OPEN_DOCUMENT_TREE:Intent.ACTION_OPEN_DOCUMENT);
  intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
  if(!folder)intent.setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true);
  try{startActivityForResult(intent,folder?102:101);}catch(Exception e){message(tr("Системный выбор файлов недоступен: ")+Ui.error(e));}
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null||(request!=101&&request!=102))return;
  List<Uri> uris=new ArrayList<>();if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)uris.add(data.getClipData().getItemAt(i).getUri());else if(data.getData()!=null)uris.add(data.getData());
  try{for(Uri uri:uris)if((data.getFlags()&Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION)!=0)getContentResolver().takePersistableUriPermission(uri,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(Exception ignored){}
  io.execute(()->{try{
   List<ProtectedTransfer.Source> sources=new ArrayList<>();for(Uri uri:uris){
    Uri source=request==102?android.provider.DocumentsContract.buildDocumentUriUsingTree(uri,android.provider.DocumentsContract.getTreeDocumentId(uri)):uri;
    sources.add(ProtectedTransfer.document(this,source));
   }
   ProtectedTransfer.copySources(sources);runOnUiThread(()->{if(!closed){if(remote==null){state();message(tr("Источники выбраны. Подключи Shizuku и нажми «Вставить сюда»."));}else preparePaste(sources);}});
  }catch(Exception e){runOnUiThread(()->message(Ui.error(e)));}});
 }
 void preparePaste(List<ProtectedTransfer.Source> sources){
  if(busy||remote==null)return;
  if(sources.size()!=1){planPaste(sources);return;}
  ProtectedTransfer.Source source=sources.get(0);EditText name=new EditText(this);name.setSingleLine();name.setTextColor(Ui.colors.text);name.setText(source.name);
  new GlDialog.Builder(this).setTitle(tr(source.directory?"Имя копии папки":"Имя файла в папке назначения"))
   .setMessage(current).setView(name).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Далее"),(d,w)->{
    String leaf=name.getText().toString();try{FileOps.validName(leaf);}catch(IOException e){message(Ui.error(e));return;}
    ProtectedTransfer.Source renamed=new ProtectedTransfer.Source(leaf,source.directory,source.size,source.local,source.uri,source.remote);
    planPaste(Collections.singletonList(renamed));
   }).show();
 }
 void planPaste(List<ProtectedTransfer.Source> sources){
  if(busy||remote==null)return;busy=true;generation++;String folder=current;IBinder binder=remote;
  GlDialog progress=new GlDialog.Builder(this).setTitle(tr("Проверка файлов и совпадений…")).setCancelable(false).show();
  io.execute(()->{try{
   ProtectedTransfer.Plan plan=ProtectedTransfer.plan(this,binder,sources,folder);
   runOnUiThread(()->{busy=false;progress.dismiss();if(closed){disconnect();return;}
    new GlDialog.Builder(this).setTitle(plan.replacements>0?tr("Вставить и заменить?"):tr("Вставить в эту папку?"))
     .setMessage(folder+"\n\n"+tr("Файлов: ")+plan.files+tr("\nНовых папок: ")+plan.folders+tr("\nЗаменить файлов: ")+plan.replacements+tr("\n\nПеред каждой заменой автоматически сохраняется проверенная резервная копия в .GLFilesBackups. Если копию создать нельзя, замена отменяется."))
     .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr(plan.replacements>0?"Вставить и заменить":"Вставить"),(d,w)->executePaste(binder,plan)).show();
   });
  }catch(Exception e){runOnUiThread(()->{busy=false;progress.dismiss();if(closed){disconnect();return;}message(Ui.error(e));});}});
 }
 void executePaste(IBinder binder,ProtectedTransfer.Plan plan){
  if(busy||remote==null)return;busy=true;generation++;getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
  TextView note=text(tr("Подготовка…"),13,Ui.colors.text);
  GlDialog progress=new GlDialog.Builder(this).setTitle(tr("Копирование через Shizuku")).setView(note).setCancelable(false).show();
  io.execute(()->{
   String result;try{result=ProtectedTransfer.execute(this,binder,plan,(done,total,name)->runOnUiThread(()->{if(!closed)note.setText(done+" / "+total+"\n"+name);}));}
   catch(Exception e){result=tr("Операция остановлена: ")+Ui.error(e);}
   String answer=result;runOnUiThread(()->{busy=false;progress.dismiss();getWindow().clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);if(closed){disconnect();return;}load();message(answer);});
  });
 }
 void newFolder(){
  String parent=current;IBinder binder=remote;EditText name=new EditText(this);name.setSingleLine();name.setTextColor(Ui.colors.text);
  new GlDialog.Builder(this).setTitle(tr("Создать папку")).setView(name).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Создать"),(d,w)->{
   String leaf=name.getText().toString();operation(tr("Создание папки"),()->{FileOps.validName(leaf);ShizukuFiles.mkdir(binder,parent+"/"+leaf);return tr("Папка создана");});
  }).show();
 }
 void renameNode(Bundle node){
  IBinder binder=remote;EditText name=new EditText(this);name.setSingleLine();name.setTextColor(Ui.colors.text);name.setText(node.getString("name"));
  new GlDialog.Builder(this).setTitle(tr("Переименовать")).setView(name).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Переименовать"),(d,w)->{
   String leaf=name.getText().toString();operation(tr("Переименование"),()->{FileOps.validName(leaf);ShizukuFiles.rename(binder,node.getString("path"),leaf,node);return tr("Переименовано");});
  }).show();
 }
 void deleteNode(Bundle node){
  IBinder binder=remote;new GlDialog.Builder(this).setTitle(tr("Удалить навсегда?"))
   .setMessage(node.getString("path")+tr("\n\nОбъект будет удалён через Shizuku. Папка удаляется со всем содержимым, включая находящиеся внутри резервные копии. Отменить удаление нельзя."))
   .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Удалить"),(d,w)->operation(tr("Удаление"),()->{ShizukuFiles.delete(binder,node.getString("path"),node);return tr("Удалено");})).show();
 }
 void copyTree(IBinder binder,Bundle node,File dest,int depth,Set<String> seen)throws Exception {if(depth>64||seen.size()>100000)throw new IOException(tr("Превышен предел вложенности/количества файлов"));String path=node.getString("path");if(!seen.add(path))throw new IOException(tr("Повторяющаяся папка"));if(node.getBoolean("dir")){if(!dest.mkdir())throw new IOException(tr("Не удалось создать папку копии"));for(Bundle child:ShizukuFiles.children(binder,path)){String name=child.getString("name");FileOps.validName(name);copyTree(binder,child,new File(dest,name),depth+1,seen);}}else try(InputStream in=ShizukuFiles.read(binder,path);OutputStream out=new FileOutputStream(dest)){long count=FileOps.transfer(in,out,Long.MAX_VALUE);if(count!=node.getLong("size"))throw new IOException(tr("Размер файла изменился, повтори копирование"));}}
 void prepare(Bundle n,boolean download,boolean share){prepare(n,download,share,false);}
 void prepare(Bundle n,boolean download,boolean share,boolean external){if(busy||remote==null)return;busy=true;IBinder binder=remote;TextView note=text(n.getString("name"),13,Ui.colors.text);GlDialog progress=new GlDialog.Builder(this).setTitle(download?tr("Копирование в загрузки"):tr("Подготовка файла")).setView(note).setCancelable(false).show();io.execute(()->{File stage=null;try{String name=n.getString("name");FileOps.validName(name);File parent=download?new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS),"GL Files/Shizuku"):new File(getCacheDir(),"shizuku-"+UUID.randomUUID());if(!parent.isDirectory()&&!parent.mkdirs())throw new IOException(tr("Нет доступа к папке назначения"));int dot=name.lastIndexOf('.');File dest=AppBackup.unique(parent,dot>0?name.substring(0,dot):name,dot>0?name.substring(dot):"");stage=new File(parent,".gl-part-"+UUID.randomUUID());copyTree(binder,n,stage,0,new HashSet<>());Files.move(stage.toPath(),dest.toPath());runOnUiThread(()->{busy=false;if(closed){progress.dismiss();disconnect();return;}progress.dismiss();if(download)message(tr("Сохранено: ")+dest.getPath());else if(external)ExternalOpen.show(this,ShareProvider.uriFor(this,dest),ShareProvider.mime(dest),dest.getName());else openLocal(dest,share);});}catch(Exception e){if(stage!=null&&stage.exists())try{FileOps.deleteTree(stage);}catch(Exception ignored){}runOnUiThread(()->{busy=false;if(closed){progress.dismiss();disconnect();return;}progress.dismiss();message(tr("Не выполнено: ")+Ui.error(e));});}});}
 void openLocal(File f,boolean share){try{Uri uri=ShareProvider.uriFor(this,f);String mime=ShareProvider.mime(f);if(share){Intent i=new Intent(Intent.ACTION_SEND).setType(mime).putExtra(Intent.EXTRA_STREAM,uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri(f.getName(),uri));startActivity(Intent.createChooser(i,tr("Поделиться")));}else if(ShareProvider.isApk(f.getName()))installApk(uri);else if(ArchiveActivity.supports(f.getName()))startActivity(new Intent(this,ArchiveActivity.class).putExtra("path",f.getPath()));else if(ReaderActivity.supports(f.getName()))startActivity(new Intent(this,ReaderActivity.class).setDataAndType(uri,mime).putExtra("name",f.getName()));else{Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,mime).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri(f.getName(),uri));ExternalOpen.show(this,uri,mime,f.getName());}}catch(Exception e){message(tr("Не найдено приложение для открытия: ")+Ui.error(e));}}
 void message(String s){if(!closed)new GlDialog.Builder(this).setMessage(s).setPositiveButton(tr("Понятно"),null).show();}
 void disconnect(){generation++;remote=null;binding=false;try{Shizuku.unbindUserService(args,connection,true);}catch(Exception ignored){}}
 @Override protected void onResume(){super.onResume();state();}
 @Override public void onBackPressed(){if(busy)return;if(current!=null&&!current.equals(base)){forward.push(current);current=new File(current).getParent();load();}else finish();}
 @Override public void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("current",current);}
 @Override public void onDestroy(){closed=true;handler.removeCallbacksAndMessages(null);Shizuku.removeBinderReceivedListener(received);Shizuku.removeBinderDeadListener(dead);Shizuku.removeRequestPermissionResultListener(permission);if(!busy)disconnect();io.shutdown();super.onDestroy();}
}
