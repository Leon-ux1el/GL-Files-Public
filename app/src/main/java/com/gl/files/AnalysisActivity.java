package com.gl.files;

import static com.gl.files.Ui.tr;
import android.content.Intent;
import android.os.Bundle;
import android.view.Gravity;
import android.widget.*;
import java.io.File;
import java.util.*;
import java.util.concurrent.*;

public class AnalysisActivity extends ThemedActivity {
 private final ExecutorService worker = Executors.newSingleThreadExecutor();
 private volatile int generation;
 private Future<?> active;
 private LinearLayout content;
 private File current;

 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  LinearLayout root = new LinearLayout(this);
  root.setOrientation(LinearLayout.VERTICAL);
  root.setPadding(dp(12), dp(6), dp(12), 0);
  root.setBackgroundColor(Ui.colors.background);
  setContentView(root);
  root.addView(Art.header(this, tr("Анализ памяти"), this::finish));
  LinearLayout selection=UiKit.panel(this);selection.setPadding(dp(4),dp(4),dp(4),dp(8));
  selection.addView(UiKit.action(this,tr("Выбрать накопитель"),"storage-drive",this::chooseStorage),new LinearLayout.LayoutParams(-1,-2));
  TextView hint=text(tr("Выбери накопитель, чтобы посмотреть, что занимает место."),12,Ui.colors.muted);hint.setLineSpacing(dp(2),1);selection.addView(hint);
  LinearLayout.LayoutParams selectionParams=new LinearLayout.LayoutParams(Math.min(dp(480),getResources().getDisplayMetrics().widthPixels-dp(24)),-2);selectionParams.gravity=Gravity.CENTER_HORIZONTAL;selectionParams.topMargin=dp(8);selectionParams.bottomMargin=dp(12);root.addView(selection,selectionParams);
  ScrollView scroll = new ScrollView(this);
  content = new LinearLayout(this);
  content.setOrientation(LinearLayout.VERTICAL);
  scroll.addView(content);
  root.addView(scroll, new LinearLayout.LayoutParams(-1, 0, 1));

 }

 private int dp(int n) { return Math.round(getResources().getDisplayMetrics().density * n); }

 private TextView text(String value, int size, int color) {
  TextView text = new TextView(this);
  text.setText(value);
  text.setTextSize(size);
  text.setTextColor(color);
  text.setPadding(dp(10), dp(8), dp(10), dp(8));
  return text;
 }

 private TextView button(String value, Runnable action) {return UiKit.command(this,value,action);}

 private void chooseStorage() {
  ArrayList<File> roots = MainActivity.storageRoots(this);
  String[] labels = new String[roots.size()];
  for (int i = 0; i < labels.length; i++) {
   labels[i] = i == 0 ? tr("Память телефона") : "SD / USB · " + roots.get(i).getName();
  }
  new GlDialog.Builder(this).setTitle(tr("Выбрать накопитель"))
          .setItems(labels, (dialog, index) -> scan(roots.get(index))).show();
 }

 private void scan(File folder) {
  cancel();
  current = folder;
  int scanId = generation;
  content.removeAllViews();
  content.addView(text(folder.getPath(), 13, Ui.colors.muted));
  TextView progress = text(tr("Считаем размеры файлов…"), 15, Ui.colors.text);
  content.addView(progress);
  ProgressBar spinner = new ProgressBar(this);
  content.addView(spinner, new LinearLayout.LayoutParams(dp(36), dp(36)));
  content.addView(button(tr("Остановить"), () -> {
   cancel();
   content.removeAllViews();
   content.addView(text(tr("Анализ остановлен"), 14, Ui.colors.muted));
   content.addView(button(tr("Повторить"), () -> scan(folder)));
  }));
  active = worker.submit(() -> {
   try {
    StorageAnalysis.Result result = StorageAnalysis.scan(folder,
            () -> generation != scanId || Thread.currentThread().isInterrupted(),
            count -> runOnUiThread(() -> {
             if (generation == scanId) progress.setText(tr("Обработано файлов") + " · " + count);
            }));
    runOnUiThread(() -> {
     if (generation == scanId && !isFinishing()) show(result);
    });
   } catch (Exception e) {
    runOnUiThread(() -> {
     if (generation != scanId || isFinishing()) return;
     content.removeAllViews();
     content.addView(text(Ui.error(e), 15, Ui.colors.text));
     content.addView(button(tr("Повторить"), () -> scan(folder)));
    });
   }
  });
 }

 private void show(StorageAnalysis.Result result) {
  content.removeAllViews();
  content.addView(text(current.getPath(), 13, Ui.colors.muted));
  content.addView(text(tr("Размер найденных файлов") + " · " + MainActivity.size(result.bytes), 18, Ui.colors.text));
  content.addView(text(tr("Файлов") + " · " + result.files + "   " + tr("Пропущено") + " · " + result.skipped,
          13, Ui.colors.muted));
  content.addView(text(tr("Учтены доступные файлы. Системные данные и недоступные папки могут занимать дополнительное место."),
          12, Ui.colors.muted));

  if (!result.kinds.isEmpty()) {
   content.addView(text(tr("По типам файлов"), 17, Ui.colors.text));
   List<Map.Entry<StorageAnalysis.Kind, Long>> types = new ArrayList<>(result.kinds.entrySet());
   types.sort(Map.Entry.<StorageAnalysis.Kind, Long>comparingByValue().reversed());
   for (Map.Entry<StorageAnalysis.Kind, Long> type : types) {
    double percent = result.bytes == 0 ? 0 : 100.0 * type.getValue() / result.bytes;
    content.addView(text(tr(type.getKey().label) + " · " + MainActivity.size(type.getValue()) + " · "
            + String.format(Ui.locale(), "%.1f%%", percent), 14, Ui.colors.text));
   }
  }
  addItems(tr("Крупнейшие папки"), result.folders, true);
  addItems(tr("Крупнейшие файлы"), result.largest, false);
 }

 private void addItems(String heading, List<StorageAnalysis.Item> items, boolean folders) {
  if (items.isEmpty()) return;
  content.addView(text(heading, 17, Ui.colors.text));
  for (StorageAnalysis.Item item : items.subList(0, Math.min(20, items.size()))) {
   content.addView(button(item.file.getName() + " · " + MainActivity.size(item.bytes), () -> {
    GlDialog.Builder dialog = new GlDialog.Builder(this).setTitle(item.file.getName()).setMessage(item.file.getPath())
            .setPositiveButton(tr("Открыть папку"), (d, which) ->
                    openFolder(folders ? item.file : item.file.getParentFile()));
    if (folders) dialog.setNeutralButton(tr("Анализировать папку"), (d, which) -> scan(item.file));
    dialog.setNegativeButton(tr("Закрыть"), null).show();
   }));
  }
 }

 private void openFolder(File folder) {
  if (folder != null) startActivity(new Intent(this, MainActivity.class).putExtra("analysis_folder", folder.getPath()));
 }

 private void cancel() {
  generation++;
  if (active != null) active.cancel(true);
 }

 @Override protected void onDestroy() {
  cancel();
  worker.shutdownNow();
  super.onDestroy();
 }
}
