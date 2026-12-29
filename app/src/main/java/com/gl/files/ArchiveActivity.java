package com.gl.files;
import static com.gl.files.Ui.tr;
import android.app.*;import android.content.*;import android.os.*;import android.view.*;import android.widget.*;import java.io.*;import java.util.*;import java.util.concurrent.*;
public class ArchiveActivity extends ThemedActivity {
 LinearLayout root,body,actions;TextView info;File archive;char[] password=new char[0];ArrayList<String> sources;List<ArchiveEngine.Item> items=new ArrayList<>();Set<String> selected=new LinkedHashSet<>();ExecutorService io=Executors.newSingleThreadExecutor();volatile boolean closed=false;boolean busy=false;String prefix="";List<ArchiveEngine.Item> visible=new ArrayList<>();
 public static boolean supports(String n){return ArchiveEngine.supports(n);}
 int dp(int n){return(int)(getResources().getDisplayMetrics().density*n+.5f);}TextView label(String s,int size,int col){TextView t=new TextView(this);t.setText(s);t.setTextColor(col);t.setTextSize(size);t.setPadding(dp(12),dp(10),dp(12),dp(10));return t;}TextView button(String s,Runnable r){return UiKit.button(this,s,()->{if(!busy)r.run();});}
 @Override public void onCreate(Bundle b){super.onCreate(b);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(14),dp(8),dp(14),0);root.setBackgroundColor(Ui.colors.background);setContentView(root);root.addView(Art.header(this,tr("GL Архиватор"),this::onBackPressed,null,()->!busy));info=label("ZIP · 7z · RAR · TAR · GZ / BZ2 / XZ",12,Ui.colors.muted);root.addView(info);body=new LinearLayout(this);body.setOrientation(1);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));actions=new LinearLayout(this);actions.setOrientation(1);root.addView(actions);sources=getIntent().getStringArrayListExtra("sources");if(sources!=null)createForm();else{String p=getIntent().getStringExtra("path");if(p!=null){archive=new File(p);list();}else if(getIntent().getData()!=null){openSharedArchive();}else finish();}}
 void openSharedArchive() {
  busy = true;
  info.setText(tr("Открываем документ…"));
  body.addView(new Art.Scan(this, false), new LinearLayout.LayoutParams(-1, dp(120)));
  String name = getIntent().getStringExtra("name");
  io.execute(() -> {
   File staged = null;
   try {
    String suffix = "-" + (name == null ? "archive.zip" : ArchiveFormat.cleanName(name).replaceAll("[^\\p{L}\\p{N}._-]", "_"));
    staged = File.createTempFile("gl-archive-", suffix, getCacheDir());
    try (InputStream input = getContentResolver().openInputStream(getIntent().getData());
         OutputStream output = new FileOutputStream(staged)) {
     if (input == null) throw new IOException(tr("Нет доступа к выбранному файлу."));
     FileOps.transfer(input, output, ArchiveEngine.spaceBudget(getCacheDir()));
    }
    File ready = staged;
    runOnUiThread(() -> {
     if (closed) {
      ready.delete();
      return;
     }
     archive = ready;
     list();
    });
   } catch (Exception error) {
    if (staged != null) staged.delete();
    runOnUiThread(() -> {
     busy = false;
     if (closed) return;
     body.removeAllViews();
     info.setText(tr("Не удалось открыть"));
     body.addView(label(Ui.error(error), 14, Ui.colors.text));
    });
   }
  });
 }
 void password(Runnable after){
  EditText e=new EditText(this);e.setInputType(129);e.setTextColor(Ui.colors.text);e.setHint(tr("Пароль архива"));
  GlDialog dialog=new GlDialog.Builder(this).setTitle(tr(password.length==0?"Архив защищён паролем":"Проверь пароль архива"))
   .setView(e).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Открыть"),null).create();
  dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(button->{
   if(e.length()==0){e.setError(tr("Введи пароль"));return;}
   Arrays.fill(password,'\0');password=e.getText().toString().toCharArray();dialog.dismiss();after.run();
  }));dialog.show();
 }
 private String archiveTitle() {
  String name = getIntent().getStringExtra("name");
  return name == null ? archive.getName() : name;
 }
 void list(){
  busy=true;body.removeAllViews();actions.removeAllViews();body.addView(new Art.Scan(this,false),new LinearLayout.LayoutParams(-1,dp(120)));info.setText(tr("Читаем: ")+archiveTitle());
  io.execute(()->{try{
   ArchiveEngine.requirePassword(archive,password);List<ArchiveEngine.Item> found=ArchiveEngine.list(archive,password);
   runOnUiThread(()->{busy=false;if(closed)return;items=found;selected.clear();showList();});
  }catch(Exception e){runOnUiThread(()->{
   busy=false;if(closed)return;body.removeAllViews();
   if(ArchiveEngine.passwordError(e)){
    body.addView(label(tr("Архив защищён паролем"),16,Ui.colors.text));body.addView(button(tr("Ввести пароль"),()->password(this::list)));password(this::list);
   }else body.addView(label(tr("Не удалось прочитать архив\n")+Ui.error(e)+tr("\n\nДля RAR/7z ограничена память словаря: 128 МБ. Не все варианты многотомных архивов поддерживаются."),16,Ui.colors.text));
  });}});
 }
 void showList() {
  body.removeAllViews();visible=ArchiveTree.children(items,prefix);
  info.setText(archiveTitle()+" · /"+prefix+" · "+visible.size()+tr(" записей"));
  if(!prefix.isEmpty())body.addView(button("↑  "+tr("На уровень выше"),()->{prefix=ArchiveTree.parent(prefix);showList();}));
  ListView view=new ListView(this);view.setDivider(null);
  BaseAdapter adapter=new BaseAdapter(){
   public int getCount(){return visible.size();}
   public ArchiveEngine.Item getItem(int i){return visible.get(i);}
   public long getItemId(int i){return i;}
   public View getView(int i,View old,ViewGroup parent){
    ArchiveEngine.Item e=getItem(i);String n=ArchiveTree.path(e.name);
    if(n.endsWith("/"))n=n.substring(0,n.length()-1);n=n.substring(n.lastIndexOf('/')+1);
    LinearLayout row=Art.fileRow(ArchiveActivity.this,n,e.directory,e.size>=0?MainActivity.size(e.size):"");
    if(selected.contains(entryName(e))){row.setBackgroundColor(Ui.colors.selected);row.addView(label("✓",18,Ui.colors.accent));}
    return row;
   }
  };
  view.setAdapter(adapter);
  view.setOnItemClickListener((p,row,pos,id)->{
   ArchiveEngine.Item e=visible.get(pos);
   if(!selected.isEmpty()){toggle(e);adapter.notifyDataSetChanged();return;}
   if(e.directory){prefix=ArchiveTree.path(entryName(e));showList();}else preview(e,false);
  });
  view.setOnItemLongClickListener((p,row,pos,id)->{
   ArchiveEngine.Item e=visible.get(pos);
   new GlDialog.Builder(this).setTitle(e.name).setItems(new String[]{tr("Выбрать / снять выбор"),tr("Открыть с помощью")},(d,w)->{
    if(w==0){toggle(e);adapter.notifyDataSetChanged();}
    else if(!e.directory)preview(e,true);
   }).show();return true;
  });
  body.addView(view,new LinearLayout.LayoutParams(-1,0,1));updateActions();
 }
 void toggle(ArchiveEngine.Item e){String n=entryName(e);if(!selected.remove(n))selected.add(n);updateActions();}
 private String entryName(ArchiveEngine.Item e){return e.directory&&!e.name.endsWith("/")?e.name+"/":e.name;}
 void updateActions(){
  actions.removeAllViews();
  TextView extract=UiKit.tool(this,selected.isEmpty()?tr("Распаковать всё…"):tr("Распаковать выбранные: ")+selected.size(),"Архивы",()->{if(!busy)extractForm();});
  TextView more=UiKit.tool(this,tr("Действия"),"more",()->{if(busy)return;List<String> labels=new ArrayList<>();if(!selected.isEmpty())labels.add(tr("Снять выделение"));labels.add(tr("Открыть архив с помощью"));
   new GlDialog.Builder(this).setTitle(archiveTitle()).setItems(labels.toArray(new String[0]),(d,w)->{if(!selected.isEmpty()&&w==0){selected.clear();showList();}else ExternalOpen.show(this,ShareProvider.uriFor(this,archive),ShareProvider.mime(archive),archiveTitle());}).show();});
  LinearLayout toolbar=UiKit.toolbar(this,extract,more);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(6);lp.bottomMargin=dp(8);actions.addView(toolbar,lp);
 }
 // Preview extracts only the requested entry. The archive itself remains untouched.
 void preview(ArchiveEngine.Item entry,boolean external){
  busy=true;ProgressDialog progress=new ProgressDialog(this);progress.setMessage(tr("Открываем файл из архива…"));progress.setCancelable(false);progress.show();
  io.execute(()->{
   File dest=new File(getCacheDir(),"gl-preview-"+UUID.randomUUID());
   try{
    ArchiveEngine.extract(archive,dest,password,Collections.singleton(entry.name),n->{});
    File ready=new File(dest,entry.name.replace('\\','/')).getCanonicalFile();
    if(!FileOps.inside(ready,dest)||!ready.isFile())throw new IOException(tr("Файл не найден в архиве"));
    runOnUiThread(()->{busy=false;if(closed)return;progress.dismiss();
     if(external||(!supports(ready.getName())&&!ReaderActivity.supports(ready.getName())))ExternalOpen.show(this,ShareProvider.uriFor(this,ready),ShareProvider.mime(ready),ready.getName());
     else if(supports(ready.getName()))startActivity(new Intent(this,ArchiveActivity.class).putExtra("path",ready.getPath()));
     else startActivity(new Intent(this,ReaderActivity.class).setDataAndType(ShareProvider.uriFor(this,ready),ShareProvider.mime(ready)).putExtra("name",ready.getName()));
    });
   }catch(Exception e){try{if(dest.exists())FileOps.deleteTree(dest);}catch(Exception ignored){}runOnUiThread(()->{busy=false;if(closed)return;progress.dismiss();if(ArchiveEngine.passwordError(e))password(()->preview(entry,external));else new GlDialog.Builder(this).setMessage(Ui.error(e)).setPositiveButton(tr("Понятно"),null).show();});}
  });
 }
 void extractForm(){
  File initial=archive.getParentFile();
  if(FileOpsSafeCache(initial))initial=Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);
  pickFolder(initial);
 }
 boolean FileOpsSafeCache(File f){try{return FileOps.inside(f,getCacheDir());}catch(IOException e){return true;}}
 void pickFolder(File folder){
  LinearLayout panel=new LinearLayout(this);panel.setOrientation(1);
  panel.addView(label(folder.getPath(),13,Ui.colors.text));
  List<File> dirs=new ArrayList<>();List<String> names=new ArrayList<>();
  names.add(tr("Накопители"));dirs.add(null);
  File parent=folder.getParentFile();if(parent!=null){names.add("↑  "+tr("На уровень выше"));dirs.add(parent);}
  File[] found=folder.listFiles(File::isDirectory);
  if(found!=null){Arrays.sort(found,(a,b)->a.getName().compareToIgnoreCase(b.getName()));for(File d:found){dirs.add(d);names.add(d.getName());}}
  ListView list=new ListView(this);list.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_list_item_1,names));
  panel.addView(list,new LinearLayout.LayoutParams(-1,dp(260)));
  android.app.Dialog dialog=new GlDialog.Builder(this).setTitle(tr("Куда распаковать?"))
   .setView(panel).setNegativeButton(tr("Отмена"),null)
   .setPositiveButton(tr("Выбрать эту папку"),(d,w)->extractName(folder)).create();
  list.setOnItemClickListener((p,v,pos,id)->{dialog.dismiss();File next=dirs.get(pos);if(next!=null)pickFolder(next);else{
   List<File> roots=MainActivity.storageRoots(this);String[] labels=new String[roots.size()];for(int i=0;i<labels.length;i++)labels[i]=roots.get(i).getPath();
   new GlDialog.Builder(this).setTitle(tr("Накопители")).setItems(labels,(d,w)->pickFolder(roots.get(w))).setNegativeButton(tr("Отмена"),null).show();
  }});dialog.show();
 }
 void extractName(File parent){
  EditText name=new EditText(this);name.setTextColor(Ui.colors.text);
  String base=archiveTitle().replaceFirst("(?i)\\.(zip|7z|rar|tar|gz|tgz|bz2|tbz2|xz|txz)$","");
  name.setText(base+"_unpacked");
  new GlDialog.Builder(this).setTitle(tr("Имя новой папки")).setMessage(parent.getPath()).setView(name)
   .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Распаковать"),(d,w)->{
    String leaf=name.getText().toString();Set<String> chosen=new HashSet<>(selected);File dest=new File(parent,leaf);
    run(tr("Распаковка"),()->{FileOps.validName(leaf);if(!parent.isDirectory())throw new IOException(tr("Нет доступа к папке назначения"));ArchiveEngine.extract(archive,dest,password,chosen,n->{});return tr("Распаковано: ")+dest.getPath();},false);
   }).show();
 }
 void createForm(){
  ScrollView sc=new ScrollView(this);LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);sc.addView(wrap);LinearLayout form=UiKit.panel(this);form.setPadding(dp(14),dp(14),dp(14),dp(14));UiKit.addPanel(wrap,form);body.addView(sc,new LinearLayout.LayoutParams(-1,-1));
  form.addView(label(tr("Выбрано объектов: ")+sources.size(),16,Ui.colors.text));
  EditText name=new EditText(this);name.setSingleLine();name.setText("GL_Archive");name.setTextColor(Ui.colors.text);form.addView(name);
  GlDialog.Choice type=new GlDialog.Choice(this);type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,new String[]{"ZIP","7z (LZMA2)"}));LinearLayout.LayoutParams typeParams=new LinearLayout.LayoutParams(-1,-2);typeParams.topMargin=dp(6);typeParams.bottomMargin=dp(6);form.addView(type,typeParams);
  CheckBox encrypt=new CheckBox(this);encrypt.setText(tr("Установить пароль (ZIP · AES-256)"));encrypt.setTextColor(Ui.colors.text);form.addView(encrypt);
  EditText pass=new EditText(this);pass.setInputType(129);pass.setHint(tr("Пароль"));pass.setTextColor(Ui.colors.text);pass.setVisibility(View.GONE);form.addView(pass);
  EditText confirm=new EditText(this);confirm.setInputType(129);confirm.setHint(tr("Повторить пароль"));confirm.setTextColor(Ui.colors.text);confirm.setVisibility(View.GONE);form.addView(confirm);
  encrypt.setOnCheckedChangeListener((v,checked)->{pass.setVisibility(checked?View.VISIBLE:View.GONE);confirm.setVisibility(checked?View.VISIBLE:View.GONE);if(!checked){pass.setText("");confirm.setText("");}});
  type.onSelectionChanged(()->{boolean zip=type.getSelectedItemPosition()==0;if(!zip)encrypt.setChecked(false);encrypt.setVisibility(zip?View.VISIBLE:View.GONE);});
  String parent=getIntent().getStringExtra("parent");
  form.addView(label(tr("Сохранение: ")+parent+tr("\nБез галочки «Установить пароль» создаётся обычный архив. Для 7z установка пароля пока не поддерживается. Существующие архивы не заменяются."),13,Ui.colors.muted));
  TextView create=button(tr("Создать архив"),()->{
   boolean seven=type.getSelectedItemPosition()==1;boolean protectedZip=!seven&&encrypt.isChecked();
   if(protectedZip&&pass.length()==0){pass.setError(tr("Введи пароль"));return;}
   if(protectedZip&&!pass.getText().toString().equals(confirm.getText().toString())){confirm.setError(tr("Пароли не совпадают"));return;}
   String n=name.getText().toString();String suffix=seven?".7z":".zip";if(!n.toLowerCase(Locale.ROOT).endsWith(suffix))n+=suffix;
   File dest=new File(parent,n);String finalName=n;char[] secret=protectedZip?pass.getText().toString().toCharArray():new char[0];
   ArrayList<File> inputs=new ArrayList<>();for(String path:sources)inputs.add(new File(path));
   run(tr("Создание архива"),()->{try{FileOps.validName(finalName);ArchiveEngine.create(inputs,dest,seven,secret,x->{});return tr("Создано: ")+dest.getPath();}finally{Arrays.fill(secret,'\0');}},true);
  });LinearLayout.LayoutParams createParams=new LinearLayout.LayoutParams(-2,-2);createParams.gravity=Gravity.END;createParams.topMargin=dp(12);form.addView(create,createParams);UiKit.styleForm(form);
 }
 interface Job{String run()throws Exception;}
 void run(String title,Job task,boolean finishOnSuccess){
  busy=true;ProgressDialog progress=new ProgressDialog(this);progress.setTitle(title);progress.setMessage(tr("Обрабатываем файлы…"));progress.setCancelable(false);progress.show();
  io.execute(()->{
   boolean success=false,needsPassword=false;String result;
   try{result=task.run();success=true;}catch(Exception e){result=tr("Не выполнено: ")+Ui.error(e);needsPassword=ArchiveEngine.passwordError(e);}
   String message=result;boolean ok=success,askPassword=needsPassword;
   runOnUiThread(()->{busy=false;if(closed)return;progress.dismiss();
    if(askPassword){password(()->run(title,task,finishOnSuccess));return;}
    new GlDialog.Builder(this).setMessage(message).setPositiveButton(tr("Понятно"),(d,w)->{if(ok&&finishOnSuccess)finish();}).show();
   });
  });
 }
 @Override public void onBackPressed(){if(busy)return;if(!prefix.isEmpty()){prefix=ArchiveTree.parent(prefix);showList();}else super.onBackPressed();}
 @Override protected void onDestroy(){closed=true;io.execute(()->{if(archive!=null&&archive.getParentFile().equals(getCacheDir()))archive.delete();Arrays.fill(password,'\0');});io.shutdown();super.onDestroy();}
}
