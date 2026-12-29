package com.gl.files;

import static com.gl.files.Ui.tr;
import android.app.*;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.File;
import java.security.SecureRandom;
import java.util.*;

public class ShareActivity extends ThemedActivity {
 private final Handler handler = new Handler(Looper.getMainLooper());
 private final Runnable poll = this::update;
 private EditText directory, port, password;
 private CheckBox random, hidden;
 private Button action;
 private TextView status, copy, chooseFolder, minimize;
 private ShareService.Session shownSession;
 private boolean starting, askedNotifications;
 private long startTime;
 private final SecureRandom generator = new SecureRandom();

 private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

 @Override public void onCreate(Bundle saved) {
  super.onCreate(saved);
  LinearLayout root = new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(16), dp(8), dp(16), dp(8));
  root.setBackgroundColor(Ui.colors.background);
  setContentView(root);
  root.addView(Art.header(this, tr("Доступ из сети"), this::finish));

  ScrollView scroll = new ScrollView(this);
  root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));
  LinearLayout content = new LinearLayout(this);
  content.setOrientation(LinearLayout.VERTICAL);
  scroll.addView(content);

  LinearLayout form=UiKit.panel(this);form.setPadding(dp(14),dp(14),dp(14),dp(14));UiKit.addPanel(content,form);

  directory = field(form, tr("Папка для доступа"),
          Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS).getPath(),
          InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_URI);
  chooseFolder = link(tr("Выбрать папку"), () -> choose(new File(directory.getText().toString())));
  form.addView(chooseFolder);
  random = checkbox(form, tr("Случайный пароль"));
  random.setChecked(true);
  port = field(form, tr("Порт"), "3790", InputType.TYPE_CLASS_NUMBER);
  password = field(form, tr("Пароль"), newPassword(),
          InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_VISIBLE_PASSWORD);
  password.setEnabled(false);
  random.setOnCheckedChangeListener((button, checked) -> {
   password.setEnabled(!checked && ShareService.session == null);
   if (checked && ShareService.session == null) password.setText(newPassword());
  });
  hidden = checkbox(form, tr("Показать скрытые файлы"));

  status = new TextView(this);
  status.setTextColor(Ui.colors.text);
  status.setTextSize(15);
  status.setPadding(0, dp(16), 0, dp(12));
  status.setTextIsSelectable(true);
  form.addView(status);

  action = new Button(this);
  action.setAllCaps(false);
  action.setTypeface(Typeface.DEFAULT, Typeface.BOLD);action.setTextSize(13);action.setMinHeight(0);action.setMinimumHeight(dp(44));action.setMinWidth(dp(112));action.setPadding(dp(14),dp(8),dp(14),dp(8));UiKit.primary(action);
  action.setOnClickListener(view -> {
   if (ShareService.session != null) stopService(new Intent(this, ShareService.class));
   else startSharing();
   update();
  });
  LinearLayout.LayoutParams actionParams=new LinearLayout.LayoutParams(-2,-2);actionParams.gravity=Gravity.END;actionParams.topMargin=dp(8);actionParams.bottomMargin=dp(8);form.addView(action,actionParams);

  copy = link(tr("Скопировать ссылку"), () -> {
   ShareService.Session current = ShareService.session;
   if (current == null) return;
   ClipboardManager clipboard = (ClipboardManager) getSystemService(CLIPBOARD_SERVICE);
   clipboard.setPrimaryClip(ClipData.newPlainText("GL Files", current.url));
   Toast.makeText(this, tr("Ссылка скопирована"), Toast.LENGTH_SHORT).show();
  });
  form.addView(copy);
  minimize = link(tr("Свернуть"), () -> moveTaskToBack(true));
  form.addView(minimize);

  TextView note = new TextView(this);
  note.setTextSize(12);
  note.setTextColor(Ui.colors.muted);
  note.setText(tr("Открой ссылку в браузере в той же сети. Доступ только для чтения и скачивания, до одного часа. HTTP без шифрования. Используй доверенную локальную сеть."));
  note.setPadding(dp(4), dp(14), dp(4), dp(12));
  content.addView(note);
 }

 private EditText field(LinearLayout form, String label, String value, int input) {
  TextView title = new TextView(this);
  title.setText(label);title.setTextSize(12);
  title.setTextColor(Ui.colors.muted);
  title.setPadding(0, dp(8), 0, 0);
  form.addView(title);
  EditText edit = new EditText(this);
  edit.setInputType(input);
  edit.setSingleLine(true);
  edit.setTextColor(Ui.colors.text);
  edit.setContentDescription(label);
  edit.setText(value);
  edit.setSaveEnabled(false);
  UiKit.input(edit);LinearLayout.LayoutParams editParams=new LinearLayout.LayoutParams(-1,-2);editParams.topMargin=dp(6);editParams.bottomMargin=dp(6);form.addView(edit,editParams);
  return edit;
 }

 private CheckBox checkbox(LinearLayout form, String label) {
  CheckBox box = new CheckBox(this);
  box.setText(label);box.setTextSize(13);box.setMinHeight(dp(48));
  box.setTextColor(Ui.colors.text);
  form.addView(box);
  return box;
 }

 private TextView link(String label, Runnable run) {
  TextView view=UiKit.command(this,label,run);
  return view;
 }

 private String newPassword() {
  return String.format(Locale.ROOT, "%06d", generator.nextInt(1000000));
 }

 private void startSharing() {
  if (starting) return;
  int value;
  try {
   value = Integer.parseInt(port.getText().toString().trim());
   if (value < 1 || value > 65535) throw new NumberFormatException();
  } catch (NumberFormatException e) {
   port.setError(tr("Порт от 1 до 65535"));
   return;
  }
  if (random.isChecked()) password.setText(newPassword());
  String secret = password.getText().toString();
  if (!ShareService.validPassword(secret)) {
   password.setError(tr("Пароль должен содержать от 6 до 64 символов"));
   return;
  }
  if (directory.getText().toString().trim().isEmpty()) {
   directory.setError(tr("Выбрать папку"));
   return;
  }
  if (Build.VERSION.SDK_INT >= 33 && !askedNotifications
          && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS) != 0) {
   askedNotifications = true;
   requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS}, 71);
   return;
  }
  ShareService.error = "";
  starting = true;
  startTime = SystemClock.elapsedRealtime();
  try {
   startForegroundService(new Intent(this, ShareService.class)
           .putExtra("folder", directory.getText().toString())
           .putExtra("port", value).putExtra("password", secret)
           .putExtra("hidden", hidden.isChecked()).putExtra("random", random.isChecked()));
  } catch (RuntimeException e) {
   starting = false;
   ShareService.error = Ui.error(e);
  }
 }

 private void update() {
  ShareService.Session current = ShareService.session;
  String error = ShareService.error;
  if (current != null || !error.isEmpty() || SystemClock.elapsedRealtime() - startTime > 5000) starting = false;
  if (current != shownSession && current != null) {
   directory.setText(current.folder);
   port.setText(Integer.toString(current.port));
   random.setChecked(current.random);
   password.setText(current.password);
   hidden.setChecked(current.hidden);
  }
  shownSession = current;
  boolean editable = current == null && !starting;
  directory.setEnabled(editable);
  chooseFolder.setEnabled(editable);
  port.setEnabled(editable);
  random.setEnabled(editable);
  hidden.setEnabled(editable);
  password.setEnabled(editable && !random.isChecked());
  action.setEnabled(!starting);
  action.setText(tr(current == null ? "Пуск" : "Остановить"));
  copy.setVisibility(current == null ? View.GONE : View.VISIBLE);
  minimize.setVisibility(current == null ? View.GONE : View.VISIBLE);
  if (current != null) {
   status.setText(current.url + "\n" + tr("Имя пользователя") + "  " + LanHttpServer.USER);
  } else if (!error.isEmpty()) {
   status.setText(error);
  } else {
   status.setText(tr(starting ? "Запуск доступа…" : "Запусти доступ к файлам с другого устройства."));
  }
  handler.removeCallbacks(poll);
  handler.postDelayed(poll, 500);
 }

 private void choose(File dir) {
  if (!dir.isDirectory()) dir = Environment.getExternalStorageDirectory();
  File chosen = dir;
  File[] all = dir.listFiles();
  ArrayList<File> sub = new ArrayList<>();
  File parent = dir.getParentFile();
  if (parent != null && dir.getPath().startsWith("/storage/")) sub.add(parent);
  if (all != null) for (File file : all) {
   if (file.isDirectory() && !file.getName().startsWith(".")) sub.add(file);
  }
  ArrayList<String> labels = new ArrayList<>();
  for (File file : sub) labels.add(file.equals(parent) ? "↑ .." : file.getName());
  new GlDialog.Builder(this).setTitle(chosen.getPath()).setItems(labels.toArray(new String[0]),
          (d, which) -> choose(sub.get(which)))
          .setNeutralButton(tr("Накопители"), (d, which) -> {
           ArrayList<File> roots = MainActivity.storageRoots(this);
           String[] names = roots.stream().map(File::getPath).toArray(String[]::new);
           new GlDialog.Builder(this).setItems(names, (dialog, index) -> choose(roots.get(index))).show();
          })
          .setPositiveButton(tr("Выбрать эту папку"), (d, which) -> directory.setText(chosen.getPath()))
          .setNegativeButton(tr("Отмена"), null).show();
 }

 @Override public void onRequestPermissionsResult(int request, String[] permissions, int[] results) {
  super.onRequestPermissionsResult(request, permissions, results);
  if (request == 71 && !isFinishing()) {
   askedNotifications = true;
   startSharing();
   update();
  }
 }

 @Override protected void onResume() { super.onResume(); update(); }
 @Override protected void onPause() { handler.removeCallbacks(poll); super.onPause(); }
}
