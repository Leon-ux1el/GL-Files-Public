package com.gl.files;
import static com.gl.files.Ui.tr;

import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.io.*;
import java.nio.file.*;
import java.text.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends ThemedActivity {
    static final String TRASH=".GLFilesTrash";
    final ExecutorService io=Executors.newFixedThreadPool(2);
    final ArrayList<File> files=new ArrayList<>(),clipboard=new ArrayList<>();
    final LinkedHashSet<File> selected=new LinkedHashSet<>();
    final HashMap<File,String> trashNames=new HashMap<>();
    LinearLayout screen,body,actions; TextView title,subtitle,status; ListView list;
    android.content.SharedPreferences prefs; File folder; String mode="home",query="",sort="name";boolean cutting=false,busy=false,hadAccess=false;volatile int generation=0;
    boolean reopenSettings;
    private GlDialog transferDialog;
    private PullRefreshLayout pullRefresh;
    private boolean refreshingFiles;
    private Art.Icon closeButton, backButton, forwardButton, homeButton;
    private View menuButton;
    private final NavigationHistory<Page> history = new NavigationHistory<>();
    private ArrayList<File> homeRoots = new ArrayList<>();
    private final BroadcastReceiver storageChanges = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { refreshStorage(); }
    };
    private RowSize rowSize = RowSize.NORMAL;
    String searchKind="Все",searchExt=""; File searchRoot=null; int scanned=0;
    final String[] categories={"Фото","Видео","Аудио","Документы","APK-файлы","Новые файлы","Большие файлы"};
    @Override public void onCreate(Bundle saved) {
        super.onCreate(saved);
        prefs = Ui.settings(this);
        sort = prefs.getString("sort", "name");
        rowSize = RowSize.fromKey(prefs.getString("row_size", "normal"));
        hadAccess = access();
        boolean openingStartupFolder = false;
        if (saved != null) {
            mode = saved.getString("mode", "home");
            String path = saved.getString("folder");
            if (path != null) folder = new File(path);
            query = saved.getString("query", "");
            searchKind = saved.getString("searchKind", "Все");
            searchExt = saved.getString("searchExt", "");
            String root = saved.getString("searchRoot");
            if (root != null) searchRoot = new File(root);
        } else if (getIntent().getBooleanExtra("show_backups", false)) {
            folder = AppsActivity.backupDirectory();
            folder.mkdirs();
            mode = "folder";
        } else if (getIntent().hasExtra("analysis_folder")) {
            String path = getIntent().getStringExtra("analysis_folder");
            if (path != null) folder = mountedFolder(path);
            if (folder != null) mode = "folder";
        } else if (hadAccess && !getIntent().getBooleanExtra("open_home", false)) {
            folder = startupFolder();
            if (folder != null) {
                mode = "folder";
                openingStartupFolder = true;
            }
        }
        Object retained = getLastNonConfigurationInstance();
        if (retained instanceof ClipboardState) {
            ClipboardState state = (ClipboardState) retained;
            clipboard.addAll(state.files);
            cutting = state.cutting;
        }
        build();
        refresh(openingStartupFolder);
        if (saved != null && saved.getBoolean("reopenSettings")) screen.post(this::showSettings);
    }

    private File startupFolder() {
        String start = prefs.getString("startup_mode", "home");
        if ("last".equals(start)) return mountedFolder(prefs.getString("last_folder", ""));
        if ("chosen".equals(start)) return mountedFolder(prefs.getString("startup_folder", ""));
        return null;
    }

    private File mountedFolder(String path) {
        if (path.isEmpty() || !access()) return null;
        try {
            File directory = new File(path).getCanonicalFile();
            if (!directory.isDirectory() || !directory.canRead()) return null;
            for (File root : storageRoots(this)) {
                if (FileOps.inside(directory, root)) return directory;
            }
        } catch (IOException | SecurityException ignored) {}
        return null;
    }

    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("mode",mode);
        out.putString("query",query);
        out.putString("searchKind",searchKind);
        out.putString("searchExt",searchExt);
        if (searchRoot != null) out.putString("searchRoot",searchRoot.getPath());
        if (folder != null) out.putString("folder",folder.getPath());
        out.putBoolean("reopenSettings",reopenSettings);
    }

    @Override public Object onRetainNonConfigurationInstance() {
        return new ClipboardState(new ArrayList<>(clipboard), cutting);
    }

    private static final class ClipboardState {
        final ArrayList<File> files;
        final boolean cutting;
        ClipboardState(ArrayList<File> files, boolean cutting) {
            this.files = files;
            this.cutting = cutting;
        }
    }

    @Override protected void onStart() {
        super.onStart();
        IntentFilter filter = new IntentFilter();
        filter.addAction(Intent.ACTION_MEDIA_MOUNTED);
        filter.addAction(Intent.ACTION_MEDIA_UNMOUNTED);
        filter.addAction(Intent.ACTION_MEDIA_EJECT);
        filter.addAction(Intent.ACTION_MEDIA_REMOVED);
        filter.addAction(Intent.ACTION_MEDIA_BAD_REMOVAL);
        filter.addDataScheme("file");
        if (Build.VERSION.SDK_INT >= 33) registerReceiver(storageChanges, filter, Context.RECEIVER_EXPORTED);
        else registerReceiver(storageChanges, filter);
    }

    @Override protected void onStop() {
        unregisterReceiver(storageChanges);
        super.onStop();
    }

    @Override public void onResume() {
        super.onResume();
        if (hadAccess != access()) {
            hadAccess = access();
            if (!busy) refresh();
        } else {
            refreshStorage();
        }
    }

    private void refreshStorage() {
        if (!busy && !refreshingFiles && hadAccess && mode.equals("home")) refresh();
    }

    @Override protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        if (intent.getBooleanExtra("open_home", false)) go("home");
    }
    @Override public void onDestroy(){
        generation++;
        io.shutdown();
        if (transferDialog != null) transferDialog.dismiss();
        super.onDestroy();
    }
    int dp(float v){return (int)(getResources().getDisplayMetrics().density*v+.5f);}
    GradientDrawable shape(int c,int r){GradientDrawable d=new GradientDrawable();d.setColor(c);d.setCornerRadius(dp(r));return d;}
    TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
    TextView button(String s,Runnable r){TextView t=UiKit.button(this,s,()->{if(!busy)r.run();});if(s.equals("⋮"))Art.buttonIcon(t,"more");return t;}
    void build(){
        screen=new LinearLayout(this);screen.setOrientation(1);screen.setPadding(dp(12),dp(4),dp(12),0);screen.setBackgroundColor(Ui.colors.background);setContentView(screen);
        LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);
        closeButton = Art.nav(this, "close", () -> { if (!busy) finishAndRemoveTask(); });
        backButton = Art.nav(this, "back", this::onBackPressed);
        forwardButton = Art.nav(this, "forward", this::goForward);
        homeButton = Art.nav(this, "home", () -> go("home"));
        for (Art.Icon icon : new Art.Icon[]{closeButton, backButton, forwardButton, homeButton}) {
            bar.addView(icon, new LinearLayout.LayoutParams(dp(44), dp(44)));
        }
        LinearLayout labels = new LinearLayout(this);
        labels.setOrientation(LinearLayout.VERTICAL);
        labels.setGravity(Gravity.CENTER_VERTICAL);
        labels.setPadding(dp(6), 0, 0, 0);
        title = text(tr("Файлы"), 18, Ui.colors.text);
        title.setTypeface(null, Typeface.BOLD);
        title.setSingleLine(true);
        title.setEllipsize(android.text.TextUtils.TruncateAt.END);
        subtitle = text("", 9, Ui.colors.accent);
        subtitle.setSingleLine(true);
        subtitle.setEllipsize(android.text.TextUtils.TruncateAt.START);
        labels.addView(title);
        labels.addView(subtitle);
        labels.setMinimumHeight(dp(48));bar.addView(labels, new LinearLayout.LayoutParams(0, -2, 1));
        menuButton=Art.nav(this, "menu", this::menu);
        bar.addView(menuButton, new LinearLayout.LayoutParams(dp(44), dp(44)));
        screen.addView(bar);
        body=new LinearLayout(this);body.setOrientation(1);pullRefresh=new PullRefreshLayout(this,this::refresh,()->!busy&&!refreshingFiles&&access()&&!mode.equals("searchform"));pullRefresh.addView(body,new android.widget.FrameLayout.LayoutParams(-1,-1));screen.addView(pullRefresh,new LinearLayout.LayoutParams(-1,0,1));
        actions=new LinearLayout(this);actions.setOrientation(1);screen.addView(actions);updateActions();
    }
    boolean access(){return Build.VERSION.SDK_INT>=30?Environment.isExternalStorageManager():checkSelfPermission(android.Manifest.permission.WRITE_EXTERNAL_STORAGE)==PackageManager.PERMISSION_GRANTED;}
    void permission(){if(Build.VERSION.SDK_INT>=30){try{startActivity(new Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,Uri.parse("package:"+getPackageName())));}catch(Exception e){startActivity(new Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION));}}else requestPermissions(new String[]{android.Manifest.permission.READ_EXTERNAL_STORAGE,android.Manifest.permission.WRITE_EXTERNAL_STORAGE},1);}
    @Override public void onRequestPermissionsResult(int r,String[] p,int[] results){super.onRequestPermissionsResult(r,p,results);if(r==1){hadAccess=access();refresh();}}
    public static ArrayList<File> storageRoots(Context context){
        ArrayList<File> result=new ArrayList<>();result.add(Environment.getExternalStorageDirectory());
        File[] dirs=context.getExternalFilesDirs(null);
        if(dirs!=null)for(File d:dirs)if(d!=null){String p=d.getAbsolutePath();int i=p.indexOf("/Android/");if(i>0){File f=new File(p.substring(0,i));if(!result.contains(f))result.add(f);}}
        if(Build.VERSION.SDK_INT>=30){android.os.storage.StorageManager sm=(android.os.storage.StorageManager)context.getSystemService(STORAGE_SERVICE);for(android.os.storage.StorageVolume v:sm.getStorageVolumes()){File f=v.getDirectory();if(f!=null&&!result.contains(f))result.add(f);}}
        return result;
    }
    void refresh() { refresh(false); }

    private void refresh(boolean openingStartupFolder){
        refreshingFiles=false;
        int id=++generation;selected.clear();files.clear();trashNames.clear();list=null;body.removeAllViews();updateActions();
        title.setText(mode.equals("home")?tr("Файлы"):mode.equals("folder")?(folder==null?tr("Папка"):folder.getName()):mode.equals("trash")?tr("Корзина"):mode.equals("favorites")?tr("Избранное"):mode.equals("apps")?tr("Приложения"):tr(mode));
        boolean home = mode.equals("home");
        closeButton.setVisibility(home ? View.VISIBLE : View.GONE);
        backButton.setVisibility(home ? View.GONE : View.VISIBLE);
        homeButton.setVisibility(home ? View.GONE : View.VISIBLE);
        forwardButton.setVisibility(home ? View.GONE : View.VISIBLE);
        forwardButton.setEnabled(history.canGoForward());
        forwardButton.setAlpha(forwardButton.isEnabled() ? 1f : .35f);
        subtitle.setText(mode.equals("folder") && folder != null ? folder.getPath() : "");
        subtitle.setVisibility(mode.equals("folder") || mode.equals("searchform") ? View.VISIBLE : View.GONE);
        if(!access()){welcome();pullRefresh.finishRefresh();return;}
        if(mode.equals("home")){home();pullRefresh.finishRefresh();return;}
        if(mode.equals("apps")){pullRefresh.finishRefresh();apps();return;}
        if(mode.equals("searchform")){searchForm();pullRefresh.finishRefresh();return;}
        refreshingFiles=true;
        status=text(tr("Загрузка…"),12,Ui.colors.muted);status.setPadding(dp(3),dp(10),0,dp(10));body.addView(status);
        Art.Scan scan=new Art.Scan(this,false);body.addView(scan,new LinearLayout.LayoutParams(-1,dp(92)));
        TextView cancel=button(tr("Остановить поиск"),()->go("searchform"));if(mode.equals("Поиск"))body.addView(cancel);
        list=new ListView(this);list.setDivider(null);list.setCacheColorHint(Ui.colors.background);body.addView(list,new LinearLayout.LayoutParams(-1,-1));
        File listedFolder = mode.equals("folder") ? folder : null;
        String listedMode = mode;
        io.execute(()->{ArrayList<File> found=new ArrayList<>();String error=null;HashMap<File,String> names=new HashMap<>();
            try{
                if(listedFolder != null) {File[] f=listedFolder.listFiles();if(f==null)throw new IOException(tr("Нет доступа к этой папке"));for(File c:f)if(visible(c))found.add(c);}
                else if(listedMode.equals("favorites")){JSONArray a=new JSONArray(prefs.getString("favorites","[]"));for(int i=0;i<a.length();i++){File f=new File(a.getString(i));if(f.exists())found.add(f);}}
                else if(listedMode.equals("trash")){for(File root:storageRoots(this)){File[] entries=new File(root,TRASH).listFiles();if(entries!=null)for(File entry:entries){File item=new File(entry,"item"),meta=new File(entry,"meta.json");if(item.exists()&&meta.isFile()){try{JSONObject j=new JSONObject(read(meta));found.add(item);names.put(item,j.getString("name"));}catch(Exception ignored){}}}}}
                else {
                    String scanMode=listedMode;String q=query;Set<String> seen=new HashSet<>();
                    scanned=0;for(File root:(scanMode.equals("Поиск")&&searchRoot!=null?Arrays.asList(searchRoot):storageRoots(this)))walk(root,scanMode,q,found,seen,id);
                }
                sortFiles(found);
            }catch(Exception e){error=Ui.error(e);}
            final String message=error;
            runOnUiThread(()->{
                if(id!=generation||isFinishing()||isDestroyed())return;
                refreshingFiles=false;pullRefresh.finishRefresh();
                if (openingStartupFolder && message != null) {
                    go("home");
                    return;
                }
                if (listedFolder != null && message == null) {
                    prefs.edit().putString("last_folder", listedFolder.getPath()).apply();
                }
                scan.setVisibility(View.GONE);cancel.setVisibility(View.GONE);files.clear();files.addAll(found);trashNames.clear();trashNames.putAll(names);list.setAdapter(new FilesAdapter());list.setOnItemClickListener((p,v,pos,x)->{File f=files.get(pos);if(!selected.isEmpty()){toggle(f);return;}if(mode.equals("trash")){selected.add(f);updateActions();((BaseAdapter)list.getAdapter()).notifyDataSetChanged();}else if(f.isDirectory())openFolder(f);else open(f);});list.setOnItemLongClickListener((p,v,pos,x)->{toggle(files.get(pos));return true;});status.setText(message!=null?message:found.size()+tr(" объектов")+(mode.equals("Поиск")?" · "+query:"")+(found.isEmpty()?tr(" · здесь пока пусто"):""));});
        });
    }
    boolean visible(File f){return !f.getName().equals(TRASH)&&!f.getName().startsWith(".gl-part-")&&(prefs.getBoolean("hidden",false)||!f.getName().startsWith("."));}
    void walk(File dir,String kind,String q,ArrayList<File> out,Set<String> seen,int id)throws IOException {
        if(id!=generation||Thread.currentThread().isInterrupted())return;
        if(Files.isSymbolicLink(dir.toPath())||!seen.add(dir.getCanonicalPath()))return;
        File[] items=dir.listFiles();if(items==null)return;
        if(++scanned%100==0){int count=out.size();runOnUiThread(()->{if(id==generation&&status!=null)status.setText(tr("Проверено папок: ")+scanned+tr(" · найдено: ")+count);});}
        for(File f:items){if(id!=generation)return;if(!visible(f)||Files.isSymbolicLink(f.toPath()))continue;
            if(f.isDirectory()) {if(kind.equals("Поиск")&&(searchKind.equals("Все")||searchKind.equals("Папки"))&&searchExt.isEmpty()&&f.getName().toLowerCase(Locale.ROOT).contains(q.toLowerCase(Locale.ROOT)))out.add(f);if(dir.getName().equals("Android")&&(f.getName().equals("data")||f.getName().equals("obb")))continue;walk(f,kind,q,out,seen,id);}
            else if(matches(f,kind,q))out.add(f);
        }
    }
    boolean matches(File f,String kind,String q){String n=f.getName().toLowerCase(Locale.ROOT),mime=ShareProvider.mime(f);
        if(kind.equals("Поиск")){if(!n.contains(q.toLowerCase(Locale.ROOT)))return false;if(!searchExt.isEmpty()&&!n.endsWith("."+searchExt))return false;if(searchKind.equals("Папки"))return false;if(searchKind.equals("Фото"))return mime.startsWith("image/");if(searchKind.equals("Видео"))return mime.startsWith("video/");if(searchKind.equals("Аудио"))return mime.startsWith("audio/");if(searchKind.equals("Архивы"))return ArchiveActivity.supports(n);if(searchKind.equals("Документы"))return n.matches(".*\\.(pdf|txt|xml|json|docx|odt|epub|csv|md|rtf|xlsx|pptx)$");return true;}
        if(kind.equals("Фото"))return mime.startsWith("image/");if(kind.equals("Видео"))return mime.startsWith("video/");if(kind.equals("Аудио"))return mime.startsWith("audio/");
        if(kind.equals("APK-файлы"))return n.endsWith(".apk")||n.endsWith(".apkm")||n.endsWith(".xapk");
        if(kind.equals("Документы"))return n.matches(".*\\.(pdf|txt|md|doc|docx|xls|xlsx|csv|ppt|pptx|rtf|odt|epub|json|xml)$");
        if(kind.equals("Новые файлы"))return f.lastModified()>System.currentTimeMillis()-7L*24*60*60*1000;
        if(kind.equals("Архивы"))return ArchiveActivity.supports(n);
        if(kind.equals("Большие файлы"))return f.length()>=100L*1024*1024;return false;
    }
    void sortFiles(ArrayList<File> arr){final String order=sort;arr.sort((a,b)->{if(a.isDirectory()!=b.isDirectory())return a.isDirectory()?-1:1;int x=order.equals("size")?Long.compare(b.length(),a.length()):order.equals("date")?Long.compare(b.lastModified(),a.lastModified()):0;return x!=0?x:a.getName().compareToIgnoreCase(b.getName());});}
    void welcome(){TextView h=text(tr("Все файлы под рукой"),28,Ui.colors.text);h.setPadding(0,dp(38),0,dp(14));body.addView(h);TextView d=text(tr("Папки телефона и SD-карты, поиск, архивы и корзина.\n\nРазреши доступ к файлам в настройках Android. GL Files работает локально, без рекламы и регистрации."),16,Ui.colors.muted);d.setPadding(0,0,0,dp(24));body.addView(d);body.addView(button(tr("Предоставить доступ"),this::permission));}
    void home() {
        boolean light = Ui.colors.light;
        ScrollView scroll = new ScrollView(this);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        body.addView(scroll);
        homeRoots = storageRoots(this);
        Map<File, String> descriptions = new HashMap<>();
        if (Build.VERSION.SDK_INT >= 30) {
            android.os.storage.StorageManager storage = getSystemService(android.os.storage.StorageManager.class);
            for (android.os.storage.StorageVolume volume : storage.getStorageVolumes()) {
                if (volume.getDirectory() != null) descriptions.put(volume.getDirectory(), volume.getDescription(this));
            }
        }
        int[] tints = {0xff77bfef, 0xff69c5ac, 0xffae91e7, 0xffe8ac72};
        for (int i = 0; i < homeRoots.size(); i++) {
            File root = homeRoots.get(i);
            String description = descriptions.getOrDefault(root, tr("Внешний накопитель"));
            String lower = description.toLowerCase(Locale.ROOT);
            String icon = i == 0 ? "storage-phone" : lower.contains("usb") ? "storage-usb"
                    : lower.matches(".*\\bsd\\b.*") ? "storage-sd" : "storage-drive";
            String name = i == 0 ? tr("Память телефона") : description + " · " + root.getName();
            LinearLayout card = new LinearLayout(this);
            card.setOrientation(LinearLayout.VERTICAL);
            card.setPadding(dp(12), dp(8), dp(12), dp(10));
            Art.touch(card, Ui.colors.accent, Color.TRANSPARENT);
            LinearLayout heading = new LinearLayout(this);
            heading.setGravity(Gravity.CENTER_VERTICAL);
            heading.addView(new Art.Icon(this, icon, tints[i % tints.length]),
                    new LinearLayout.LayoutParams(dp(29), dp(29)));
            TextView label = text(name, 14, Ui.colors.text);
            label.setPadding(dp(8), 0, 0, 0);
            if (light) label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
            heading.addView(label, new LinearLayout.LayoutParams(0, -2, 1));
            card.addView(heading);
            long total = root.getTotalSpace(), free = root.getUsableSpace();
            card.addView(text(total > 0 ? size(total - free) + tr(" занято из ") + size(total)
                    : tr("Открыть накопитель"), 11, Ui.colors.muted));
            Art.StorageGauge gauge = new Art.StorageGauge(this, total, free);
            LinearLayout.LayoutParams gaugeParams = new LinearLayout.LayoutParams(-1, -2);
            gaugeParams.topMargin = dp(3);
            card.addView(gauge, gaugeParams);
            card.setOnClickListener(view -> openFolder(root));
            LinearLayout.LayoutParams cardParams = new LinearLayout.LayoutParams(-1, -2);
            cardParams.bottomMargin = dp(light ? 8 : 6);
            content.addView(card, cardParams);
        }

        boolean expanded = prefs.getBoolean("home_tools_expanded", false);
        Art.Icon chevron = Art.nav(this, expanded ? "chevron-up" : "chevron-down", () -> {
            if (!busy) toggleHomeTools();
        });
        LinearLayout.LayoutParams chevronParams = new LinearLayout.LayoutParams(dp(48), dp(48));
        chevronParams.gravity = Gravity.CENTER_HORIZONTAL;
        content.addView(chevron, chevronParams);
        LinearLayout tools = new LinearLayout(this);
        tools.setOrientation(LinearLayout.VERTICAL);
        tools.setVisibility(expanded ? View.VISIBLE : View.GONE);
        content.addView(tools);
        LinearLayout quick=UiKit.panel(this);quick.setPadding(dp(4),dp(4),dp(4),dp(4));
        quick.addView(UiKit.action(this,tr("Найти файл или папку"),"Поиск",()->{if(!busy)searchDialog();}),new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams separator=new LinearLayout.LayoutParams(-1,dp(.5f));separator.leftMargin=dp(46);separator.rightMargin=dp(12);quick.addView(UiKit.divider(this),separator);
        quick.addView(UiKit.action(this,tr("Анализ памяти"),"analysis",()->{if(!busy)startActivity(new Intent(this,AnalysisActivity.class));}),new LinearLayout.LayoutParams(-1,-2));
        LinearLayout.LayoutParams quickParams=new LinearLayout.LayoutParams(Math.min(dp(320),getResources().getDisplayMetrics().widthPixels-dp(24)),-2);quickParams.gravity=Gravity.CENTER_HORIZONTAL;quickParams.bottomMargin=dp(10);tools.addView(quick,quickParams);

        String[] labels = {"Загрузки", "Фото", "Видео", "Аудио", "Документы", "Архивы", "Облака",
                "Сеть / компьютер", "Доступ с ПК", "APK-файлы", "Новые файлы", "Большие файлы",
                "Избранное", "Корзина", "Приложения"};
        int gap = dp(light ? 8 : 6);
        for (int i = 0; i < labels.length; i += 3) {
            LinearLayout row = new LinearLayout(this);
            for (int j = i; j < Math.min(i + 3, labels.length); j++) {
                String label = labels[j];
                LinearLayout tile = new LinearLayout(this);
                tile.setGravity(Gravity.CENTER);
                tile.setOrientation(LinearLayout.VERTICAL);
                tile.setPadding(dp(4), dp(6), dp(4), dp(4));
                int tint = Art.categoryColor(label);
                Art.touch(tile, tint, Color.TRANSPARENT);
                Art.Icon icon = new Art.Icon(this, "place:" + label, tint);
                int iconSize = dp(32);
                tile.addView(icon, new LinearLayout.LayoutParams(iconSize, iconSize));
                TextView caption = text(tr(label), 11, light ? Ui.colors.text : Ui.colors.link);
                if (light) caption.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
                caption.setGravity(Gravity.CENTER);
                caption.setMaxLines(2);
                caption.setPadding(0, dp(4), 0, 0);
                tile.addView(caption, new LinearLayout.LayoutParams(-1, -2));tile.setMinimumHeight(dp(76));
                tile.setOnClickListener(view -> openHomeCategory(label));
                LinearLayout.LayoutParams tileParams = new LinearLayout.LayoutParams(0, -1, 1);
                tileParams.topMargin = gap;
                if (j % 3 < 2) tileParams.rightMargin = gap;
                row.addView(tile, tileParams);
            }
            tools.addView(row);
        }
    }

    private void toggleHomeTools() {
        prefs.edit().putBoolean("home_tools_expanded", !prefs.getBoolean("home_tools_expanded", false)).apply();
        if (mode.equals("home")) refresh();
    }

    private void openHomeCategory(String label) {
        switch (label) {
            case "Загрузки":
                openFolder(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS));
                break;
            case "Избранное": go("favorites"); break;
            case "Корзина": go("trash"); break;
            case "Приложения": startActivity(new Intent(this, AppsActivity.class)); break;
            case "Облака": startActivity(new Intent(this, NetworkActivity.class).putExtra("cloud", true)); break;
            case "Сеть / компьютер": startActivity(new Intent(this, NetworkActivity.class)); break;
            case "Доступ с ПК": startActivity(new Intent(this, ShareActivity.class)); break;
            default: go(label);
        }
    }

    private final class Page {
        final String section = mode, term = query, kind = searchKind, extension = searchExt;
        final File directory = folder, root = searchRoot;

        void open() {
            mode = section;
            folder = directory;
            query = term;
            searchKind = kind;
            searchExt = extension;
            searchRoot = root;
            refresh();
        }
    }

    void go(String section) {
        if (busy || mode.equals(section)) return;
        if (section.equals("home")) history.clear();
        else history.visit(new Page());
        mode = section;
        folder = null;
        refresh();
    }

    private void goForward() {
        if (!busy && history.canGoForward()) history.forward(new Page()).open();
    }

    void openFolder(File target) {
        if (busy || (mode.equals("folder") && target.equals(folder))) return;
        if (ProtectedFolders.restricted(target)) {
            File[] direct = target.listFiles();
            if (direct == null || direct.length == 0) {
                startActivity(new Intent(this, ProtectedActivity.class).putExtra("path", target.getPath()));
                return;
            }
        }
        history.visit(new Page());
        folder = target;
        mode = "folder";
        refresh();
    }
    void searchDialog(){go("searchform");}
    void searchForm(){
        title.setText(tr("Поиск файлов"));subtitle.setText(tr("Имя · тип · расположение"));
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);LinearLayout wrap=new LinearLayout(this);wrap.setOrientation(1);wrap.setPadding(0,dp(12),0,dp(16));scroll.addView(wrap);body.addView(scroll,new LinearLayout.LayoutParams(-1,-1));
        int width=Math.min(dp(480),getResources().getDisplayMetrics().widthPixels-dp(32));
        LinearLayout form=UiKit.panel(this);form.setPadding(dp(14),dp(14),dp(14),dp(14));LinearLayout.LayoutParams formParams=new LinearLayout.LayoutParams(width,-2);formParams.gravity=Gravity.CENTER_HORIZONTAL;wrap.addView(form,formParams);
        TextView nameLabel=text(tr("Название"),12,Ui.colors.muted);form.addView(nameLabel);
        EditText term=new EditText(this);UiKit.field(term);term.setText(query);term.setHint(tr("Имя или часть имени"));LinearLayout.LayoutParams fieldParams=new LinearLayout.LayoutParams(-1,-2);fieldParams.topMargin=dp(6);form.addView(term,fieldParams);
        TextView typeLabel=text(tr("Тип файла"),12,Ui.colors.muted);LinearLayout.LayoutParams labelParams=new LinearLayout.LayoutParams(-1,-2);labelParams.topMargin=dp(14);form.addView(typeLabel,labelParams);
        GlDialog.Choice type=new GlDialog.Choice(this);type.setTextSize(14);type.setMinimumHeight(dp(48));type.setPadding(dp(12),dp(10),dp(12),dp(10));String[] kinds={"Все","Папки","Фото","Видео","Аудио","Документы","Архивы"};type.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,Ui.labels(kinds)));type.setSelection(Arrays.asList(kinds).indexOf(searchKind));LinearLayout.LayoutParams typeParams=new LinearLayout.LayoutParams(-1,-2);typeParams.topMargin=dp(6);form.addView(type,typeParams);
        TextView extLabel=text(tr("Расширение (необязательно)"),12,Ui.colors.muted);LinearLayout.LayoutParams extLabelParams=new LinearLayout.LayoutParams(-1,-2);extLabelParams.topMargin=dp(14);form.addView(extLabel,extLabelParams);
        EditText ext=new EditText(this);UiKit.field(ext);ext.setHint("pdf");ext.setText(searchExt);LinearLayout.LayoutParams extParams=new LinearLayout.LayoutParams(-1,-2);extParams.topMargin=dp(6);form.addView(ext,extParams);
        TextView whereLabel=text(tr("Где искать"),12,Ui.colors.muted);LinearLayout.LayoutParams whereLabelParams=new LinearLayout.LayoutParams(-1,-2);whereLabelParams.topMargin=dp(14);form.addView(whereLabel,whereLabelParams);
        ArrayList<File> roots=storageRoots(this);ArrayList<String> places=new ArrayList<>();places.add(tr("Все доступные накопители"));for(File root:roots)places.add(root.getPath());
        GlDialog.Choice where=new GlDialog.Choice(this);where.setTextSize(14);where.setMinimumHeight(dp(48));where.setPadding(dp(12),dp(10),dp(12),dp(10));where.setAdapter(new ArrayAdapter<String>(this,android.R.layout.simple_spinner_dropdown_item,places));LinearLayout.LayoutParams whereParams=new LinearLayout.LayoutParams(-1,-2);whereParams.topMargin=dp(6);form.addView(where,whereParams);
        TextView find=button(tr("Найти файлы"),()->{
            query=term.getText().toString().trim();searchKind=kinds[type.getSelectedItemPosition()];searchExt=ext.getText().toString().trim().toLowerCase(Locale.ROOT).replaceFirst("^\\.","");searchRoot=where.getSelectedItemPosition()==0?null:roots.get(where.getSelectedItemPosition()-1);
            if(query.isEmpty()&&searchExt.isEmpty()&&searchKind.equals("Все")){term.setError(tr("Введи имя или выбери тип"));return;}go("Поиск");
        });find.setTextSize(14);find.setMinimumHeight(dp(48));find.setMinWidth(dp(140));LinearLayout.LayoutParams findParams=new LinearLayout.LayoutParams(-2,-2);findParams.gravity=Gravity.END;findParams.topMargin=dp(18);form.addView(find,findParams);
        TextView note=text(tr("Поиск включает вложенные папки. Скрытые файлы зависят от настройки в меню. Недоступные системные папки пропускаются."),12,Ui.colors.muted);note.setLineSpacing(dp(2),1);note.setPadding(dp(6),0,dp(6),0);LinearLayout.LayoutParams noteParams=new LinearLayout.LayoutParams(width,-2);noteParams.gravity=Gravity.CENTER_HORIZONTAL;noteParams.topMargin=dp(12);wrap.addView(note,noteParams);
    }
    private enum RowSize {
        COMPACT("compact", "Компактные", 2, 22, 13, 10, 44, 3),
        NORMAL("normal", "Обычные", 8, 28, 14, 11, 44, 5),
        LARGE("large", "Крупные", 12, 36, 17, 13, 52, 6);

        final String key, label;
        final int padding, icon, title, detail, actionsHeight, gap;

        RowSize(String key, String label, int padding, int icon, int title, int detail, int actionsHeight, int gap) {
            this.key = key;
            this.label = label;
            this.padding = padding;
            this.icon = icon;
            this.title = title;
            this.detail = detail;
            this.actionsHeight = actionsHeight;
            this.gap = gap;
        }

        static RowSize fromKey(String key) {
            for (RowSize size : values()) if (size.key.equals(key)) return size;
            return NORMAL;
        }
    }

    class FilesAdapter extends BaseAdapter {
        public int getCount() { return files.size(); }
        public Object getItem(int position) { return files.get(position); }
        public long getItemId(int position) { return position; }

        public View getView(int position, View old, ViewGroup parent) {
            File file = files.get(position);
            RowSize dimensions = rowSize;
            boolean checked = selected.contains(file);
            LinearLayout row = new LinearLayout(MainActivity.this);
            row.setGravity(Gravity.CENTER_VERTICAL);
            row.setPadding(dp(8), dp(dimensions.padding), dp(5), dp(dimensions.padding));
            row.setBackground(shape(checked ? Ui.colors.selected : Ui.colors.light ? Ui.colors.surface : Ui.colors.background, 10));
            View icon;
            if (checked) {
                icon = new Art.Icon(MainActivity.this, "check", Art.GREEN);
            } else {
                icon = Art.fileIcon(MainActivity.this, file.getName(), file.isDirectory());
            }
            row.addView(icon, new LinearLayout.LayoutParams(dp(dimensions.icon), dp(dimensions.icon)));

            LinearLayout info = new LinearLayout(MainActivity.this);
            info.setOrientation(1);
            info.setPadding(dp(10), 0, 0, 0);
            String name = mode.equals("trash") ? trashNames.get(file) : file.getName();
            TextView primary = text(name, dimensions.title, Ui.colors.text);
            primary.setMaxLines(2);
            info.addView(primary);
            String detail = (file.isDirectory() ? tr("Папка") : size(file.length())) + " · "
                    + new SimpleDateFormat("dd.MM.yyyy", Locale.ROOT).format(new Date(file.lastModified()));
            if (!mode.equals("folder") && !mode.equals("trash")) detail += "\n" + file.getParent();
            TextView secondary = text(detail, dimensions.detail, Ui.colors.muted);
            secondary.setMaxLines(2);
            info.addView(secondary);
            row.addView(info, new LinearLayout.LayoutParams(0, -2, 1));

            TextView more = button("⋮", () -> {
                if (selected.isEmpty()) selected.add(file);
                updateActions();
                notifyDataSetChanged();
                selectionMenu();
            });
            Art.buttonIcon(more, "more");
            more.setContentDescription(tr("Действия"));
            row.addView(more, new LinearLayout.LayoutParams(dp(44), dp(dimensions.actionsHeight)));
            LinearLayout wrap = new LinearLayout(MainActivity.this);
            // Keep ListView in charge of row taps/long presses. Child buttons still
            // receive their own touch clicks, but must not disable item callbacks.
            wrap.setDescendantFocusability(ViewGroup.FOCUS_BLOCK_DESCENDANTS);
            wrap.setPadding(0, 0, 0, dp(dimensions.gap));
            wrap.addView(row, new LinearLayout.LayoutParams(-1, -2));
            return wrap;
        }
    }
    String extension(File f){String n=f.getName();int i=n.lastIndexOf('.');return i>=0?n.substring(i+1).toUpperCase(Locale.ROOT).substring(0,Math.min(4,n.length()-i-1)):"FILE";}
    void toggle(File f){if(busy)return;if(!selected.remove(f))selected.add(f);((BaseAdapter)list.getAdapter()).notifyDataSetChanged();updateActions();}
    void updateActions(){
        if(actions==null)return;actions.removeAllViews();
        if(!selected.isEmpty()){
            LinearLayout row=UiKit.panel(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(6),dp(4),dp(6),dp(4));
            TextView count=button(tr("Выбрано: ")+selected.size()+" ×",()->{selected.clear();updateActions();if(list!=null&&list.getAdapter()!=null)((BaseAdapter)list.getAdapter()).notifyDataSetChanged();});UiKit.rowTouch(count);count.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);count.setMaxLines(2);count.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(count,new LinearLayout.LayoutParams(0,-2,1));
            TextView action=button(tr("Действия"),this::selectionMenu);action.setMinimumHeight(dp(44));action.setMinWidth(dp(96));action.setMaxWidth(dp(160));action.setMaxLines(2);LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(-2,-2);actionParams.leftMargin=dp(8);row.addView(action,actionParams);
            LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);rowParams.topMargin=dp(6);rowParams.bottomMargin=dp(6);actions.addView(row,rowParams);
        }
        if(!clipboard.isEmpty()){
            LinearLayout row=UiKit.panel(this);row.setOrientation(LinearLayout.HORIZONTAL);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(6),dp(4),dp(6),dp(4));
            TextView cancel=button(tr("Отмена"),()->{clipboard.clear();updateActions();});UiKit.rowTouch(cancel);cancel.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);row.addView(cancel,new LinearLayout.LayoutParams(0,-2,1));
            TextView paste=button((cutting?tr("Перенести"):tr("Вставить"))+" · "+clipboard.size(),this::paste);paste.setMinimumHeight(dp(44));paste.setMinWidth(dp(112));paste.setMaxWidth(dp(180));paste.setMaxLines(2);LinearLayout.LayoutParams pasteParams=new LinearLayout.LayoutParams(-2,-2);pasteParams.leftMargin=dp(8);row.addView(paste,pasteParams);
            LinearLayout.LayoutParams rowParams=new LinearLayout.LayoutParams(-1,-2);rowParams.topMargin=dp(6);rowParams.bottomMargin=dp(6);actions.addView(row,rowParams);
        }
    }
    void menu() {
        if (busy) return;
        String[] options = Ui.labels(new String[]{
                "Настройки", "На главную", "Поиск", "Обновить", "Сортировка", "Новая папка",
                "Выделить всё", prefs.getBoolean("hidden", false) ? "Скрыть скрытые файлы" : "Показать скрытые файлы",
                "О приложении", "Android/data и obb · Shizuku"
        });
        if(mode.equals("trash")){options=Arrays.copyOf(options,options.length+1);options[options.length-1]=tr("Очистить корзину");}
        new GlDialog.Builder(this).setAnchor(menuButton).setTitle(tr("Меню")).setItems(options, (dialog, which) -> {
            switch (which) {
                case 0: showSettings(); break;
                case 1: go("home"); break;
                case 2: searchDialog(); break;
                case 3: refresh(); break;
                case 4: sortDialog(); break;
                case 5: createFolder(); break;
                case 6:
                    if (list != null) {
                        selected.addAll(files);
                        updateActions();
                        if (list.getAdapter() != null) ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
                    }
                    break;
                case 7:
                    prefs.edit().putBoolean("hidden", !prefs.getBoolean("hidden", false)).apply();
                    refresh();
                    break;
                case 8: about(); break;
                case 9: shizukuFolders(); break;
                case 10: clearTrash(); break;
            }
        }).show();
    }

    void showSettings() {
        String theme = tr(Ui.colors.light ? "Светлая" : "Тёмная");
        String language = Ui.isEnglish() ? "English" : "Русский";
        String start = prefs.getString("startup_mode", "home");
        String startLabel = tr("На главную");
        if ("last".equals(start)) startLabel = tr("Последняя папка");
        if ("chosen".equals(start)) startLabel = prefs.getString("startup_folder", tr("Выбранная папка"));
        String[] options = {
                tr("Тема") + " · " + theme,
                tr("Язык") + " · " + language,
                tr("Стартовая папка") + " · " + startLabel,
                tr("Размер строк") + " · " + tr(rowSize.label),
                tr("Управление и уведомления")
        };
        new GlDialog.Builder(this).setTitle(tr("Настройки"))
                .setItems(options, (dialog, which) -> {
                    if (which < 2) chooseAppearance(which == 0);
                    else if (which == 2) chooseStartupMode();
                    else if (which == 3) chooseRowSize();
                    else showControls();
                })
                .setNegativeButton(tr("Закрыть"), null).show();
    }

    private void showControls() {
        LinearLayout controls = new LinearLayout(this);
        controls.setOrientation(LinearLayout.VERTICAL);
        Switch tools = new Switch(this);
        tools.setText(tr("Показывать разделы на главной"));
        tools.setTextColor(Ui.colors.text);
        tools.setChecked(prefs.getBoolean("home_tools_expanded", false));
        tools.setMinHeight(dp(48));tools.setTextSize(13);
        controls.addView(tools);
        tools.setOnCheckedChangeListener((view, checked) -> toggleHomeTools());

        Switch notifications = new Switch(this);
        notifications.setText(tr("Передачи в фоне и уведомления"));
        notifications.setTextColor(Ui.colors.text);
        notifications.setMinHeight(dp(48));notifications.setTextSize(13);
        notifications.setChecked(TransferService.enabled(this));
        controls.addView(notifications);
        notifications.setOnCheckedChangeListener((view, checked) -> {
            prefs.edit().putBoolean(TransferService.PREFERENCE, checked).apply();
            if (checked) TransferService.requestNotificationPermission(this, true);
        });
        controls.addView(button(tr("Настройки уведомлений Android"), () ->
                startActivity(new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                        .putExtra(Settings.EXTRA_APP_PACKAGE, getPackageName()))));
        new GlDialog.Builder(this).setTitle(tr("Управление и уведомления")).setView(controls)
                .setNegativeButton(tr("Назад"), (dialog, which) -> showSettings()).show();
    }

    private void chooseStartupMode() {
        String current = prefs.getString("startup_mode", "home");
        String[] keys = {"home", "last", "chosen"};
        String[] labels = Ui.labels(new String[]{"На главную", "Последняя папка", "Выбранная папка"});
        for (int i = 0; i < labels.length; i++) if (keys[i].equals(current)) labels[i] = "✓  " + labels[i];
        new GlDialog.Builder(this).setTitle(tr("Стартовая папка"))
                .setMessage(tr("Применяется при новом запуске. Если папка недоступна, откроется главная."))
                .setItems(labels, (dialog, which) -> {
                    if (which == 2) {
                        chooseStartupStorage();
                    } else {
                        prefs.edit().putString("startup_mode", keys[which]).apply();
                        showSettings();
                    }
                })
                .setNegativeButton(tr("Назад"), (dialog, which) -> showSettings()).show();
    }

    private void chooseStartupStorage() {
        if (!access()) {
            toast(tr("Сначала предоставь доступ к файлам"));
            showSettings();
            return;
        }
        ArrayList<File> roots = new ArrayList<>();
        ArrayList<String> labels = new ArrayList<>();
        for (File root : storageRoots(this)) {
            if (!root.isDirectory() || !root.canRead()) continue;
            roots.add(root);
            labels.add(root.getPath());
        }
        if (roots.isEmpty()) {
            toast(tr("Накопитель не найден"));
            chooseStartupMode();
            return;
        }
        new GlDialog.Builder(this).setTitle(tr("Накопители"))
                .setItems(labels.toArray(new String[0]), (dialog, which) -> {
                    File root = roots.get(which);
                    chooseStartupDirectory(root, root);
                })
                .setNegativeButton(tr("Назад"), (dialog, which) -> chooseStartupMode()).show();
    }

    private void chooseStartupDirectory(File root, File directory) {
        GlDialog loading = new GlDialog.Builder(this).setTitle(tr("Загрузка…")).create();
        loading.setOnCancelListener(dialog -> chooseStartupStorage());
        loading.show();
        io.execute(() -> {
            File[] children;
            try {
                children = directory.listFiles(file -> file.isDirectory() && visible(file)
                        && !Files.isSymbolicLink(file.toPath()) && !ProtectedFolders.restricted(file));
            } catch (SecurityException e) {
                children = null;
            }
            File[] folders = children;
            if (folders != null) Arrays.sort(folders, Comparator.comparing(File::getName, String.CASE_INSENSITIVE_ORDER));
            runOnUiThread(() -> {
                if (isFinishing() || isDestroyed() || !loading.isShowing()) return;
                loading.dismiss();
                if (folders == null) {
                    toast(tr("Нет доступа к этой папке"));
                    chooseStartupStorage();
                    return;
                }
                String[] names = new String[folders.length];
                for (int i = 0; i < names.length; i++) names[i] = folders[i].getName();
                new GlDialog.Builder(this).setTitle(directory.getPath())
                        .setItems(names, (dialog, which) -> chooseStartupDirectory(root, folders[which]))
                        .setPositiveButton(tr("Выбрать эту папку"), (dialog, which) -> {
                            File chosen = mountedFolder(directory.getPath());
                            if (chosen == null) {
                                toast(tr("Нет доступа к этой папке"));
                                chooseStartupStorage();
                                return;
                            }
                            prefs.edit().putString("startup_mode", "chosen")
                                    .putString("startup_folder", chosen.getPath()).apply();
                            showSettings();
                        })
                        .setNegativeButton(tr("Назад"), (dialog, which) -> {
                            if (directory.equals(root)) chooseStartupStorage();
                            else chooseStartupDirectory(root, directory.getParentFile());
                        }).show();
            });
        });
    }

    private void chooseRowSize() {
        RowSize[] sizes = RowSize.values();
        String[] labels = new String[sizes.length];
        for (int i = 0; i < labels.length; i++) {
            labels[i] = (sizes[i] == rowSize ? "✓  " : "") + tr(sizes[i].label);
        }
        new GlDialog.Builder(this).setTitle(tr("Размер строк"))
                .setItems(labels, (dialog, which) -> {
                    rowSize = sizes[which];
                    prefs.edit().putString("row_size", rowSize.key).apply();
                    if (list != null && list.getAdapter() instanceof FilesAdapter) {
                        ((FilesAdapter) list.getAdapter()).notifyDataSetChanged();
                    }
                    showSettings();
                })
                .setNegativeButton(tr("Назад"), (dialog, which) -> showSettings()).show();
    }

    void chooseAppearance(boolean theme) {
        String key = theme ? "light_theme" : "english_ui";
        boolean current = prefs.getBoolean(key, false);
        String first = theme ? tr("Тёмная") : "Русский";
        String second = theme ? tr("Светлая") : "English";
        new GlDialog.Builder(this).setTitle(tr(theme ? "Тема" : "Язык"))
                .setItems(new String[]{(current ? "" : "✓  ") + first, (current ? "✓  " : "") + second},
                        (dialog, which) -> {
                            boolean chosen = which == 1;
                            if (chosen == current) {
                                showSettings();
                                return;
                            }
                            prefs.edit().putBoolean(key, chosen).apply();
                            Ui.readSettings(this);
                            reopenSettings = true;
                            recreate();
                        })
                .setNegativeButton(tr("Назад"), (dialog, which) -> showSettings()).show();
    }

    void shizukuFolders(){ArrayList<String> paths=new ArrayList<>();for(File root:storageRoots(this))for(String part:new String[]{"data","obb"}){String path=new File(root,"Android/"+part).getPath();if(RestrictedPaths.allowed(path))paths.add(path);}if(paths.isEmpty()){toast(tr("Накопитель не найден"));return;}new GlDialog.Builder(this).setTitle(tr("Открыть через Shizuku")).setItems(paths.toArray(new String[0]),(d,w)->startActivity(new Intent(this,ShizukuActivity.class).putExtra("path",paths.get(w)))).show();}
    void sortDialog(){new GlDialog.Builder(this).setTitle(tr("Сортировка")).setItems(new String[]{tr("По имени"),tr("Сначала новые"),tr("Сначала большие")},(d,w)->{sort=new String[]{"name","date","size"}[w];prefs.edit().putString("sort",sort).apply();refresh();}).show();}
    interface InputAction{void run(String text)throws Exception;}
    void input(String title,String hint,InputAction action){input(title,hint,"",action);}
    void input(String title,String hint,String initial,InputAction action){EditText field=new EditText(this);field.setSingleLine(true);field.setHint(hint);field.setTextColor(Ui.colors.text);field.setText(initial);field.setSelection(initial.length());UiKit.field(field);AlertDialog dialog=new GlDialog.Builder(this).setTitle(title).setView(field).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Готово"),null).create();dialog.setOnShowListener(v->dialog.getButton(-1).setOnClickListener(b->{try{action.run(field.getText().toString());dialog.dismiss();}catch(Exception e){field.setError(Ui.error(e));}}));dialog.show();}
    void createFolder(){if(!mode.equals("folder")){toast(tr("Сначала открой папку назначения"));return;}File parent=folder;input(tr("Новая папка"),tr("Имя папки"),n->{FileOps.validName(n);if(!new File(parent,n).mkdir())throw new IOException(tr("Не удалось создать: имя занято или нет доступа"));refresh();});}
    void selectionMenu(){if(selected.isEmpty())return;
        if(mode.equals("trash")){new GlDialog.Builder(this).setItems(new String[]{tr("Восстановить"),tr("Удалить навсегда"),tr("Свойства")},(d,w)->{if(w==0)restore();if(w==1)permanent();if(w==2)properties();}).show();return;}
        String[] options={tr("Копировать"),tr("Переместить"),tr("В корзину"),tr("Переименовать"),tr("Создать архив"),tr("Открыть / распаковать архив"),tr("Открыть с помощью"),tr("Поделиться"),tr("В избранное / убрать"),tr("Свойства")};
        new GlDialog.Builder(this).setItems(options,(d,w)->{switch(w){case 0:case 1:clipboard.clear();clipboard.addAll(normalizedSelection());if(w==0)ProtectedTransfer.copyLocal(clipboard);else ProtectedTransfer.copySources(Collections.emptyList());cutting=w==1;selected.clear();updateActions();((BaseAdapter)list.getAdapter()).notifyDataSetChanged();toast(tr("Открой папку назначения и нажми «")+(cutting?tr("Перенести"):tr("Вставить"))+"»");break;case 2:trash();break;case 3:rename();break;case 4:zip();break;case 5:unzip();break;case 6:if(oneFile())openWith(selected.iterator().next());break;case 7:share();break;case 8:favorite();break;case 9:properties();break;}}).show();
    }
    ArrayList<File> normalizedSelection(){ArrayList<File> out=new ArrayList<>();for(File f:selected){boolean nested=false;for(File p:selected){if(!f.equals(p)&&p.isDirectory())try{if(FileOps.inside(f,p)){nested=true;break;}}catch(Exception ignored){}}if(!nested)out.add(f);}return out;}
    boolean oneFile(){if(selected.size()!=1||selected.iterator().next().isDirectory()){toast(tr("Выбери один файл"));return false;}return true;}
    interface Work{String run()throws Exception;}
    void work(String label,Work task){if(busy)return;busy=true;ProgressDialog dialog=new ProgressDialog(this);dialog.setTitle(label);dialog.setMessage(tr("Обработка файлов…"));dialog.setIndeterminate(true);dialog.setCancelable(false);dialog.show();io.execute(()->{String message;try{message=task.run();}catch(Exception e){message=tr("Ошибка: ")+Ui.error(e);}String result=message;runOnUiThread(()->{busy=false;if(isFinishing()||isDestroyed())return;dialog.dismiss();refresh();new GlDialog.Builder(this).setMessage(result).setPositiveButton(tr("Понятно"),null).show();});});}
    void paste() {
        if (busy || clipboard.isEmpty()) return;
        if (!mode.equals("folder")) {
            toast(tr("Открой папку назначения"));
            return;
        }
        busy = true;
        File destination = folder;
        ArrayList<File> sources = new ArrayList<>(clipboard);
        boolean move = cutting;
        String action = tr(move ? "Перемещение" : "Копирование");
        String measuring = tr("Считаем размеры файлов…");
        TransferProgressView view = new TransferProgressView(this);
        view.update(-1, measuring, "", sources.get(0).getAbsolutePath());
        GlDialog dialog = new GlDialog.Builder(this).setTitle(action).setView(view)
                .setCancelable(false).setCentered().setPositiveButton(tr("Понятно"), null)
                .setNeutralButton(tr("Свернуть"), null).show();
        transferDialog = dialog;
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setVisibility(View.GONE);
        dialog.setOnDismissListener(ignored -> transferDialog = null);
        dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setOnClickListener(v -> moveTaskToBack(true));

        TransferService.submit(this, io, action, sources.get(0).getName(), progress -> {
            TransferStatus status = new TransferStatus(view, sources.size(), progress);
            long[] sizes = new long[sources.size()];
            for (int i = 0; i < sources.size(); i++) {
                File source = sources.get(i);
                status.path = source;
                status.phase = measuring;
                status.publish(false);
                long[] stats = new long[3];
                try {
                    measure(source, stats);
                    sizes[i] = stats[0];
                    status.totalBytes += sizes[i];
                } catch (IOException | SecurityException e) {
                    // A rename may succeed even when its contents cannot be read for sizing.
                    status.sizeKnown = false;
                }
            }

            ArrayList<File> completed = new ArrayList<>();
            ArrayList<String> errors = new ArrayList<>();
            for (int i = 0; i < sources.size(); i++) {
                File source = sources.get(i);
                status.index = i + 1;
                status.phase = action;
                status.path = source;
                status.itemSize = sizes[i];
                status.itemWritten = 0;
                status.publish(i == 0);
                try {
                    File target = new File(destination, source.getName());
                    if (move) FileOps.moveWithProgress(source, target, status);
                    else FileOps.copyWithProgress(source, target, status);
                    completed.add(source);
                    status.completedBytes += sizes[i];
                    status.completedItems++;
                } catch (Exception e) {
                    errors.add(source.getAbsolutePath() + "\n" + Ui.error(e));
                }
            }
            status.itemWritten = 0;
            int percent = errors.isEmpty() ? 100 : status.percent();
            String result = report(completed.size(), errors);
            runOnUiThread(() -> {
                busy = false;
                clipboard.removeAll(completed);
                if (isFinishing() || isDestroyed()) return;
                refresh();
                view.update(percent, "", "", result);
                dialog.getButton(DialogInterface.BUTTON_POSITIVE).setVisibility(View.VISIBLE);
                dialog.getButton(DialogInterface.BUTTON_NEUTRAL).setVisibility(View.GONE);
                dialog.setCancelable(true);
            });
            return errors.isEmpty() ? null : result;
        });
    }

    private final class TransferStatus implements FileOps.TransferProgress {
        private final TransferProgressView view;
        private final int count;
        private final TransferService.Progress progress;
        private long lastUpdate = -100;
        private long totalBytes, completedBytes, itemWritten, itemSize;
        private int index, completedItems;
        private boolean sizeKnown = true;
        private String phase;
        private File path;

        TransferStatus(TransferProgressView view, int count, TransferService.Progress progress) {
            this.view = view;
            this.count = count;
            this.progress = progress;
        }

        @Override public void current(File file) {
            path = file;
            publish(false);
        }

        @Override public void written(long bytes) {
            itemWritten += bytes;
            publish(false);
        }

        @Override public void removing(File source) {
            path = source;
            phase = tr("Удаляем исходные файлы…");
            publish(true);
        }

        private long transferred() {
            return completedBytes + Math.min(itemSize, itemWritten);
        }

        private int percent() {
            if (index == 0) return -1;
            double fraction = sizeKnown && totalBytes > 0
                    ? (double) transferred() / totalBytes
                    : (double) completedItems / count;
            return Math.min(99, (int) (fraction * 100));
        }

        private void publish(boolean immediate) {
            long now = SystemClock.elapsedRealtime();
            if (!immediate && now - lastUpdate < 100) return;
            lastUpdate = now;
            int percent = percent();
            String status = phase;
            String currentPath = path.getAbsolutePath();
            String detail = "";
            if (index > 0) {
                detail = String.format(Ui.locale(), tr("Объект %1$d из %2$d"), index, count);
                if (sizeKnown && totalBytes > 0) detail += " · " + size(transferred()) + " / " + size(totalBytes);
            }
            String summary = detail;
            progress.update(percent, path.getName() + (summary.isEmpty() ? "" : " · " + summary));
            runOnUiThread(() -> {
                if (!isFinishing() && !isDestroyed()) view.update(percent, status, summary, currentPath);
            });
        }
    }
    String report(int count,List<String> errors){return tr("Выполнено: ")+count+(errors.isEmpty()?"":tr("\nНе выполнено: ")+errors.size()+"\n"+String.join("\n",errors.subList(0,Math.min(6,errors.size()))));}
    void rename(){if(selected.size()!=1){toast(tr("Выбери один объект"));return;}File src=selected.iterator().next();input(tr("Переименовать"),tr("Имя"),src.getName(),n->{FileOps.validName(n);if(n.equals(src.getName()))return;File dest=new File(src.getParentFile(),n);if(dest.exists())throw new IOException(tr("Имя уже занято"));Files.move(src.toPath(),dest.toPath());refresh();});}
    File volumeFor(File f)throws IOException{File best=null;for(File r:storageRoots(this))if(FileOps.inside(f,r)&&(best==null||r.getPath().length()>best.getPath().length()))best=r;if(best==null)throw new IOException(tr("Неизвестный накопитель"));if(f.getCanonicalFile().equals(best.getCanonicalFile()))throw new IOException(tr("Нельзя менять корень накопителя"));return best;}
    String read(File f)throws IOException {try(InputStream in=new FileInputStream(f);ByteArrayOutputStream out=new ByteArrayOutputStream()){FileOps.transfer(in,out,1024*1024);return out.toString("UTF-8");}}
    void trash(){ArrayList<File> sources=normalizedSelection();new GlDialog.Builder(this).setTitle(tr("В корзину: ")+sources.size()+"?").setMessage(tr("Файлы останутся на своём накопителе. Их можно восстановить в разделе «Корзина».")).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("В корзину"),(d,w)->work(tr("Перенос в корзину"),()->{int ok=0;ArrayList<String> errors=new ArrayList<>();for(File f:sources){File entry=null;try{File root=volumeFor(f);File bin=new File(root,TRASH);if(FileOps.inside(f,bin))throw new IOException(tr("Уже в корзине"));entry=new File(bin,UUID.randomUUID().toString());if(!entry.mkdirs())throw new IOException(tr("Нет доступа к корзине"));JSONObject j=new JSONObject();j.put("path",f.getCanonicalPath());j.put("name",f.getName());try(Writer out=new OutputStreamWriter(new FileOutputStream(new File(entry,"meta.json")),"UTF-8")){out.write(j.toString());}Files.move(f.toPath(),new File(entry,"item").toPath());ok++;}catch(Exception e){if(entry!=null&&!new File(entry,"item").exists())try{FileOps.deleteTree(entry);}catch(Exception ignored){}errors.add(f.getName()+": "+Ui.error(e));}}return report(ok,errors);})).show();}
    void restore(){ArrayList<File> sources=new ArrayList<>(selected);work(tr("Восстановление"),()->{int ok=0;ArrayList<String> errors=new ArrayList<>();for(File f:sources)try{File entry=f.getParentFile();JSONObject j=new JSONObject(read(new File(entry,"meta.json")));File original=new File(j.getString("path"));File volume=volumeFor(original);File bin=entry.getParentFile();if(!bin.getCanonicalFile().equals(new File(volume,TRASH).getCanonicalFile())||FileOps.inside(original,bin))throw new IOException(tr("Некорректный путь восстановления"));if(original.exists())throw new IOException(tr("В исходной папке уже есть объект с таким именем"));if(!original.getParentFile().isDirectory())throw new IOException(tr("Исходная папка отсутствует"));Files.move(f.toPath(),original.toPath());ok++;FileOps.deleteTree(entry);}catch(Exception e){errors.add(Ui.error(e));}return report(ok,errors);});}
    void clearTrash(){
        if(busy)return;busy=true;ArrayList<File> roots=storageRoots(this);
        ProgressDialog progress=new ProgressDialog(this);progress.setMessage(tr("Проверяем корзину…"));progress.setCancelable(false);progress.show();
        io.execute(()->{TrashOps.Snapshot contents=TrashOps.scan(roots);runOnUiThread(()->{
            busy=false;progress.dismiss();if(isFinishing()||isDestroyed())return;
            if(contents.entries.isEmpty()){new GlDialog.Builder(this).setMessage(contents.errors.isEmpty()?tr("Корзина уже пуста"):String.join("\n",contents.errors)).setPositiveButton(tr("Понятно"),null).show();return;}
            new GlDialog.Builder(this).setTitle(tr("Очистить корзину?"))
                .setMessage(tr("Удалить навсегда объектов: ")+contents.entries.size()+tr("\nБудут очищены корзины на доступных накопителях. Восстановить удалённое будет нельзя.")+(contents.errors.isEmpty()?"":tr("\nНекоторые корзины недоступны: ")+contents.errors.size()))
                .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Очистить"),(d,w)->work(tr("Очистка корзины"),()->{TrashOps.Result result=TrashOps.clear(contents);return report(result.deleted,result.errors);})).show();
        });});
    }
    void permanent(){ArrayList<File> sources=new ArrayList<>(selected);new GlDialog.Builder(this).setTitle(tr("Удалить навсегда?")).setMessage(tr("Восстановить выбранные объекты после удаления будет нельзя.")).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Удалить"),(d,w)->work(tr("Удаление"),()->{int ok=0;ArrayList<String> errors=new ArrayList<>();for(File f:sources)try{FileOps.deleteTree(f);ok++;FileOps.deleteTree(f.getParentFile());}catch(Exception e){errors.add(Ui.error(e));}return report(ok,errors);})).show();}
    void zip(){ArrayList<String> paths=new ArrayList<>();for(File f:normalizedSelection())paths.add(f.getPath());File parent=mode.equals("folder")?folder:Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS);startActivity(new Intent(this,ArchiveActivity.class).putStringArrayListExtra("sources",paths).putExtra("parent",parent.getPath()));}
    void unzip(){if(!oneFile())return;File f=selected.iterator().next();if(!ArchiveEngine.supports(f)){toast(tr("Выбери ZIP, 7z, RAR, TAR, GZ, BZ2 или XZ"));return;}archive(f);}
    void archive(File f){startActivity(new Intent(this,ArchiveActivity.class).putExtra("path",f.getPath()));}
    void favorite(){try{JSONArray old=new JSONArray(prefs.getString("favorites","[]"));LinkedHashSet<String> paths=new LinkedHashSet<>();for(int i=0;i<old.length();i++)paths.add(old.getString(i));for(File f:selected)if(!paths.remove(f.getPath()))paths.add(f.getPath());prefs.edit().putString("favorites",new JSONArray(paths).toString()).apply();toast(tr("Избранное обновлено"));refresh();}catch(Exception e){toast(Ui.error(e));}}
    void properties(){ArrayList<File> targets=new ArrayList<>(selected);work(tr("Свойства"),()->{long[] stats={0,0,0};for(File f:targets)measure(f,stats);String names=targets.size()==1?(mode.equals("trash")?trashNames.get(targets.get(0)):targets.get(0).getName()):targets.size()+tr(" объектов");return names+tr("\nРазмер файлов: ")+size(stats[0])+tr("\nФайлов: ")+stats[1]+tr("\nПапок: ")+stats[2]+(targets.size()==1?tr("\nПуть: ")+targets.get(0).getPath():"");});}
    void measure(File f,long[] a)throws IOException{if(Files.isSymbolicLink(f.toPath()))return;if(f.isDirectory()){a[2]++;File[] children=f.listFiles();if(children==null)throw new IOException(tr("Нет доступа: ")+f.getPath());for(File c:children)measure(c,a);}else{a[0]+=f.length();a[1]++;}}
    Uri uri(File file) {
        return ShareProvider.uriFor(this, file);
    }

    void open(File file) {
        String name = file.getName();
        if (ShareProvider.isApk(name)) {
            installApk(uri(file));
            return;
        }
        if (ArchiveActivity.supports(name)||(!ReaderActivity.supports(name)&&ArchiveEngine.supports(file))) {
            archive(file);
            return;
        }
        if (ReaderActivity.supports(name)) {
            Intent reader = new Intent(this, ReaderActivity.class)
                    .setDataAndType(uri(file), ShareProvider.mime(file)).putExtra("name", name);
            if (GalleryStore.image(file)) {
                try {
                    reader.putExtra("gallery_path", GalleryStore.save(this, files, file));
                } catch (Exception ignored) {}
            }
            startActivity(reader);
            return;
        }
        openWith(file);
    }

    void openWith(File file) {
        ExternalOpen.show(this, uri(file), ShareProvider.mime(file), file.getName());
    }
    void share(){ArrayList<Uri> uris=new ArrayList<>();for(File f:selected){if(f.isDirectory()){toast(tr("Для отправки папки сначала создай ZIP"));return;}uris.add(uri(f));}if(uris.isEmpty())return;Intent i=new Intent(uris.size()==1?Intent.ACTION_SEND:Intent.ACTION_SEND_MULTIPLE).setType("*/*").addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);if(uris.size()==1)i.putExtra(Intent.EXTRA_STREAM,uris.get(0));else i.putParcelableArrayListExtra(Intent.EXTRA_STREAM,uris);ClipData clip=ClipData.newRawUri("GL Files",uris.get(0));for(int x=1;x<uris.size();x++)clip.addItem(new ClipData.Item(uris.get(x)));i.setClipData(clip);startActivity(Intent.createChooser(i,tr("Поделиться")));}
    void apps(){go("home");startActivity(new Intent(this,AppsActivity.class));}
    void about(){new GlDialog.Builder(this).setTitle("GL Files · F034").setMessage(tr("GANS + LEON\nФайлы · читалка · архиватор · облака · сеть\n\nВстроенное чтение PDF, текста, изображений; DOCX и XLSX с оформлением, таблицами, изображениями и основными диаграммами; текст ODT/EPUB. Архивы ZIP/7z и распаковка поддерживаемых RAR/TAR/GZ/BZ2/XZ.\n\nSMB2/3, FTP/FTPS, WebDAV; облачные файлы через Android. Доступ с компьютера — временный HTTP-сервер только для чтения выбранной папки. Пароли сохраняются по желанию с Android Keystore.\n\nКорзина .GLFilesTrash занимает место до окончательного удаления. Android ограничивает чужие приватные папки.\n\nНет рекламы и аналитики. Лицензии библиотек и исходники включены в комплект.")).setNeutralButton(tr("Лицензии"),(d,w)->showLicenses()).setPositiveButton(tr("Закрыть"),null).show();}
    void showLicenses(){try{File f=new File(getCacheDir(),"GL_Files_Licenses.txt");try(InputStream in=getAssets().open("licenses/ALL_LICENSES.txt");OutputStream out=new FileOutputStream(f)){FileOps.transfer(in,out,Long.MAX_VALUE);}startActivity(new Intent(this,ReaderActivity.class).setDataAndType(Uri.fromFile(f),"text/plain").putExtra("name","GL_Files_Licenses.txt"));}catch(Exception e){toast(Ui.error(e));}}
    @Override public void onBackPressed() {
        if (busy) {
            if (transferDialog != null) moveTaskToBack(true);
            else toast(tr("Дождись завершения операции"));
            return;
        }
        if (!selected.isEmpty()) {
            selected.clear();
            updateActions();
            if (list != null && list.getAdapter() != null) ((BaseAdapter) list.getAdapter()).notifyDataSetChanged();
            return;
        }
        if (history.canGoBack()) {
            history.back(new Page()).open();
            return;
        }
        if (mode.equals("folder") && folder != null) {
            try {
                File root = volumeFor(folder);
                if (!folder.equals(root) && folder.getParentFile() != null) {
                    File parent = folder.getParentFile();
                    history.retreat(new Page());
                    folder = parent;
                    refresh();
                    return;
                }
            } catch (IOException ignored) {}
        }
        if (!mode.equals("home")) go("home");
        else super.onBackPressed();
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    static String size(long n){if(n<1024)return n+tr(" Б");String[] units={tr("КБ"),tr("МБ"),tr("ГБ"),tr("ТБ")};double v=n;int i=-1;do{v/=1024;i++;}while(v>=1024&&i<3);return String.format(Ui.locale(),"%.1f %s",v,units[i]);}
}
