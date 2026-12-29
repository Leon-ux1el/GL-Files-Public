package com.gl.files;
import static com.gl.files.Ui.tr;
import android.app.*;import android.content.*;import android.database.Cursor;import android.graphics.*;import android.graphics.pdf.PdfRenderer;import android.media.MediaPlayer;import android.net.Uri;import android.os.*;import android.provider.OpenableColumns;import android.text.*;import android.text.style.BackgroundColorSpan;import android.view.*;import android.widget.*;import android.webkit.MimeTypeMap;import org.xmlpull.v1.*;
import java.io.*;import java.util.*;import java.util.concurrent.*;import java.util.zip.*;

public class ReaderActivity extends ThemedActivity {
 LinearLayout root,body,tools,bar;android.webkit.WebView officeView;boolean photoChrome=false;TextView heading,info,content;ScrollView scroll;Uri uri;String name="",raw="",encoding="Авто";byte[] bytes;int font=16,index=0,page=0;ExecutorService io=Executors.newSingleThreadExecutor();PdfRenderer pdf;ParcelFileDescriptor descriptor;File local;Bitmap current;volatile boolean closed=false;boolean rendering=false;AudioPlayerView audioPlayer;VideoView video;boolean resumed;int restoredAudioPosition;boolean restoredAudioPlaying=true;
 private TextDocument textDocument;
 private String textNote = "", lastQuery = "";
 private int textPage, restoredTextOffset, textGeneration, findGeneration;
 private int hitStart = -1, hitEnd = -1;
 private Future<?> textTask, findTask;
 private TextView previousText, nextText, textCounter;
 private Art.Icon menuButton;
 ArrayList<File> photos=new ArrayList<>();String galleryPath;int photoIndex=0;boolean photoMode=false,photoLoading=false;int photoGeneration=0;ZoomImage photoView;
 int dp(int n){return (int)(getResources().getDisplayMetrics().density*n+.5f);}
 TextView label(String s,int sz,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(sz);t.setGravity(Gravity.CENTER_VERTICAL);return t;}
 TextView btn(String s,Runnable r){TextView t=UiKit.button(this,s,r);UiKit.rowTouch(t);t.setMinimumHeight(dp(44));t.setTextSize(13);if(s.equals("‹")||s.equals("›")){Art.buttonIcon(t,s.equals("‹")?"back":"forward");t.setContentDescription(tr(s.equals("‹")?"Назад":"Вперёд"));}return t;}

