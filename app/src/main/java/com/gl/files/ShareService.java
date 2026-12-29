package com.gl.files;

import static com.gl.files.Ui.tr;
import android.app.*;
import android.content.*;
import android.os.*;
import java.io.*;
import java.security.SecureRandom;
import java.util.LinkedHashMap;
import java.util.Locale;

public class ShareService extends Service {
 static final class Session {
  final String url, folder, password;
  final int port;
  final boolean hidden, random;

  Session(String url, String folder, String password, int port, boolean hidden, boolean random) {
   this.url = url;
   this.folder = folder;
   this.password = password;
   this.port = port;
   this.hidden = hidden;
   this.random = random;
  }
 }

 static volatile Session session;
 static volatile String error = "";
 private final Handler handler = new Handler(Looper.getMainLooper());
 private LanHttpServer server;
 private final LinkedHashMap<Send, SendState> sends = new LinkedHashMap<>();
 private boolean stopped;

 private static final class SendState {
  final String name;
  final long total, bytes;

  SendState(String name, long total, long bytes) {
   this.name = name;
   this.total = total;
   this.bytes = bytes;
  }
 }

 private final class Send implements LanHttpServer.FileSend {
  final String name;
  final long total;
  long bytes, lastUpdate;

  Send(File file, long total) {
   name = file.getName();
   this.total = total;
   publish();
  }

  @Override public void written(long count) {
   bytes += count;
   if (SystemClock.elapsedRealtime() - lastUpdate >= 500) publish();
  }

  private void publish() {
   lastUpdate = SystemClock.elapsedRealtime();
   SendState state = new SendState(name, total, bytes);
   handler.post(() -> {
    if (stopped) return;
    sends.put(this, state);
    if (sends.keySet().iterator().next() == this) updateNotification();
   });
  }

  @Override public void finished() {
   handler.post(() -> {
    if (stopped) return;
    sends.remove(this);
    updateNotification();
   });
  }
 }

 private void updateNotification() {
  try {
   getSystemService(NotificationManager.class).notify(7, notification());
  } catch (SecurityException ignored) {}
 }

 @Override public IBinder onBind(Intent intent) { return null; }

 static boolean validPassword(String password) {
  return password != null && password.length() >= 6 && password.length() <= 64
          && password.chars().noneMatch(Character::isISOControl);
 }

 @Override public int onStartCommand(Intent intent, int flags, int id) {
  if (intent == null || "stop".equals(intent.getAction())) {
   stopSelf();
   return START_NOT_STICKY;
  }
  if (server != null) return START_NOT_STICKY;
  startForeground(7, notification());
  try {
   NetworkActivity.Lan lan = NetworkActivity.lan(this);
   if (lan == null) throw new IOException(tr("Нет подключения Wi-Fi / Ethernet"));
   int port = intent.getIntExtra("port", 3790);
   String password = intent.getStringExtra("password");
   boolean hidden = intent.getBooleanExtra("hidden", false);
   if (port < 1 || port > 65535) throw new IOException(tr("Порт от 1 до 65535"));
   if (!validPassword(password)) throw new IOException(tr("Пароль должен содержать от 6 до 64 символов"));
   File folder = new File(intent.getStringExtra("folder")).getCanonicalFile();
   boolean allowed = false;
   for (File root : MainActivity.storageRoots(this)) {
    if (FileOps.inside(folder, root)) { allowed = true; break; }
   }
   if (!allowed || !folder.isDirectory() || !folder.canRead()) throw new IOException(tr("Недоступная папка"));
   byte[] random = new byte[16];
   new SecureRandom().nextBytes(random);
   StringBuilder token = new StringBuilder();
   for (byte value : random) token.append(String.format(Locale.ROOT, "%02x", value & 255));
   server = new LanHttpServer(folder, lan.ip, port, token.toString(), password, hidden,
           TransferService.enabled(this) ? Send::new : null);
   session = new Session("http://" + lan.ip + ":" + server.port() + "/" + token + "/",
           folder.getPath(), password, server.port(), hidden, intent.getBooleanExtra("random", true));
   error = "";
   new Thread(server::run, "gl-lan-share").start();
   handler.postDelayed(this::stopSelf, 3600000);
  } catch (java.net.BindException e) {
   error = tr("Порт занят или недоступен. Попробуй другой.");
   stopSelf();
  } catch (Exception e) {
   error = Ui.error(e);
   stopSelf();
  }
  return START_NOT_STICKY;
 }

 private Notification notification() {
  NotificationManager manager = getSystemService(NotificationManager.class);
  manager.createNotificationChannel(new NotificationChannel("glshare",
          tr("Доступ из сети"), NotificationManager.IMPORTANCE_LOW));
  PendingIntent stop = PendingIntent.getService(this, 4, new Intent(this, ShareService.class).setAction("stop"),
          PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent open = PendingIntent.getActivity(this, 5, new Intent(this, ShareActivity.class),
          PendingIntent.FLAG_IMMUTABLE | PendingIntent.FLAG_UPDATE_CURRENT);
  Notification.Builder builder = new Notification.Builder(this, "glshare").setSmallIcon(R.drawable.kali_transfer)
          .setContentTitle(tr("Доступ из сети")).setContentText(tr("Только выбранная папка · автоматически до 1 часа"))
          .setVisibility(Notification.VISIBILITY_PRIVATE).setOnlyAlertOnce(true)
          .setContentIntent(open).setOngoing(true)
          .addAction(new Notification.Action.Builder(null, tr("Остановить"), stop).build());
  if (!sends.isEmpty()) {
   SendState send = sends.values().iterator().next();
   int progress = TransferIO.percent(send.bytes, send.total);
   builder.setContentTitle(tr("Отправка на компьютер"))
           .setContentText(send.name + " · " + MainActivity.size(send.bytes) + " / " + MainActivity.size(send.total))
           .setProgress(100, Math.max(0, progress), progress < 0);
  }
  return builder.build();
 }

 @Override public void onDestroy() {
  stopped = true;
  if (server != null) server.close();
  handler.removeCallbacksAndMessages(null);
  session = null;
  stopForeground(true);
  super.onDestroy();
 }
}
