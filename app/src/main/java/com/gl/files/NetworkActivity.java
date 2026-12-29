package com.gl.files;
import static com.gl.files.Ui.tr;
import android.app.*;import android.content.*;import android.database.Cursor;import android.net.*;import android.os.*;import android.provider.OpenableColumns;import android.view.*;import android.widget.*;import org.json.*;import java.io.*;import java.net.*;import java.util.*;import java.util.concurrent.*;

public class NetworkActivity extends ThemedActivity {
 LinearLayout root,body,bar;TextView title,info;ExecutorService io=Executors.newFixedThreadPool(2);volatile int generation=0;volatile boolean stopped=false;RemoteClient.Profile profile;String path="/";boolean cloud=false;File pendingUpload;ArrayList<JSONObject> saved=new ArrayList<>();
 private final NavigationHistory<RemotePage> history = new NavigationHistory<>();
 private Art.Icon forwardButton;
 private boolean transferring, resumed;
 private PullRefreshLayout pullRefresh;
 private boolean refreshingFiles, browsing;
 private Runnable openOnResume;

 private final class RemotePage {
  final RemoteClient.Profile connection = profile;
  final String directory = path;

  void open() {
   profile = connection;
   path = directory;
   if (profile == null) home();
   else load();
  }
 }

 private void navigate(RemoteClient.Profile connection, String directory) {
  history.visit(new RemotePage());
  profile = connection;
  path = directory;
  load();
 }

 private void updateForward() {
  forwardButton.setEnabled(!transferring && history.canGoForward());
  forwardButton.setAlpha(forwardButton.isEnabled() ? 1f : .35f);
 }

 @Override protected void onResume() {
  super.onResume();
  resumed = true;
  if (openOnResume != null) {
   Runnable open = openOnResume;
   openOnResume = null;
   open.run();
  }
 }

 @Override protected void onPause() {
  resumed = false;
  super.onPause();
 }

