package com.gl.files;

import static com.gl.files.Ui.tr;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.*;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

public final class TransferService extends Service {
    static final String PREFERENCE = "background_transfers";
    private static final String CHANNEL = "gl_transfers";
    private static final int ACTIVE_NOTIFICATION = 81;
    private static final AtomicInteger ids = new AtomicInteger(1000);
    // Accessed on the main thread by the activities and the service.
    private static final Map<Integer, Job> pending = new HashMap<>();

    interface Work { String run(Progress progress) throws Exception; }

    static final class Progress {
        private final TransferService service;
        private long lastUpdate = -500;

        Progress(TransferService service) { this.service = service; }

        void update(int percent, String detail) { update(percent, () -> detail); }

        void update(int percent, Supplier<String> detail) {
            if (service == null) return;
            long now = SystemClock.elapsedRealtime();
            if (now - lastUpdate < 500) return;
            lastUpdate = now;
            String message = detail.get();
            service.main.post(() -> service.update(percent, message));
        }
    }

    private static final class Job {
        final int id;
        final String title, detail;
        final Work work;

        Job(int id, String title, String detail, Work work) {
            this.id = id;
            this.title = title;
            this.detail = detail;
            this.work = work;
        }
    }

    static boolean enabled(Context context) {
        return Ui.settings(context).getBoolean(PREFERENCE, true);
    }

    static void requestNotificationPermission(Activity activity, boolean explicit) {
        if (Build.VERSION.SDK_INT < 33 ||
                activity.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED) return;
        android.content.SharedPreferences prefs = Ui.settings(activity);
        if (!explicit && prefs.getBoolean("asked_transfer_notifications", false)) return;
        prefs.edit().putBoolean("asked_transfer_notifications", true).apply();
        activity.requestPermissions(new String[]{Manifest.permission.POST_NOTIFICATIONS}, 81);
    }

    static void submit(Activity activity, Executor fallback, String title, String detail, Work work) {
        if (enabled(activity)) {
            int id = ids.incrementAndGet();
            pending.put(id, new Job(id, title, detail, work));
            try {
                activity.startForegroundService(new Intent(activity, TransferService.class).putExtra("job", id));
            } catch (IllegalStateException | SecurityException error) {
                pending.remove(id);
            }
            if (pending.containsKey(id)) {
                requestNotificationPermission(activity, false);
                return;
            }
        }
        fallback.execute(() -> {
            try {
                work.run(new Progress(null));
            } catch (Exception error) {
                android.util.Log.e("GL Files", "Transfer failed", error);
            }
        });
    }

    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final ArrayDeque<Job> queue = new ArrayDeque<>();
    private NotificationManager notifications;
    private Job active;
    private int lastStartId;
    private boolean destroyed;

    @Override public void onCreate() {
        super.onCreate();
        notifications = getSystemService(NotificationManager.class);
        notifications.createNotificationChannel(new NotificationChannel(CHANNEL,
                tr("Передача файлов"), NotificationManager.IMPORTANCE_LOW));
    }

    @Override public IBinder onBind(Intent intent) { return null; }

    @Override public int onStartCommand(Intent intent, int flags, int startId) {
        lastStartId = startId;
        Job job = intent == null ? null : pending.remove(intent.getIntExtra("job", -1));
        if (job != null) queue.add(job);
        if (active == null) startNext();
        return START_NOT_STICKY;
    }

    private void startNext() {
        active = queue.poll();
        if (active == null) {
            stopForeground(STOP_FOREGROUND_REMOVE);
            stopSelfResult(lastStartId);
            return;
        }
        Job job = active;
        startForeground(ACTIVE_NOTIFICATION, notification(job.title, job.detail, -1, true));
        worker.execute(() -> {
            String error;
            try {
                error = job.work.run(new Progress(this));
            } catch (Exception failure) {
                error = Ui.error(failure);
            }
            String result = error;
            main.post(() -> {
                if (destroyed) return;
                startNext();
                notifySafely(job.id, notification(tr(result == null ? "Передача завершена" : "Передача с ошибками"),
                        result == null ? job.detail : result, 0, false));
            });
        });
    }

    private void update(int percent, String detail) {
        if (!destroyed && active != null) {
            notifySafely(ACTIVE_NOTIFICATION, notification(active.title, detail, percent, true));
        }
    }

    private void notifySafely(int id, Notification notification) {
        try {
            notifications.notify(id, notification);
        } catch (SecurityException ignored) {}
    }

    private Notification notification(String title, String detail, int percent, boolean ongoing) {
        Intent launch = getPackageManager().getLaunchIntentForPackage(getPackageName());
        PendingIntent open = PendingIntent.getActivity(this, 81, launch, PendingIntent.FLAG_IMMUTABLE);
        Notification.Builder builder = new Notification.Builder(this, CHANNEL)
                .setSmallIcon(R.drawable.kali_transfer)
                .setContentTitle(title).setContentText(detail).setContentIntent(open)
                .setStyle(new Notification.BigTextStyle().bigText(detail))
                .setVisibility(Notification.VISIBILITY_PRIVATE)
                .setOnlyAlertOnce(true).setOngoing(ongoing).setAutoCancel(!ongoing);
        if (ongoing) {
            builder.setProgress(100, Math.max(0, percent), percent < 0);
            if (Build.VERSION.SDK_INT >= 31) {
                builder.setForegroundServiceBehavior(Notification.FOREGROUND_SERVICE_IMMEDIATE);
            }
        }
        return builder.build();
    }

    @Override public void onDestroy() {
        destroyed = true;
        worker.shutdown();
        super.onDestroy();
    }
}
