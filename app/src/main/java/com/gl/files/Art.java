package com.gl.files;
import static com.gl.files.Ui.tr;
import android.content.*;import android.graphics.*;import android.graphics.drawable.*;import android.view.*;import android.animation.*;import android.content.res.ColorStateList;

/** Flat Remix icons with theme-aware symbolic controls and attached-only search animations. */
public final class Art {
 public static final int GREEN=0xff50e3b0;
 /** Track and status colour both represent used capacity; the label shows used and free. */
 public static final class StorageGauge extends android.widget.LinearLayout {
  public StorageGauge(Context context, long total, long free) {
   super(context);
   setOrientation(VERTICAL);
   boolean available = total > 0;
   long usable = available ? Math.max(0, Math.min(total, free)) : 0;
   double used = StorageUsage.used(total,free);
   String caption = available
           ? tr("Занято ") + formatPercent(100*used) + "% · " + tr("свободно ") + formatPercent(100.0 * usable / total) + "%"
           : tr("Объём недоступен");

   android.widget.TextView label = new android.widget.TextView(context);
   label.setText(caption);
   label.setTextColor(Ui.colors.text);
   label.setTextSize(12);
   label.setTypeface(Typeface.DEFAULT, Typeface.BOLD);
   label.setGravity(Gravity.END);
   label.setContentDescription(available
           ? caption
           : tr("Сведения об объёме накопителя недоступны"));
   addView(label, new LayoutParams(LayoutParams.MATCH_PARENT, LayoutParams.WRAP_CONTENT));

   float density = getResources().getDisplayMetrics().density;
   final boolean light = Ui.colors.light;
   final int track = light ? 0xffdbe5f0 : 0xff253341;
   final int fill = StorageUsage.color(total,free,light);
   View bar = new View(context) {
    private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);

    @Override protected void onDraw(Canvas canvas) {
     float width = getWidth(), height = getHeight(), radius = height / 2f;
     paint.setColor(track);
     canvas.drawRoundRect(0, 0, width, height, radius, radius, paint);
     if (used > 0) {
      paint.setColor(fill);
      canvas.drawRoundRect(0, 0, (float) (width * used), height, radius, radius, paint);
     }
    }
   };
   bar.setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
   LayoutParams params = new LayoutParams(LayoutParams.MATCH_PARENT, Math.round(8 * density));
   params.topMargin = Math.round(4 * density);
   addView(bar, params);
  }