 int dp(int v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}TextView label(String s,int size,int c){TextView t=new TextView(this);t.setText(s);t.setTextColor(c);t.setTextSize(size);t.setPadding(dp(12),dp(9),dp(12),dp(9));return t;}TextView button(String s,Runnable r){return UiKit.command(this,s,r);}
 @Override public void onCreate(Bundle b){super.onCreate(b);cloud=getIntent().getBooleanExtra("cloud",false);root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(12),dp(6),dp(12),0);root.setBackgroundColor(Ui.colors.background);setContentView(root);bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.addView(Art.nav(this,"back",this::onBackPressed),new LinearLayout.LayoutParams(dp(44),dp(44)));forwardButton=Art.nav(this,"forward",()->{if(!transferring&&history.canGoForward())history.forward(new RemotePage()).open();});
 bar.addView(forwardButton,new LinearLayout.LayoutParams(dp(44),dp(44)));
 bar.addView(Art.nav(this,"home",()->{if(!transferring)Art.openHome(this);}),new LinearLayout.LayoutParams(dp(44),dp(44)));title=label(cloud?tr("Облака"):tr("Сеть и компьютер"),18,Ui.colors.text);title.setMaxLines(2);title.setEllipsize(android.text.TextUtils.TruncateAt.END);title.setPadding(dp(6),0,0,0);bar.setMinimumHeight(dp(48));bar.addView(title,new LinearLayout.LayoutParams(0,-2,1));root.addView(bar);info=label(tr("Подключения GL"),12,Ui.colors.muted);root.addView(info);ScrollView sc=new ScrollView(this);body=new LinearLayout(this);body.setOrientation(1);sc.addView(body);pullRefresh=new PullRefreshLayout(this,()->{if(profile==null)home();else load();},()->browsing&&!transferring&&!refreshingFiles);pullRefresh.addView(sc,new android.widget.FrameLayout.LayoutParams(-1,-1));root.addView(pullRefresh,new LinearLayout.LayoutParams(-1,0,1));try{JSONArray a=new JSONArray(Vault.load(this));for(int i=0;i<a.length();i++)saved.add(a.getJSONObject(i));}catch(Exception e){new GlDialog.Builder(this).setMessage(tr("Сохранённые подключения недоступны. Можно добавить новые; старые будут заменены только при явном сохранении.")).setPositiveButton(tr("Понятно"),null).show();}home();}
 void home(){
  browsing=true;refreshingFiles=false;pullRefresh.finishRefresh();generation++;profile=null;updateForward();body.removeAllViews();title.setText(cloud?tr("Облака"):tr("Сеть и компьютер"));info.setText(cloud?tr("WebDAV и облачные документы Android"):"SMB · FTP/FTPS · SFTP · WebDAV");
  LinearLayout shortcuts=UiKit.commands(this);
  if(cloud){
   UiKit.addCommand(shortcuts,UiKit.command(this,tr("Облачный файл через Android"),"Облака",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,12);}));
   UiKit.addCommand(shortcuts,UiKit.command(this,tr("Добавить облако WebDAV"),"remote-dav",()->form("WebDAV HTTPS","",443)));
  }else{
   UiKit.addCommand(shortcuts,UiKit.command(this,tr("Добавить удалённое место"),"Сеть",this::remoteLocations));
   UiKit.addCommand(shortcuts,UiKit.command(this,tr("Доступ из сети"),"share",()->startActivity(new Intent(this,ShareActivity.class))));
  }
  UiKit.addPanel(body,shortcuts);
  TextView note=label(cloud?tr("Выбери установленный облачный провайдер в системном окне. WebDAV: Nextcloud, ownCloud и совместимые сервисы; адрес и пароль приложения берутся у провайдера. Google Drive/Dropbox/OneDrive через собственный OAuth здесь пока не подключены."):tr("Компьютер и телефон должны быть в одной сети. Для SMB включи общий доступ к нужной папке на ПК. Открытый порт означает доступную службу, а не гарантированный вход."),12,Ui.colors.muted);note.setLineSpacing(dp(2),1);UiKit.addPanel(body,note);
  if(!saved.isEmpty()){
   UiKit.addPanel(body,label(tr("СОХРАНЁННЫЕ ПОДКЛЮЧЕНИЯ"),11,Ui.colors.muted));LinearLayout connections=UiKit.commands(this);
   for(JSONObject j:saved){TextView t=button(j.optString("type")+" · "+j.optString("host")+j.optString("base"),()->{RemoteClient.Profile p=from(j);if(p.pass.isEmpty()&&!p.user.isEmpty())form(p.type,p.host,p.port,p);else navigate(p,p.base);});
    t.setOnLongClickListener(v->{new GlDialog.Builder(this).setMessage(tr("Удалить сохранённое подключение?")).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Удалить"),(d,w)->{saved.remove(j);persist();home();}).show();return true;});UiKit.addCommand(connections,t);
   }UiKit.addPanel(body,connections);
  }
 }

 private void remoteLocations() {
  new GlDialog.Builder(this)
          .setTitle(tr("Добавить удалённое место")).setCentered()
          .setItems(new String[]{tr("Локальная сеть"), "SMB", "FTP", "SFTP", "WebDAV"}, (dialog, which) -> {
           switch (which) {
            case 0: discover(); break;
            case 1: form("SMB", "", 445); break;
            case 2:
             new GlDialog.Builder(this).setTitle("FTP")
                     .setItems(new String[]{"FTP", "FTPS (TLS)"}, (choice, protocol) ->
                             form(protocol == 0 ? "FTP" : "FTPS", "", 21)).show();
             break;
            case 3: form("SFTP", "", 22); break;
            case 4: form("WebDAV HTTPS", "", 443); break;
           }
          }).show();
 }
 RemoteClient.Profile from(JSONObject j){RemoteClient.Profile p=new RemoteClient.Profile();p.type=j.optString("type","SMB");p.host=j.optString("host");p.port=j.optInt("port",445);p.base=j.optString("base","/");p.user=j.optString("user");p.pass=j.optString("pass");p.domain=j.optString("domain");p.hostKey=j.optString("host_key");return p;}
 JSONObject json(RemoteClient.Profile p,boolean pass)throws Exception {JSONObject j=new JSONObject();j.put("type",p.type);j.put("host",p.host);j.put("port",p.port);j.put("base",p.base);j.put("user",p.user);j.put("domain",p.domain);j.put("host_key",p.hostKey);j.put("pass",pass?p.pass:"");return j;}
 void persist(){try{Vault.save(this,new JSONArray(saved).toString());}catch(Exception e){message(tr("Не удалось сохранить подключения: ")+Ui.error(e));}}
 EditText field(LinearLayout form,String hint,String value,int input){TextView caption=label(hint,12,Ui.colors.muted);caption.setPadding(dp(4),dp(8),dp(4),dp(4));form.addView(caption);EditText e=new EditText(this);e.setTextColor(Ui.colors.text);e.setHintTextColor(Ui.colors.muted);e.setHint(hint);e.setText(value);e.setSingleLine();e.setInputType(input);UiKit.input(e);LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);lp.topMargin=dp(4);lp.bottomMargin=dp(6);form.addView(e,lp);return e;}
 void form(String type,String host,int port){form(type,host,port,null);}
 void form(String type,String host,int port,RemoteClient.Profile old){LinearLayout f=new LinearLayout(this);f.setPadding(dp(4),dp(4),dp(4),dp(4));f.setOrientation(1);f.addView(label(type+((type.equals("FTP")||type.equals("WebDAV HTTP"))?tr(" · передача без шифрования"):""),16,Ui.colors.accent));EditText h=field(f,tr("Сервер: 192.168.1.10 или имя"),host,1),po=field(f,tr("Порт"),String.valueOf(port),2),base=field(f,type.equals("SMB")?tr("Общая папка: /Share/"):tr("Путь на сервере: /"),old==null?"/":old.base,1),user=field(f,tr("Пользователь"),old==null?"":old.user,1),pass=field(f,tr("Пароль / пароль приложения"),old==null?"":old.pass,129);EditText domain=type.equals("SMB")?field(f,tr("Домен SMB (можно пусто)"),old==null?"":old.domain,1):null;
 EditText hostKey=type.equals("SFTP")?field(f,tr("Отпечаток ключа сервера SHA256"),old==null?"":old.hostKey,1):null;
 if(hostKey!=null)f.addView(label(tr("Сверь отпечаток SHA256 с ключом на SSH-сервере."),12,Ui.colors.muted));CheckBox remember=new CheckBox(this);remember.setText(tr("Сохранить подключение"));remember.setTextColor(Ui.colors.text);f.addView(remember);CheckBox secret=new CheckBox(this);secret.setText(tr("Запомнить пароль (защита Android Keystore)"));secret.setTextColor(Ui.colors.text);f.addView(secret);ScrollView sc=new ScrollView(this);sc.addView(f);AlertDialog dialog=new GlDialog.Builder(this).setTitle(tr("Подключение")).setView(sc).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Подключиться"),null).create();dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(b->{try{RemoteClient.Profile p=new RemoteClient.Profile();p.type=type;p.host=h.getText().toString().trim();if(!p.host.matches("[a-zA-Z0-9._:-]+"))throw new IOException(tr("Укажи имя сервера без схемы и пути"));p.port=Integer.parseInt(po.getText().toString());if(p.port<1||p.port>65535)throw new IOException(tr("Порт от 1 до 65535"));p.base=RemoteClient.path(base.getText().toString().trim());if(!p.base.endsWith("/"))p.base+="/";p.user=user.getText().toString();p.pass=pass.getText().toString();p.domain=domain==null?"":domain.getText().toString();p.hostKey=hostKey==null?"":hostKey.getText().toString().trim();
 if(hostKey!=null&&!p.hostKey.matches("SHA256:[A-Za-z0-9+/]{43}=?")){hostKey.setError(tr("Укажи отпечаток ключа сервера SHA256"));return;}if(remember.isChecked()){JSONObject j=json(p,secret.isChecked());saved.removeIf(x->x.optString("host").equals(p.host)&&x.optString("type").equals(p.type)&&x.optString("base").equals(p.base)&&x.optInt("port",445)==p.port&&x.optString("user").equals(p.user));saved.add(j);persist();}profile=p;path=p.base;dialog.dismiss();load();}catch(Exception e){h.setError(Ui.error(e));}}));dialog.show();}
 void loading(String text,boolean radar){browsing=false;body.removeAllViews();body.addView(new Art.Scan(this,radar),new LinearLayout.LayoutParams(-1,dp(145)));body.addView(label(text,15,Ui.colors.accent));}
 void load(){updateForward();int id=++generation;RemoteClient.Profile p=profile;String dir=path;title.setText(p.type+" · "+p.host);info.setText(dir);loading(tr("Получаем список файлов…"),true);refreshingFiles=true;io.execute(()->{try{List<RemoteClient.Entry> entries;try(RemoteClient client=new RemoteClient(p)){entries=client.list(dir);}runOnUiThread(()->{if(stopped||id!=generation)return;refreshingFiles=false;browsing=true;pullRefresh.finishRefresh();body.removeAllViews();LinearLayout navigation=UiKit.toolbar(this,
  UiKit.tool(this,tr("Уровень выше"),"back",this::up),
  UiKit.tool(this,tr("Загрузить файл на сервер"),"copy",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(i,13);}),
  UiKit.tool(this,tr("Создать папку"),"new-folder",this::mkdir));UiKit.addPanel(body,navigation);for(RemoteClient.Entry e:entries){LinearLayout row=Art.fileRow(this,e.name,e.directory,e.directory?"":MainActivity.size(e.size));
 UiKit.rowTouch(row);
 row.setOnClickListener(v->{if(e.directory){navigate(profile,e.path);}else fileMenu(e);});
 LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(-1,-2);
 params.bottomMargin=dp(6);
 body.addView(row,params);}if(entries.isEmpty())body.addView(label(tr("Папка пуста"),16,Ui.colors.muted));info.setText(dir+" · "+entries.size()+tr(" объектов"));});}catch(Exception e){runOnUiThread(()->{if(stopped||id!=generation)return;refreshingFiles=false;browsing=true;pullRefresh.finishRefresh();body.removeAllViews();body.addView(label(tr("Подключение не выполнено\n")+Ui.error(e),16,Ui.colors.text));body.addView(button(tr("Повторить"),this::load));body.addView(button(tr("Изменить параметры"),()->form(p.type,p.host,p.port,p)));body.addView(button(tr("К подключениям"),this::home));});}});}
 void up() {
  if (profile == null) { home(); return; }
  String base = profile.base.endsWith("/") ? profile.base : profile.base + "/";
  if (path.equals(base) || path.equals("/") || path.equals(profile.base)) {
   history.visit(new RemotePage());
   home();
   return;
  }
  String trimmed = path.endsWith("/") ? path.substring(0, path.length() - 1) : path;
  int slash = trimmed.lastIndexOf('/');
  String parent = slash <= 0 ? "/" : trimmed.substring(0, slash + 1);
  navigate(profile, parent.startsWith(base) ? parent : base);
 }
 interface Job{String run()throws Exception;}
 void job(String label,Job task,Runnable after){int id=++generation;loading(label,true);io.execute(()->{String result;try{result=task.run();}catch(Exception e){result=tr("Ошибка: ")+Ui.error(e);}String msg=result;runOnUiThread(()->{if(stopped||id!=generation)return;if(msg!=null&&!msg.isEmpty())message(msg);if(after!=null)after.run();else if(profile!=null)load();else home();});});}
 interface Transfer {
  String run(TransferService.Progress progress) throws Exception;
 }

 private void transfer(String title, String name, Transfer operation) {
  if (transferring) return;
  transferring = true;
  updateForward();
  int id = ++generation;
  loading(title, true);
  body.addView(button(tr("Свернуть"), () -> moveTaskToBack(true)));
  TransferService.submit(this, io, title, name, progress -> {
   String message;
   String error = null;
   try {
    message = operation.run(progress);
   } catch (Exception failure) {
    error = Ui.error(failure);
    message = tr("Ошибка: ") + error;
   }
   String result = message;
   runOnUiThread(() -> {
    transferring = false;
    if (stopped || id != generation) return;
    if (result != null) message(result);
    if (profile != null) load();
    else home();
   });
   return error;
  });
 }

 private java.util.function.LongConsumer countProgress(TransferService.Progress progress, String name, long total) {
  return new java.util.function.LongConsumer() {
   long transferred;

   @Override public void accept(long bytes) {
    transferred += bytes;
    progress.update(TransferIO.percent(transferred, total), () -> name + " · " + MainActivity.size(transferred)
            + (total > 0 ? " / " + MainActivity.size(total) : ""));
   }
  };
 }

 void fileMenu(RemoteClient.Entry entry) {
  String openLabel = ShareProvider.isApk(entry.name) ? "Скачать и установить" : "Открыть встроенной читалкой";
  new GlDialog.Builder(this).setTitle(entry.name)
          .setItems(new String[]{tr(openLabel), tr("Скачать в Downloads/GL Files"),tr("Открыть с помощью")},
                  (dialog, which) -> {
   RemoteClient.Profile connection = profile;
   boolean preview = which != 1;
   transfer(tr("Загрузка файла"), entry.name, progress -> download(connection, entry, preview, which == 2, progress));
  }).show();
 }

 private String download(RemoteClient.Profile connection, RemoteClient.Entry entry, boolean preview, boolean external,
                         TransferService.Progress progress) throws Exception {
  FileOps.validName(entry.name);
  File parent = preview ? getCacheDir()
          : new File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS), "GL Files");
  if (!parent.isDirectory() && !parent.mkdirs()) throw new IOException(tr("Нет доступа к загрузкам"));
  File destination = preview ? File.createTempFile("gl-network-", "-" + entry.name, parent)
          : new File(parent, entry.name);
  if (!preview && destination.exists()) throw new IOException(tr("Файл с таким именем уже есть"));
  File stage = null;
  boolean complete = false;
  try {
   stage = File.createTempFile(".gl-part-", ".download", parent);
   try (RemoteClient client = new RemoteClient(connection);
        OutputStream out = TransferIO.countWrites(new FileOutputStream(stage), countProgress(progress, entry.name, entry.size))) {
    client.download(entry.path, out);
   }
   if (preview) java.nio.file.Files.delete(destination.toPath());
   java.nio.file.Files.move(stage.toPath(), destination.toPath());
   complete = true;
  } finally {
   if (stage != null) stage.delete();
   if (!complete && preview) destination.delete();
  }
  if (!preview) return tr("Сохранено: ") + destination.getPath();
  runOnUiThread(() -> {
   if (stopped) {
    destination.delete();
    return;
   }
   Runnable open = () -> {
    if(external){ExternalOpen.show(this,ShareProvider.uriFor(this,destination),ShareProvider.mime(destination),entry.name);}
    else if (ShareProvider.isApk(entry.name)) {
     installApk(ShareProvider.uriFor(this, destination));
    } else {
     startActivity(ArchiveActivity.supports(entry.name)
             ? new Intent(this, ArchiveActivity.class).putExtra("path", destination.getPath())
             : new Intent(this, ReaderActivity.class).setDataAndType(Uri.fromFile(destination), ShareProvider.mime(destination))
                     .putExtra("name", entry.name));
    }
   };
   if (resumed) open.run();
   else openOnResume = open;
  });
  return null;
 }
 void mkdir(){EditText e=new EditText(this);new GlDialog.Builder(this).setTitle(tr("Новая папка на сервере")).setView(e).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Создать"),(d,w)->{RemoteClient.Profile p=profile;String dir=path;job(tr("Создаём папку…"),()->{String target=RemoteClient.child(dir,e.getText().toString());try(RemoteClient c=new RemoteClient(p)){c.mkdir(target);}return tr("Папка создана");},null);}).show();}
 @Override public void onActivityResult(int request, int result, Intent data) {
  super.onActivityResult(request, result, data);
  if (result != RESULT_OK || data == null || data.getData() == null) return;
  Uri uri = data.getData();
  String displayName = "Документ.txt";
  try (Cursor cursor = getContentResolver().query(uri, new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
   if (cursor != null && cursor.moveToFirst() && !cursor.isNull(0)) displayName = cursor.getString(0);
  } catch (Exception ignored) {}
  String name = displayName;
  if (request == 12) {
   String mime = getContentResolver().getType(uri);
   if (ShareProvider.isApk(name) || ShareProvider.APK_MIME.equals(mime)) installApk(uri);
   else startActivity(new Intent(this, ReaderActivity.class).setDataAndType(uri, mime)
           .putExtra("name", name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
  } else if (request == 13 && profile != null) {
   RemoteClient.Profile connection = profile;
   String directory = path;
   new GlDialog.Builder(this).setTitle(tr("Загрузить на сервер?")).setMessage(name + "\n" + connection.host + directory)
           .setNegativeButton(tr("Отмена"), null).setPositiveButton(tr("Загрузить"), (dialog, which) ->
                   transfer(tr("Передаём файл…"), name, progress -> upload(connection, directory, uri, name, progress))).show();
  }
 }

 private String upload(RemoteClient.Profile connection, String directory, Uri uri, String name,
                       TransferService.Progress progress) throws Exception {
  FileOps.validName(name);
  File temp = File.createTempFile("gl-upload-", ".part", getCacheDir());
  try {
   progress.update(-1, name + " · " + tr("Подготовка файла…"));
   try (InputStream in = getContentResolver().openInputStream(uri); OutputStream out = new FileOutputStream(temp)) {
    if (in == null) throw new IOException(tr("Не удалось открыть файл"));
    FileOps.transfer(in, out, Long.MAX_VALUE);
   }
   try (RemoteClient client = new RemoteClient(connection)) {
    client.upload(RemoteClient.child(directory, name), temp, countProgress(progress, name, temp.length()));
   }
   return tr("Загружено: ") + name;
  } finally {
   temp.delete();
  }
 }
 public static class Lan {public String ip;public int prefix;Lan(String i,int p){ip=i;prefix=p;}}
 public static Lan lan(Context c){ConnectivityManager cm=(ConnectivityManager)c.getSystemService(CONNECTIVITY_SERVICE);for(Network n:cm.getAllNetworks()){NetworkCapabilities caps=cm.getNetworkCapabilities(n);if(caps==null||(!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)&&!caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)))continue;LinkProperties props=cm.getLinkProperties(n);if(props!=null)for(LinkAddress a:props.getLinkAddresses())if(a.getAddress() instanceof Inet4Address&&!a.getAddress().isLoopbackAddress())return new Lan(a.getAddress().getHostAddress(),a.getPrefixLength());}return null;}
 void discover(){Lan lan=lan(this);if(lan==null){message(tr("Подключись к Wi-Fi или Ethernet. Поиск через мобильную сеть не выполняется."));return;}int id=++generation;String[] oct=lan.ip.split("\\.");String prefix=oct[0]+"."+oct[1]+"."+oct[2]+".";int rangePrefix=Math.max(24,Math.min(32,lan.prefix)),mask=rangePrefix==32?-1:(int)(0xffffffffL<<(32-rangePrefix));long ipNum=0;for(String s:oct)ipNum=(ipNum<<8)|Integer.parseInt(s);long start=ipNum&(mask&0xffffffffL),end=start+(1L<<(32-rangePrefix))-1;loading(tr("Ищем SMB/FTP: ")+prefix+tr("…\nТолько текущая локальная сеть, до 256 адресов"),true);info.setText(tr("Локальный адрес: ")+lan.ip);io.execute(()->{ExecutorService probes=Executors.newFixedThreadPool(24);ArrayList<String[]> found=new ArrayList<>();ArrayList<Future<String[]>> jobs=new ArrayList<>();for(long n=start;n<=end;n++){String host=((n>>24)&255)+"."+((n>>16)&255)+"."+((n>>8)&255)+"."+(n&255);if(host.equals(lan.ip))continue;jobs.add(probes.submit(()->{if(stopped||generation!=id)return null;for(int port:new int[]{445,21}){try(Socket s=new Socket()){s.connect(new InetSocketAddress(host,port),350);return new String[]{host,port==445?"SMB":"FTP"};}catch(IOException ignored){}}return null;}));}try{for(Future<String[]> f:jobs){String[] x=f.get();if(x!=null)found.add(x);}}catch(Exception ignored){}finally{probes.shutdownNow();}runOnUiThread(()->{if(stopped||generation!=id)return;body.removeAllViews();info.setText(tr("Найдено служб: ")+found.size());for(String[] x:found)body.addView(button(x[0]+" · "+x[1],()->form(x[1],x[0],x[1].equals("SMB")?445:21)));if(found.isEmpty())body.addView(label(tr("Службы SMB/FTP не найдены. Проверь общий доступ, брандмауэр и изоляцию Wi-Fi. Можно подключиться по адресу вручную."),15,Ui.colors.muted));body.addView(button(tr("Повторить поиск"),this::discover));body.addView(button(tr("Назад"),this::home));});});}
 void message(String s){if(!stopped)new GlDialog.Builder(this).setMessage(s).setPositiveButton(tr("Понятно"),null).show();}
 @Override public void onBackPressed() {
  if (transferring) { moveTaskToBack(true); return; }
  generation++;
  if (history.canGoBack()) history.back(new RemotePage()).open();
  else if (profile != null) up();
  else homeOrFinish();
 }void homeOrFinish(){if(info.getText().toString().contains(tr("Локальный"))||info.getText().toString().contains(tr("Найдено")))home();else finish();}
 @Override public void onDestroy(){stopped=true;generation++;io.shutdown();super.onDestroy();}
}