 public static boolean supports(String name){String n=name.toLowerCase(Locale.ROOT);return n.matches(".*\\.(pdf|txt|xml|json|csv|tsv|md|log|ini|cfg|conf|yaml|yml|html|htm|css|js|ts|java|kt|py|c|cpp|h|sh|bat|sql|properties|svg|srt|ass|vtt|docx|xlsx|odt|epub|zip|jpg|jpeg|png|webp|gif|bmp|heic|heif|avif|mp3|wav|ogg|m4a|flac|mp4|mkv|webm|3gp)$");}
 @Override public void onCreate(Bundle b){super.onCreate(b);uri=getIntent().getData();if(uri!=null&&"file".equals(uri.getScheme())){File f=new File(uri.getPath());if(f.getParentFile().equals(getCacheDir()))local=f;}name=getIntent().getStringExtra("name");if(name==null)name=tr("Документ");if(uri==null){finish();return;}galleryPath=b==null?getIntent().getStringExtra("gallery_path"):b.getString("gallery_path");if(b!=null&&b.containsKey("photo_uri")){uri=Uri.parse(b.getString("photo_uri"));name=b.getString("photo_name",name);}final int restoredPhoto=b==null?-1:b.getInt("photo_index",-1);
  if(b!=null){photoChrome=b.getBoolean("photo_chrome",false);restoredAudioPosition=b.getInt("audio_position",0);restoredAudioPlaying=b.getBoolean("audio_playing",false);}
  root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(12),dp(8),dp(12),0);root.setBackgroundColor(Ui.colors.background);setContentView(root);bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setMinimumHeight(dp(48));bar.setBackground(UiKit.panel(this).getBackground());bar.addView(Art.nav(this,"back",this::finish),new LinearLayout.LayoutParams(dp(44),dp(44)));heading=label(name,16,Ui.colors.text);heading.setTypeface(null,Typeface.BOLD);heading.setMaxLines(1);heading.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);heading.setContentDescription(name);heading.setPadding(dp(6),0,0,0);bar.addView(heading,new LinearLayout.LayoutParams(0,-2,1));bar.addView(Art.nav(this,"home",()->Art.openHome(this)),new LinearLayout.LayoutParams(dp(44),dp(44)));menuButton=Art.nav(this,"menu",this::menu);bar.addView(menuButton,new LinearLayout.LayoutParams(dp(44),dp(44)));root.addView(bar);info=label(tr("Открываем документ…"),11,Ui.colors.muted);info.setMaxLines(2);info.setEllipsize(android.text.TextUtils.TruncateAt.END);info.setPadding(dp(6),dp(6),dp(6),dp(6));root.addView(info);body=new LinearLayout(this);body.setOrientation(1);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));tools=new LinearLayout(this);tools.setGravity(Gravity.CENTER);tools.setPadding(dp(4),dp(4),dp(4),dp(4));tools.setBackground(UiKit.panel(this).getBackground());LinearLayout.LayoutParams toolsParams=new LinearLayout.LayoutParams(-1,-2);toolsParams.topMargin=dp(6);toolsParams.bottomMargin=dp(8);root.addView(tools,toolsParams);tools.setVisibility(View.GONE);body.addView(new Art.Scan(this,false),new LinearLayout.LayoutParams(-1,dp(140)));
  if(b!=null){restoredTextOffset=b.getInt("text_offset",0);font=Math.max(10,Math.min(36,b.getInt("text_font",16)));encoding=b.getString("text_encoding","Авто");}
  if(b!=null)page=b.getInt("page",0);else page=getPreferences(0).getInt(uri.toString(),0);
  io.execute(()->{try{String ext=extension();if(ext.equals("pdf")){local=localFile();descriptor=ParcelFileDescriptor.open(local,ParcelFileDescriptor.MODE_READ_ONLY);pdf=new PdfRenderer(descriptor);if(pdf.getPageCount()==0)throw new IOException(tr("В PDF нет страниц"));page=Math.max(0,Math.min(page,pdf.getPageCount()-1));runOnUiThread(()->{if(closed)return;body.removeAllViews();pdfTools();render();});}
   else if(ext.equals("docx")||ext.equals("xlsx")){
    byte[] document;try(InputStream input=getContentResolver().openInputStream(uri)){document=OfficeXml.read(input,24*1024*1024);}
    String html=ext.equals("docx")?WordHtml.read(document).html:BookHtml.read(document);
    try(InputStream input=getAssets().open("office-fonts/office-fonts.css")){html=html.replace("<style>","<style>"+new String(OfficeXml.read(input,3*1024*1024),java.nio.charset.StandardCharsets.UTF_8));}
    String ready=html;runOnUiThread(()->showOffice(ready,ext));
   }
   else if(ext.matches("jpg|jpeg|png|webp|gif|bmp|heic|heif|avif")){photoMode=true;initPhotos(restoredPhoto);runOnUiThread(()->{if(!closed)loadPhoto(photoIndex);});}
   else if(ext.matches("mp3|wav|ogg|m4a|flac|mp4|mkv|webm|3gp")){runOnUiThread(this::media);}
   else {String value;
    if(ext.matches("docx|odt|epub"))value=office(localFile(),ext);
    else if(ext.equals("zip")){StringBuilder s=new StringBuilder();try(ZipFile z=new ZipFile(localFile())){Enumeration<? extends ZipEntry> entries=z.entries();int n=0;while(entries.hasMoreElements()){if(++n>10000){s.append(tr("\n… показаны первые 10 000 записей"));break;}ZipEntry e=entries.nextElement();s.append(e.isDirectory()?tr("Папка  "):tr("Файл  ")).append(e.getName()).append("\n");}}value=s.toString();}
    else {try(InputStream in=getContentResolver().openInputStream(uri)){bytes=TextCodec.read(in,TextCodec.LIMIT);}value=TextCodec.decode(bytes,encoding);}
    String result=value;runOnUiThread(()->showText(result,ext.matches("docx|odt|epub")?tr("Извлечённый текст · без исходной вёрстки"):tr("Текст · ")+tr(encoding)));
   }
  }catch(Exception e){error(Ui.error(e));}});
 }
 void showOffice(String html,String ext){
  if(closed)return;body.removeAllViews();body.setBackgroundColor(Color.WHITE);tools.removeAllViews();
  officeView=new android.webkit.WebView(this);officeView.setBackgroundColor(Color.WHITE);
  android.webkit.WebSettings settings=officeView.getSettings();settings.setJavaScriptEnabled(true);
  settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);settings.setBlockNetworkLoads(true);settings.setDomStorageEnabled(false);
  settings.setSupportZoom(true);settings.setBuiltInZoomControls(true);settings.setDisplayZoomControls(false);settings.setUseWideViewPort(true);settings.setLoadWithOverviewMode(true);settings.setDefaultTextEncodingName("UTF-8");
  if(Build.VERSION.SDK_INT>=29)settings.setForceDark(android.webkit.WebSettings.FORCE_DARK_OFF);
  if(Build.VERSION.SDK_INT>=33)settings.setAlgorithmicDarkeningAllowed(false);
  officeView.setWebViewClient(new android.webkit.WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(android.webkit.WebView view,android.webkit.WebResourceRequest request){
    String url=request.getUrl().toString();if(request.hasGesture()&&OfficeXml.linkAllowed(url))new GlDialog.Builder(ReaderActivity.this).setTitle(tr("Открыть ссылку?"))
     .setMessage(url).setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Открыть"),(d,w)->{try{startActivity(new Intent(Intent.ACTION_VIEW,Uri.parse(url)));}catch(Exception e){error(Ui.error(e));}}).show();return true;
   }
  });
  body.addView(officeView,new LinearLayout.LayoutParams(-1,-1));
  info.setText(tr(ext.equals("docx")?"DOCX · страницы · масштаб двумя пальцами":"XLSX · листы · масштаб двумя пальцами"));
  officeView.loadDataWithBaseURL("https://gl-files.invalid/",html,"text/html","UTF-8",null);
 }
 String extension(){int d=name.lastIndexOf('.');return d<0?"txt":name.substring(d+1).toLowerCase(Locale.ROOT);}
 File localFile()throws IOException {if("file".equals(uri.getScheme()))return new File(uri.getPath());File f=File.createTempFile("gl-reader-","."+extension(),getCacheDir());try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(f)){long total=0;byte[] b=new byte[65536];int n;while((n=in.read(b))!=-1){if((total+=n)>256L*1024*1024)throw new IOException(tr("Лимит загрузки для просмотра — 256 МБ"));out.write(b,0,n);}}catch(Exception e){f.delete();throw e;}local=f;return f;}
 String office(File f,String ext)throws Exception {StringBuilder out=new StringBuilder();try(ZipFile z=new ZipFile(f)){ArrayList<String> names=new ArrayList<>();Enumeration<? extends ZipEntry> all=z.entries();int entries=0;while(all.hasMoreElements()){if(++entries>100000)throw new IOException(tr("Слишком много записей в документе"));String n=all.nextElement().getName();if((ext.equals("docx")&&n.equals("word/document.xml"))||(ext.equals("odt")&&n.equals("content.xml"))||(ext.equals("epub")&&n.toLowerCase(Locale.ROOT).matches(".*\\.(xhtml|html|htm)$")))names.add(n);}Collections.sort(names);if(names.isEmpty())throw new IOException(tr("Не найден текст документа"));int total=0;for(String n:names){byte[] b;try(InputStream in=z.getInputStream(z.getEntry(n))){b=TextCodec.read(in,Math.max(1,TextCodec.LIMIT-total));}total+=b.length;if(total>TextCodec.LIMIT)throw new IOException(tr("Текст документа больше 8 МБ"));String xmlCheck=new String(b,java.nio.charset.StandardCharsets.UTF_8).toUpperCase(Locale.ROOT);if(xmlCheck.contains("<!DOCTYPE")||xmlCheck.contains("<!ENTITY"))throw new IOException(tr("DTD не поддерживается"));XmlPullParser parser=android.util.Xml.newPullParser();parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES,true);parser.setInput(new ByteArrayInputStream(b),null);int event;while((event=parser.next())!=XmlPullParser.END_DOCUMENT){if(event==XmlPullParser.DOCDECL)throw new IOException(tr("DTD не поддерживается"));if(event==XmlPullParser.TEXT)out.append(parser.getText());if(event==XmlPullParser.END_TAG&&Arrays.asList("p","h1","h2","div","tr","br").contains(parser.getName()))out.append('\n');if(out.length()>TextCodec.LIMIT)throw new IOException(tr("Слишком большой документ"));}out.append("\n\n");}}return out.toString();}
 private interface TextLoader { TextDocument load() throws Exception; }

 void showText(String value, String note) {
  prepareText(() -> new TextDocument(value), note);
 }

 private void prepareText(TextLoader loader, String note) {
  if (closed) return;
  int generation = ++textGeneration;
  ++findGeneration;
  if (textTask != null) textTask.cancel(true);
  if (findTask != null) findTask.cancel(true);
  textDocument = null;
  info.setText(tr("Открываем документ…"));
  textTask = io.submit(() -> {
   try {
    TextDocument document = loader.load();
    runOnUiThread(() -> {
     if (closed || generation != textGeneration) return;
     textDocument = document;
     raw = document.text;
     textNote = note;
     index = 0; lastQuery = ""; hitStart = hitEnd = -1;
     body.removeAllViews();
     scroll = new ScrollView(this);
     content = label("", font, Color.BLACK);
     body.setBackgroundColor(Color.WHITE);scroll.setBackgroundColor(Color.WHITE);content.setBackgroundColor(Color.WHITE);
     content.setTypeface(Typeface.MONOSPACE);
     content.setBreakStrategy(android.text.Layout.BREAK_STRATEGY_SIMPLE);
     content.setHyphenationFrequency(android.text.Layout.HYPHENATION_FREQUENCY_NONE);
     content.setTextIsSelectable(true);
     content.setPadding(dp(10), dp(10), dp(10), dp(24));
     scroll.addView(content);
     body.addView(scroll, new LinearLayout.LayoutParams(-1,-1));
     textControls();
     showTextPage(document.pageAt(restoredTextOffset), false);
     restoredTextOffset = 0;
    });
   } catch (CancellationException ignored) {
   } catch (Exception failure) {
    runOnUiThread(() -> { if (!closed && generation == textGeneration) error(Ui.error(failure)); });
   }
  });
 }

 private void textControls() {
  tools.setVisibility(View.VISIBLE);tools.removeAllViews(); tools.setOrientation(LinearLayout.VERTICAL);
  if (textDocument.pageCount() > 1) {
   LinearLayout navigation = new LinearLayout(this);
   navigation.setGravity(Gravity.CENTER);
   previousText = btn("‹", () -> showTextPage(textPage - 1, false));
   previousText.setContentDescription(tr("Предыдущая страница текста"));
   nextText = btn("›", () -> showTextPage(textPage + 1, false));
   nextText.setContentDescription(tr("Следующая страница текста"));
   textCounter = btn("", this::chooseTextPage);
   textCounter.setContentDescription(tr("Перейти к странице текста"));
   navigation.addView(previousText, new LinearLayout.LayoutParams(dp(48),dp(44)));
   navigation.addView(textCounter, new LinearLayout.LayoutParams(0,dp(44),1));
   navigation.addView(nextText, new LinearLayout.LayoutParams(dp(48),dp(44)));
   tools.addView(navigation);
  } else { previousText = nextText = textCounter = null; }
  LinearLayout sizing = new LinearLayout(this);
  sizing.setGravity(Gravity.CENTER);
  sizing.addView(btn("A−", () -> changeTextFont(-2)), new LinearLayout.LayoutParams(dp(48),dp(44)));
  sizing.addView(btn(tr("Поиск"), this::find), new LinearLayout.LayoutParams(0,dp(44),1));
  sizing.addView(btn("A+", () -> changeTextFont(2)), new LinearLayout.LayoutParams(dp(48),dp(44)));
  tools.addView(sizing);
 }

 private void changeTextFont(int delta) {
  if (textDocument == null) return;
  font = Math.max(10, Math.min(36, font + delta));
  content.setTextSize(font);
 }

 private void showTextPage(int requested, boolean scrollToHit) {
  if (closed || textDocument == null || requested < 0 || requested >= textDocument.pageCount()) return;
  textPage = requested;
  int start = textDocument.start(requested), end = textDocument.end(requested);
  String value = textDocument.page(requested);
  if (hitStart < end && hitEnd > start) {
   SpannableString highlighted = new SpannableString(value);
   highlighted.setSpan(new BackgroundColorSpan(0xffffdf80),
       Math.max(0, hitStart-start), Math.min(value.length(),hitEnd-start), Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
   content.setText(highlighted);
  } else content.setText(value);
  info.setText(textNote + " · " + raw.length() + tr(" символов")
      + (textDocument.pageCount() > 1 ? " · " + tr("Страница ") + (requested+1) + " / " + textDocument.pageCount() : ""));
  if (textCounter != null) {
   textCounter.setText(tr("Страница ") + (requested+1) + " / " + textDocument.pageCount());
   previousText.setEnabled(requested > 0); previousText.setAlpha(previousText.isEnabled()?1f:.3f);
   nextText.setEnabled(requested+1 < textDocument.pageCount()); nextText.setAlpha(nextText.isEnabled()?1f:.3f);
  }
  TextDocument document = textDocument;
  scroll.post(() -> {
   if (closed || textDocument != document || textPage != requested) return;
   android.text.Layout layout = content.getLayout();
   int top = scrollToHit && layout != null ? layout.getLineTop(layout.getLineForOffset(Math.max(0,hitStart-start))) : 0;
   scroll.scrollTo(0,top);
  });
 }

 private void chooseTextPage() {
  if (textDocument == null) return;
  EditText entry = new EditText(this); entry.setSingleLine(); entry.setInputType(2);
  entry.setText(String.valueOf(textPage+1)); entry.selectAll();
  new GlDialog.Builder(this).setTitle(tr("Номер страницы")).setView(entry)
      .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Перейти"),(dialog,which) -> {
       try {
        int target = Integer.parseInt(entry.getText().toString())-1;
        if (textDocument == null || target < 0 || target >= textDocument.pageCount()) throw new IllegalArgumentException();
        showTextPage(target,false);
       } catch (Exception failure) { Toast.makeText(this,tr("Неверный номер страницы"),Toast.LENGTH_SHORT).show(); }
      }).show();
 }

 void find() {
  if (textDocument == null) return;
  EditText entry = new EditText(this); entry.setSingleLine();
  entry.setHint(tr("Слово или фрагмент")); entry.setText(lastQuery); entry.selectAll();
  new GlDialog.Builder(this).setTitle(tr("Поиск в документе")).setView(entry)
      .setNegativeButton(tr("Отмена"),null).setPositiveButton(tr("Найти"),(dialog,which) -> {
       String query = entry.getText().toString();
       if (query.isEmpty() || textDocument == null) return;
       TextDocument document = textDocument;
       int from = query.equals(lastQuery) ? index : 0;
       lastQuery = query;
       int generation = ++findGeneration;
       if (findTask != null) findTask.cancel(true);
       info.setText(tr("Поиск…"));
       findTask = io.submit(() -> {
        try {
         int hit = document.find(query,from);
         runOnUiThread(() -> {
          if (closed || textDocument != document || generation != findGeneration) return;
          if (hit < 0) {
           showTextPage(textPage,false);
           Toast.makeText(this,tr("Не найдено"),Toast.LENGTH_SHORT).show(); return;
          }
          hitStart = hit; hitEnd = hit+query.length(); index = hitEnd;
          showTextPage(document.pageAt(hit),true);
         });
        } catch (CancellationException ignored) {}
       });
      }).show();
 }
 void pdfTools(){tools.setVisibility(View.VISIBLE);tools.removeAllViews();tools.addView(btn("‹",()->{if(page>0&&!rendering){page--;render();}}));tools.addView(btn(tr("Страница"),()->{EditText field=new EditText(this);field.setInputType(2);new GlDialog.Builder(this).setTitle(tr("Номер страницы")).setView(field).setPositiveButton(tr("Перейти"),(d,w)->{try{int n=Integer.parseInt(field.getText().toString())-1;if(n<0||n>=pdf.getPageCount())throw new Exception();if(!rendering){page=n;render();}}catch(Exception e){Toast.makeText(this,tr("Неверный номер страницы"),0).show();}}).setNegativeButton(tr("Отмена"),null).show();}));tools.addView(btn("›",()->{if(page+1<pdf.getPageCount()&&!rendering){page++;render();}}));}
 void render(){if(closed||rendering)return;rendering=true;info.setText(tr("Страница ")+(page+1)+" / "+pdf.getPageCount()+tr(" · масштаб двумя пальцами"));int which=page;io.execute(()->{try{Bitmap image;try(PdfRenderer.Page p=pdf.openPage(which)){int width=Math.min(2400,Math.max(1000,getResources().getDisplayMetrics().widthPixels*2));int height=Math.min(4800,(int)((float)p.getHeight()*width/p.getWidth()));image=Bitmap.createBitmap(width,height,Bitmap.Config.ARGB_8888);image.eraseColor(Color.WHITE);p.render(image,null,null,PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY);}runOnUiThread(()->{rendering=false;if(closed){image.recycle();return;}showImage(image,null);getPreferences(0).edit().putInt(uri.toString(),which).apply();});}catch(Exception e){rendering=false;error(Ui.error(e));}});}
 void showImage(Bitmap b,String note){if(closed){b.recycle();return;}body.removeAllViews();ZoomImage image=new ZoomImage(this);image.setBackgroundColor(photoMode?Color.BLACK:Color.WHITE);image.setImageBitmap(b);body.addView(image,new LinearLayout.LayoutParams(-1,-1));Bitmap previous=current;current=b;if(previous!=null&&previous!=b)previous.recycle();if(note!=null)info.setText(note);}
 void media(){if(closed)return;body.removeAllViews();String ext=extension();if(ext.matches("mp4|mkv|webm|3gp")){video=new VideoView(this);body.addView(video,new LinearLayout.LayoutParams(-1,-1));MediaController controls=new MediaController(this);controls.setAnchorView(video);video.setMediaController(controls);video.setVideoURI(uri);video.setOnPreparedListener(m->{info.setText(tr("Видео · системные кодеки Android"));video.start();});video.setOnErrorListener((m,w,e)->{error(tr("Кодек или контейнер не поддержан Android"));return true;});}
  else {info.setText(tr("Аудио · встроенный проигрыватель"));ScrollView playerScroll=new ScrollView(this);LinearLayout playerContent=new LinearLayout(this);playerContent.setOrientation(1);playerScroll.addView(playerContent);audioPlayer=new AudioPlayerView(this,uri,name,restoredAudioPosition,restoredAudioPlaying,resumed);UiKit.addPanel(playerContent,audioPlayer);body.addView(playerScroll,new LinearLayout.LayoutParams(-1,-1));}}

 void menu(){new GlDialog.Builder(this).setAnchor(menuButton).setTitle(name).setItems(new String[]{tr("Кодировка текста"),tr("Открыть внешним приложением"),tr("Поддерживаемые форматы")},(d,w)->{if(w==0){if(bytes==null){Toast.makeText(this,tr("Доступно для обычного текста"),0).show();return;}String[] all={"Авто","UTF-8","windows-1251","UTF-16LE","UTF-16BE","KOI8-R","IBM866"};new GlDialog.Builder(this).setItems(Ui.labels(all),(dd,x)->{encoding=all[x];String chosen=encoding;restoredTextOffset=0;prepareText(()->new TextDocument(TextCodec.decode(bytes,chosen)),tr("Текст · ")+tr(chosen));}).show();}if(w==1){try{Uri outgoing="file".equals(uri.getScheme())?new Uri.Builder().scheme("content").authority(getPackageName()+".share").path(uri.getPath()).build():uri;Intent i=new Intent(Intent.ACTION_VIEW).setDataAndType(outgoing,getIntent().getType()==null?"*/*":getIntent().getType()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);i.setClipData(ClipData.newRawUri(name,outgoing));ExternalOpen.show(this,outgoing,i.getType(),name);}catch(Exception e){error(Ui.error(e));}}if(w==2)new GlDialog.Builder(this).setMessage(tr("PDF; TXT/XML/JSON/CSV/TSV/MD/LOG/INI/CFG/YAML/HTML и исходный код; DOCX — страницы, оформление, таблицы и изображения; XLSX — листы, ячейки и основные диаграммы; текст ODT/EPUB; список ZIP; изображения; аудио и видео через системные кодеки. HTML/SVG открываются как исходный текст. Старые DOC/XLS/PPT открываются внешним офисным приложением. Сложные объекты и некоторые виды диаграмм могут требовать Word/Excel. PDF без текстового поиска. GIF — первый кадр.")).setPositiveButton(tr("Закрыть"),null).show();}).show();}
 void error(String s){runOnUiThread(()->{if(closed)return;if(photoMode)setPhotoChrome(true);body.removeAllViews();TextView t=label(tr("Не удалось открыть\n\n")+s,16,Ui.colors.text);t.setPadding(dp(16),dp(24),dp(16),0);body.addView(t);info.setText(tr("Можно выбрать внешнее приложение в меню"));});}
 @Override protected void onSaveInstanceState(Bundle b){super.onSaveInstanceState(b);b.putInt("page",page);b.putInt("text_font",font);b.putString("text_encoding",encoding);if(audioPlayer!=null){b.putInt("audio_position",audioPlayer.position());b.putBoolean("audio_playing",audioPlayer.wantsPlayback());}if(textDocument!=null)b.putInt("text_offset",textDocument.start(textPage));if(photoMode){b.putBoolean("photo_chrome",photoChrome);b.putInt("photo_index",photoIndex);b.putString("gallery_path",galleryPath);b.putString("photo_uri",uri.toString());b.putString("photo_name",name);}}
 @Override protected void onResume(){super.onResume();resumed=true;if(audioPlayer!=null)audioPlayer.foreground(true);}
 @Override protected void onPause(){resumed=false;if(audioPlayer!=null)audioPlayer.foreground(false);if(video!=null)video.pause();super.onPause();}
 @Override protected void onDestroy(){closed=true;++textGeneration;++findGeneration;if(textTask!=null)textTask.cancel(true);if(findTask!=null)findTask.cancel(true);if(officeView!=null){officeView.stopLoading();officeView.destroy();officeView=null;}if(video!=null)video.stopPlayback();if(audioPlayer!=null){audioPlayer.release();audioPlayer=null;}io.execute(()->{try{if(pdf!=null)pdf.close();if(descriptor!=null)descriptor.close();}catch(Exception ignored){}if(local!=null&&local.getParentFile().equals(getCacheDir()))local.delete();if(!isChangingConfigurations()&&galleryPath!=null)try{File snapshot=new File(galleryPath);if(FileOps.inside(snapshot,getCacheDir())&&snapshot.getName().startsWith("gl-gallery-"))snapshot.delete();}catch(Exception ignored){}});io.shutdown();super.onDestroy();}
 void initPhotos(int restored){
  if(galleryPath!=null)try{photos=GalleryStore.load(this,galleryPath);}catch(Exception ignored){}
  File opened=null;if("file".equals(uri.getScheme())||("content".equals(uri.getScheme())&&(getPackageName()+".share").equals(uri.getAuthority())))try{opened=new File(uri.getPath()).getCanonicalFile();}catch(Exception ignored){}
  if(photos.isEmpty()&&opened!=null){boolean storage=false;try{for(File root:MainActivity.storageRoots(this))if(FileOps.inside(opened,root))storage=true;}catch(Exception ignored){}if(storage){File[] siblings=opened.getParentFile().listFiles();if(siblings!=null){Arrays.sort(siblings,(x,y)->x.getName().compareToIgnoreCase(y.getName()));for(File f:siblings)if(GalleryStore.image(f)&&!f.getName().startsWith("."))photos.add(f);}}}
  if(!photos.isEmpty()){photoIndex=restored>=0?Math.min(restored,photos.size()-1):0;if(restored<0&&opened!=null)for(int i=0;i<photos.size();i++)try{if(photos.get(i).getCanonicalFile().equals(opened)){photoIndex=i;break;}}catch(Exception ignored){}}
 }
 int photoCount(){return Math.max(1,photos.size());}
 void movePhoto(int step){int next=photoIndex+step;if(!photoLoading&&next>=0&&next<photoCount())loadPhoto(next);}
 void photoControls(){tools.removeAllViews();setPhotoChrome(photoChrome);}
 void setPhotoChrome(boolean visible){
  if(closed)return;photoChrome=visible;root.setBackgroundColor(Color.BLACK);body.setBackgroundColor(Color.BLACK);bar.setBackground(UiKit.panel(this).getBackground());info.setBackgroundColor(Ui.colors.background);
  bar.setVisibility(visible?View.VISIBLE:View.GONE);info.setVisibility(visible?View.VISIBLE:View.GONE);tools.setVisibility(View.GONE);
  root.setPadding(visible?dp(12):0,visible?dp(8):0,visible?dp(12):0,0);
  getWindow().setStatusBarColor(Color.BLACK);getWindow().setNavigationBarColor(Color.BLACK);
  getWindow().getDecorView().setSystemUiVisibility(visible?0:View.SYSTEM_UI_FLAG_FULLSCREEN|View.SYSTEM_UI_FLAG_HIDE_NAVIGATION|View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
 }
 void loadPhoto(int which){if(closed||photoLoading)return;photoIndex=which;photoLoading=true;int generation=++photoGeneration;File file=photos.isEmpty()?null:photos.get(which);
  if(file!=null){uri=new Uri.Builder().scheme("content").authority(getPackageName()+".share").path(file.getAbsolutePath()).build();name=file.getName();getIntent().setDataAndType(uri,ShareProvider.mime(file)).putExtra("name",name);}heading.setText(name);heading.setContentDescription(name);photoControls();info.setText(tr("Фото ")+(photoIndex+1)+" / "+photoCount()+tr(" · открываем…"));body.removeAllViews();photoView=null;body.addView(new Art.Scan(this,false),new LinearLayout.LayoutParams(-1,dp(110)));
  io.execute(()->{try{File source=file==null?localFile():file;Bitmap bitmap=decodePhoto(source);runOnUiThread(()->{if(closed||generation!=photoGeneration){bitmap.recycle();return;}photoLoading=false;showImage(bitmap,null);photoView=(ZoomImage)body.getChildAt(0);photoView.singleTap=()->setPhotoChrome(!photoChrome);photoView.setClickable(true);photoView.setFocusable(true);photoView.setContentDescription(name+tr(". Касание — показать или скрыть панель"));if(photoCount()>1)photoView.swipe=step->movePhoto(step);photoControls();info.setText(tr("Фото ")+(photoIndex+1)+" / "+photoCount()+tr(" · свайп ← → · масштаб двумя пальцами"));});}catch(Exception e){runOnUiThread(()->{if(closed||generation!=photoGeneration)return;photoLoading=false;error(Ui.error(e));photoControls();});}});
 }
 Bitmap decodePhoto(File source)throws IOException {
  BitmapFactory.Options o=new BitmapFactory.Options();o.inJustDecodeBounds=true;BitmapFactory.decodeFile(source.getPath(),o);if(o.outWidth<=0||o.outHeight<=0)throw new IOException(tr("Формат изображения не поддержан Android"));o.inSampleSize=1;while(o.outWidth/o.inSampleSize>3000||o.outHeight/o.inSampleSize>3000)o.inSampleSize*=2;o.inJustDecodeBounds=false;Bitmap bitmap=BitmapFactory.decodeFile(source.getPath(),o);if(bitmap==null)throw new IOException(tr("Не удалось прочитать фотографию"));
  try{int orientation=new android.media.ExifInterface(source.getPath()).getAttributeInt(android.media.ExifInterface.TAG_ORIENTATION,1);Matrix m=new Matrix();switch(orientation){case 2:m.setScale(-1,1);break;case 3:m.setRotate(180);break;case 4:m.setScale(1,-1);break;case 5:m.setRotate(90);m.postScale(-1,1);break;case 6:m.setRotate(90);break;case 7:m.setRotate(-90);m.postScale(-1,1);break;case 8:m.setRotate(-90);break;}if(!m.isIdentity()){Bitmap upright=Bitmap.createBitmap(bitmap,0,0,bitmap.getWidth(),bitmap.getHeight(),m,true);if(upright!=bitmap)bitmap.recycle();bitmap=upright;}}catch(IOException ignored){}return bitmap;
 }
 static class ZoomImage extends ImageView {
  Matrix matrix=new Matrix();ScaleGestureDetector scale;GestureDetector taps;float lastX,lastY,factor=1,downX,downY;boolean eligible=false,multi=false;java.util.function.IntConsumer swipe;Runnable singleTap;
  ZoomImage(Context c){super(c);setScaleType(ScaleType.MATRIX);scale=new ScaleGestureDetector(c,new ScaleGestureDetector.SimpleOnScaleGestureListener(){public boolean onScale(ScaleGestureDetector d){float next=Math.max(swipe!=null?1f:.5f,Math.min(6f,factor*d.getScaleFactor()));matrix.postScale(next/factor,next/factor,d.getFocusX(),d.getFocusY());factor=next;setImageMatrix(matrix);return true;}});taps=new GestureDetector(c,new GestureDetector.SimpleOnGestureListener(){public boolean onDown(MotionEvent e){return true;}public boolean onDoubleTap(MotionEvent e){resetFit();return true;}public boolean onSingleTapConfirmed(MotionEvent e){performClick();return true;}});}
  void resetFit(){if(getDrawable()==null||getWidth()==0||getHeight()==0)return;int w=getWidth(),h=getHeight();float s=Math.min((float)w/getDrawable().getIntrinsicWidth(),(float)h/getDrawable().getIntrinsicHeight());matrix.reset();matrix.postScale(s,s);matrix.postTranslate((w-getDrawable().getIntrinsicWidth()*s)/2,(h-getDrawable().getIntrinsicHeight()*s)/2);setImageMatrix(matrix);factor=1;}
  protected void onSizeChanged(int w,int h,int ow,int oh){super.onSizeChanged(w,h,ow,oh);resetFit();}
  public boolean performClick(){super.performClick();if(singleTap!=null)singleTap.run();return true;}
  public boolean onTouchEvent(MotionEvent e){taps.onTouchEvent(e);scale.onTouchEvent(e);int action=e.getActionMasked();if(action==MotionEvent.ACTION_DOWN){lastX=downX=e.getX();lastY=downY=e.getY();eligible=factor<=1.05f;multi=false;}
   else if(action==MotionEvent.ACTION_POINTER_DOWN)multi=true;
   else if(action==MotionEvent.ACTION_MOVE&&!scale.isInProgress()&&e.getPointerCount()==1){if(swipe==null||!eligible){matrix.postTranslate(e.getX()-lastX,e.getY()-lastY);setImageMatrix(matrix);}lastX=e.getX();lastY=e.getY();}
   else if(action==MotionEvent.ACTION_POINTER_UP){int remaining=e.getActionIndex()==0?1:0;lastX=e.getX(remaining);lastY=e.getY(remaining);}
   else if(action==MotionEvent.ACTION_UP){float dx=e.getX()-downX,dy=e.getY()-downY;float threshold=Math.max(48*getResources().getDisplayMetrics().density,getWidth()*.15f);if(swipe!=null&&eligible&&!multi&&Math.abs(dx)>threshold&&Math.abs(dx)>Math.abs(dy)*1.5f)swipe.accept(dx<0?1:-1);else if(singleTap==null&&Math.abs(dx)<12&&Math.abs(dy)<12)performClick();}
   return true;
  }
 }
}