  private static String formatPercent(double percent) {
   if (percent > 0 && percent < .1) return Ui.isEnglish() ? "<0.1" : "<0,1";
   if (percent < 100 && percent > 99.9) return Ui.isEnglish() ? ">99.9" : ">99,9";
   return String.format(Ui.locale(), "%.1f", percent);
  }
 }

 static int tintOnWhite(int tint, float strength) {
  return Color.rgb(Math.round(255 + (Color.red(tint) - 255) * strength),
          Math.round(255 + (Color.green(tint) - 255) * strength),
          Math.round(255 + (Color.blue(tint) - 255) * strength));
 }
 public static int categoryColor(String name){
  if(name.contains("Загруз"))return 0xff54dc9a;if(name.contains("Фото"))return 0xffbf91ff;if(name.contains("Видео"))return 0xffff818d;
  if(name.contains("Аудио"))return 0xff55dcd2;if(name.contains("Документ"))return 0xff76baff;if(name.contains("Архив"))return 0xffffc35e;
  if(name.contains("Облак"))return 0xff69c9ff;if(name.contains("комп")||name.contains("Сеть"))return 0xffb0a0ff;if(name.contains("Доступ"))return 0xff55dfbc;
  if(name.contains("APK"))return 0xffaadf67;if(name.contains("Нов"))return 0xff77dcff;if(name.contains("Больш"))return 0xffffab66;
  if(name.contains("Избран"))return 0xffffd65c;if(name.contains("Корзин"))return 0xffff8f87;if(name.contains("Прилож"))return 0xffd19aff;return Ui.colors.accent;
 }
 public static void touch(View view) {
  touch(view, Ui.colors.accent);
 }

 public static void touch(View view, int tint) {
  touch(view, tint, Color.TRANSPARENT);
 }

 public static void touch(View view, int tint, int fill) {
  float density = view.getResources().getDisplayMetrics().density;
  int edge = Ui.colors.light && tint != Ui.colors.accent ? Ui.colors.icon(tint) : tint;
  int normalColor = (edge & 0xffffff) | (Ui.colors.light ? 0x88000000 : 0x55000000);
  int pressedColor = Ui.colors.icon(GREEN);
  int stroke = Math.max(1, Math.round(density));
  GradientDrawable normal = new GradientDrawable();
  normal.setColor(fill);
  normal.setCornerRadius(10 * density);
  normal.setStroke(stroke, normalColor);
  view.setBackground(new RippleDrawable(ColorStateList.valueOf((edge & 0xffffff) | 0x20000000), normal, null));
  view.setOnTouchListener((target, event) -> {
   int action = event.getActionMasked();
   if (action == MotionEvent.ACTION_DOWN || action == MotionEvent.ACTION_UP || action == MotionEvent.ACTION_CANCEL) {
    boolean down = action == MotionEvent.ACTION_DOWN;
    ValueAnimator animator = ValueAnimator.ofArgb(down ? normalColor : pressedColor,
            down ? pressedColor : normalColor);
    animator.setDuration(200);
    animator.addUpdateListener(value -> normal.setStroke(stroke, (Integer) value.getAnimatedValue()));
    animator.start();
    target.animate().scaleX(down ? .975f : 1f).scaleY(down ? .975f : 1f).setDuration(120).start();
   }
   return false;
  });
 }
 public static Icon nav(Context context,String kind,Runnable action){
  boolean close=kind.equals("close");int normal=close?Ui.colors.text:Ui.colors.accent,pressed=close?0xffef4444:GREEN;
  Icon icon=new Icon(context,kind,normal);float density=context.getResources().getDisplayMetrics().density;int padding=Math.round(10*density);icon.setPadding(padding,padding,padding,padding);
  icon.setContentDescription(tr(navLabel(kind)));GradientDrawable mask=new GradientDrawable();mask.setShape(GradientDrawable.OVAL);mask.setColor(Color.WHITE);
  icon.setBackground(new RippleDrawable(ColorStateList.valueOf(close?0x28ef4444:0x2863a6ff),null,mask));
  icon.setOnTouchListener((view,event)->{
   int a=event.getActionMasked();if(a==MotionEvent.ACTION_DOWN||a==MotionEvent.ACTION_UP||a==MotionEvent.ACTION_CANCEL){boolean down=a==MotionEvent.ACTION_DOWN;icon.tint=down?pressed:normal;icon.invalidate();icon.animate().scaleX(down?.9f:1).scaleY(down?.9f:1).setDuration(100).start();}return false;
  });
  icon.setOnClickListener(view->{
   if(close){icon.tint=pressed;icon.setPressed(true);icon.invalidate();icon.setEnabled(false);icon.postDelayed(()->{action.run();if(icon.isAttachedToWindow()){icon.setEnabled(true);icon.setPressed(false);icon.tint=normal;icon.invalidate();}},130);}
   else action.run();
  });return icon;
 }
 private static String navLabel(String kind) {
  switch (kind) {
   case "back": return "Назад";
   case "forward": return "Вперёд";
   case "home": return "На главную";
   case "close": return "Закрыть приложение";
   case "chevron-up": return "Свернуть разделы";
   case "chevron-down": return "Показать разделы";
   default: return "Меню";
  }
 }

 static void openHome(Context context) {
  context.startActivity(new android.content.Intent(context, MainActivity.class)
          .putExtra("open_home", true)
          .addFlags(android.content.Intent.FLAG_ACTIVITY_CLEAR_TOP | android.content.Intent.FLAG_ACTIVITY_SINGLE_TOP));
 }
 public static android.widget.LinearLayout header(Context context, String title, Runnable back) {
  return header(context, title, back, null, () -> true);
 }

 static android.widget.LinearLayout header(Context context, String title, Runnable back, Icon forward,
                                           java.util.function.BooleanSupplier canLeave) {
  float density = context.getResources().getDisplayMetrics().density;
  int buttonSize = Math.round(44 * density);
  android.widget.LinearLayout row = new android.widget.LinearLayout(context);
  row.setGravity(Gravity.CENTER_VERTICAL);
  row.addView(nav(context, "back", back), new android.widget.LinearLayout.LayoutParams(buttonSize, buttonSize));
  if (forward != null) row.addView(forward, new android.widget.LinearLayout.LayoutParams(buttonSize, buttonSize));
  android.widget.TextView label = new android.widget.TextView(context);
  label.setText(title);
  label.setTextSize(18);
  label.setTextColor(Ui.colors.text);
  label.setGravity(Gravity.CENTER_VERTICAL);
  label.setPadding(Math.round(6 * density), 0, 0, 0);
  label.setMaxLines(2);
  row.setMinimumHeight(Math.round(48*density));
  label.setEllipsize(android.text.TextUtils.TruncateAt.END);row.addView(label, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
  row.addView(nav(context, "home", () -> {
   if (canLeave.getAsBoolean()) openHome(context);
  }), new android.widget.LinearLayout.LayoutParams(buttonSize, buttonSize));
  return row;
 }

 static void enableNavigation(Icon button, boolean enabled) {
  button.setEnabled(enabled);
  button.setAlpha(enabled ? 1f : .35f);
 }
 public static class Icon extends View {
  private final String type;
  private final Drawable symbol;
  private final Paint paint = new Paint(Paint.ANTI_ALIAS_FLAG);
  private int appliedTint;
  int tint;

  public Icon(Context context, String type, int tint) {
   super(context);
   this.type = type.startsWith("place:") ? type.substring(6) : type;
   this.tint = tint;
   symbol = drawable(context, this.type, tint);
  }

  @Override protected void onDraw(Canvas canvas) {
   super.onDraw(canvas);
   int width = getWidth() - getPaddingLeft() - getPaddingRight();
   int height = getHeight() - getPaddingTop() - getPaddingBottom();
   int side = Math.min(width, height);
   if (side <= 0) return;
   float x = getPaddingLeft() + width / 2f;
   float y = getPaddingTop() + height / 2f;
   int color = tint == Ui.colors.accent ? tint : Ui.colors.icon(tint);
   if (type.equals("close")) {
    color = tint;
    int opacity = isPressed() ? 0x32 : 0x1c;
    paint.setColor((color & 0x00ffffff) | (opacity << 24));
    canvas.drawCircle(x, y, side * .46f, paint);
   }
   if (monochrome(type) && appliedTint != color) {
    symbol.setTint(color);
    appliedTint = color;
   }
   int size = (type.equals("menu")||type.equals("more"))?Math.min(side,Math.round(16*getResources().getDisplayMetrics().density)):Math.round(side * (monochrome(type) ? .80f : 1f));
   int left = Math.round(x - size / 2f);
   int top = Math.round(y - size / 2f);
   symbol.setBounds(left, top, left + size, top + size);
   symbol.draw(canvas);
  }

  private static int resource(String type) {
   switch (type) {
    case "folder": return R.drawable.kali_folder;
    case "Загрузки": case "download": return R.drawable.kali_download;
    case "Фото": case "image": return R.drawable.kali_photos;
    case "Видео": return R.drawable.kali_video;
    case "Аудио": return R.drawable.kali_audio;
    case "Документы": return R.drawable.kali_document;
    case "Архивы": return R.drawable.kali_archive;
    case "APK-файлы": return R.drawable.kali_apk;
    case "Облака": return R.drawable.kali_cloud;
    case "Сеть / компьютер": case "Сеть": case "remote-lan": return R.drawable.kali_network;
    case "Доступ с ПК": return R.drawable.kali_computer;
    case "Новые файлы": return R.drawable.kali_recent;
    case "Большие файлы": return R.drawable.kali_large;
    case "Избранное": return R.drawable.kali_star;
    case "Корзина": return R.drawable.kali_trash;
    case "Приложения": return R.drawable.kali_apps;
    case "Поиск": return R.drawable.kali_search;
    case "analysis": return R.drawable.kali_analysis;
    case "storage-phone": return R.drawable.kali_phone;
    case "storage-usb": return R.drawable.kali_usb;
    case "storage-sd": return R.drawable.kali_sd;
    case "storage-drive": return R.drawable.kali_drive;
    case "back": return R.drawable.kali_back;
    case "forward": return R.drawable.kali_forward;
    case "home": return R.drawable.kali_home;
    case "chevron-up": return R.drawable.kali_chevron_up;
    case "chevron-down": return R.drawable.kali_chevron_down;
    case "close": return R.drawable.kali_close;
    case "menu": return R.drawable.kali_menu;
    case "copy": return R.drawable.kali_copy;
    case "move": return R.drawable.kali_move;
    case "share": return R.drawable.kali_share;
    case "info": return R.drawable.kali_info;
    case "sort": return R.drawable.kali_sort;
    case "refresh": return R.drawable.kali_refresh;
    case "remote-smb": return R.drawable.kali_server;
    case "remote-ftp": return R.drawable.kali_remote;
    case "remote-sftp": return R.drawable.kali_secure;
    case "remote-dav": return R.drawable.kali_publicshare;
    case "settings": return R.drawable.kali_settings;
    case "theme": return R.drawable.kali_theme;
    case "language": return R.drawable.kali_language;
    case "notifications": return R.drawable.kali_notifications;
    case "controls": return R.drawable.kali_controls;
    case "layout": return R.drawable.kali_layout;
    case "new-folder": return R.drawable.kali_new_folder;
    case "select-all": return R.drawable.kali_select_all;
    case "hidden": return R.drawable.kali_hidden;
    case "rename": return R.drawable.kali_rename;
    case "check": return R.drawable.kali_check;
    case "more": return R.drawable.kali_more;
    case "file:pdf": return R.drawable.kali_pdf;
    case "file:image": return R.drawable.kali_image_file;
    case "file:video": return R.drawable.kali_video_file;
    case "file:audio": return R.drawable.kali_audio_file;
    case "file:office": return R.drawable.kali_office_file;
    default: return R.drawable.kali_file;
   }
  }
 }
 /** Only action glyphs are recoloured. Full-colour icons keep the upstream palette. */
 private static boolean monochrome(String type) {
  switch (type) {
   case "back": case "forward": case "home": case "close": case "menu":
   case "copy": case "move": case "share": case "info": case "sort": case "refresh":
   case "chevron-up": case "chevron-down": case "layout": case "new-folder":
   case "select-all": case "hidden": case "rename": case "check": case "more": return true;
   default: return false;
  }
 }
 static Drawable drawable(Context context, String type, int tint) {
  Drawable icon = context.getDrawable(Icon.resource(type)).mutate();
  if (monochrome(type)) icon.setTint(tint);
  return icon;
 }
 /** Inline icons replace font-dependent arrows without changing button hit targets. */
 static void buttonIcon(android.widget.TextView view, String kind) {
  Drawable icon = drawable(view.getContext(), kind, Ui.colors.accent);
  float density=view.getResources().getDisplayMetrics().density;
  int size = Math.round((kind.equals("more")?16:22) * density);
  if(kind.equals("more")){
   // ListView suppresses item clicks when a row contains a focusable child.
   // Overflow is a separate touch target, not a keyboard focus target in a file row.
   view.setFocusableInTouchMode(false);view.setFocusable(false);
   view.setPadding(0,0,0,0);view.setGravity(Gravity.CENTER);view.setOnTouchListener(null);
   GradientDrawable mask=new GradientDrawable();mask.setShape(GradientDrawable.OVAL);mask.setColor(Color.WHITE);
   view.setBackground(new RippleDrawable(ColorStateList.valueOf(0x2263a6ff),null,mask));
   view.setContentDescription(tr("Действия"));
  }
  icon.setBounds(0, 0, size, size);
  android.text.SpannableString text = new android.text.SpannableString("\uFFFC");
  text.setSpan(new android.text.style.ImageSpan(icon, android.text.style.ImageSpan.ALIGN_BOTTOM),
          0, 1, android.text.Spanned.SPAN_EXCLUSIVE_EXCLUSIVE);
  view.setText(text);
 }
 public static Icon fileIcon(Context context, String name, boolean directory) {
  String kind = "folder";
  if (!directory) {
   String lower = name.toLowerCase(java.util.Locale.ROOT);
   kind = StorageAnalysis.Kind.of(name).label;
   if (lower.endsWith(".pdf")) kind = "file:pdf";
   else if (kind.equals("Фото")) kind = "file:image";
   else if (kind.equals("Видео")) kind = "file:video";
   else if (kind.equals("Аудио")) kind = "file:audio";
   else if (kind.equals("Документы")) kind = lower.matches(".*\\.(docx?|xlsx?|pptx?|odt|ods|odp|rtf)$") ? "file:office" : "file";
   else if (kind.equals("Прочее")) kind = "file";
  }
  return new Icon(context, kind, categoryColor(kind));
 }

 public static android.widget.LinearLayout fileRow(Context context, String name, boolean directory, String detail) {
  int density = Math.round(28 * context.getResources().getDisplayMetrics().density);
  android.widget.LinearLayout row = new android.widget.LinearLayout(context);
  row.setGravity(Gravity.CENTER_VERTICAL);
  int pad = Math.round(density / 3f);
  row.setPadding(pad, pad, pad, pad);
  row.addView(fileIcon(context, name, directory), new android.widget.LinearLayout.LayoutParams(density, density));
  android.widget.TextView label = new android.widget.TextView(context);
  label.setText(detail.isEmpty() ? name : name + "\n" + detail);
  label.setTextSize(14);
  label.setTextColor(Ui.colors.text);
  label.setPadding(pad, 0, 0, 0);
  row.addView(label, new android.widget.LinearLayout.LayoutParams(0, -2, 1));
  return row;
 }
 /** File cards flow past an inspection beam; no fake percentage or continuously running animator. */
 public static class Scan extends View {
  private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Drawable symbol;
  private final long start=android.os.SystemClock.uptimeMillis();
  public Scan(Context context,boolean network){
   super(context);symbol=drawable(context,network?"Сеть":"Поиск",Ui.colors.accent);
   setContentDescription(network?tr("Поиск устройств сети"):tr("Поиск файлов"));
  }
  @Override protected void onDraw(Canvas canvas){
   float density=getResources().getDisplayMetrics().density,x=getWidth()/2f,y=getHeight()/2f;
   float span=Math.min(getWidth()*.38f,140*density),card=Math.min(30*density,getHeight()*.36f);
   boolean animate=ValueAnimator.areAnimatorsEnabled();
   float phase=animate?((android.os.SystemClock.uptimeMillis()-start)%2200)/2200f:.45f;
   int blue=Ui.colors.accent,muted=Ui.colors.light?0xffa5b6c9:0xff2a405a;
   paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,density));paint.setColor(muted);
   canvas.drawLine(x-span,y+card*.72f,x+span,y+card*.72f,paint);
   for(int i=0;i<4;i++){
    float t=(phase+i*.25f)%1f,cx=x-span+2*span*t,fade=(float)Math.sin(t*Math.PI);
    paint.setColor(Ui.colors.icon(i%2==0?0xff76baff:0xffbf91ff));paint.setAlpha(Math.round(70+155*fade));
    float left=cx-card*.32f,top=y-card*.42f;
    canvas.drawRoundRect(left,top,left+card*.64f,top+card*.85f,3*density,3*density,paint);
    canvas.drawLine(left+card*.14f,top+card*.28f,left+card*.48f,top+card*.28f,paint);
    canvas.drawLine(left+card*.14f,top+card*.47f,left+card*.40f,top+card*.47f,paint);
   }
   paint.setAlpha(255);paint.setColor(blue);paint.setStrokeWidth(2*density);
   float beam=x-span*.6f+span*1.2f*(float)(.5-.5*Math.cos(phase*2*Math.PI));
   canvas.drawLine(beam,y-card*.7f,beam,y+card*.72f,paint);
   paint.setStyle(Paint.Style.FILL);paint.setAlpha(35);canvas.drawRect(beam-4*density,y-card*.7f,beam+4*density,y+card*.72f,paint);paint.setAlpha(255);
   int half=Math.round(10*density);symbol.setBounds(Math.round(x)-half,Math.round(y-card*1.15f)-half,Math.round(x)+half,Math.round(y-card*1.15f)+half);symbol.draw(canvas);
   for(int i=0;i<3;i++){paint.setColor(blue);paint.setAlpha(70+(int)(150*(.5+.5*Math.sin(phase*2*Math.PI-i*.9))));canvas.drawCircle(x+(i-1)*9*density,y+card+4*density,2*density,paint);}paint.setAlpha(255);
   if(animate&&isAttachedToWindow()&&isShown()&&getWindowVisibility()==VISIBLE)postInvalidateOnAnimation();
  }
  @Override protected void onWindowVisibilityChanged(int visibility){super.onWindowVisibilityChanged(visibility);if(visibility==VISIBLE)invalidate();}
 }
}
