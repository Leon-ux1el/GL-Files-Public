package com.gl.files;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Intent;
import android.os.Bundle;
import android.os.SystemClock;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ListView;
import java.io.File;
import java.util.concurrent.atomic.AtomicInteger;

/** Device-side interaction regression using the real file adapter and Android ListView. */
public final class TapRegression extends Instrumentation {
    private MainActivity activity;
    private ListView list;
    private File fixture, folder, file;
    private final AtomicInteger taps = new AtomicInteger();
    private final AtomicInteger pressed = new AtomicInteger(-1);

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }

    @Override public void onStart() {
        Bundle result = new Bundle();
        int resultCode = Activity.RESULT_CANCELED;
        try {
            activity = (MainActivity) startActivitySync(new Intent(Intent.ACTION_MAIN)
                    .setClassName("com.gl.files", "com.gl.files.MainActivity")
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            fixture = new File(activity.getCacheDir(), "tap-regression-" + SystemClock.uptimeMillis());
            folder = new File(fixture, "Folder");
            file = new File(fixture, "Document.txt");
            check(folder.mkdirs(), "fixture folder");
            check(file.createNewFile(), "fixture file");
            runOnMainSync(() -> {
                ++activity.generation; // Ignore a listing that was pending when the fixture opened.
                activity.busy = false;
                activity.mode = "folder";
                activity.selected.clear();
                activity.files.clear(); activity.files.add(folder); activity.files.add(file);
                list = new ListView(activity);
                activity.list = list;
                list.setAdapter(activity.new FilesAdapter());
                list.setOnItemClickListener((parent, view, position, id) -> {
                    pressed.set(position); taps.incrementAndGet();
                });
                // Toggle is the production long-press behavior.
                list.setOnItemLongClickListener((parent, view, position, id) -> {
                    activity.toggle(activity.files.get(position)); return true;
                });
                activity.setContentView(list);
            });
            waitForIdleSync();
            tap(0, false);
            check(taps.get() == 1 && pressed.get() == 0, "folder row tap");
            tap(1, false);
            check(taps.get() == 2 && pressed.get() == 1, "file row tap");
            tap(1, true);
            check(taps.get() == 2, "overflow must not trigger row tap");
            runOnMainSync(() -> check(activity.selected.contains(file), "overflow action still runs"));
            sendKeyDownUpSync(KeyEvent.KEYCODE_BACK); waitForIdleSync();
            runOnMainSync(() -> { activity.selected.clear(); ((android.widget.BaseAdapter)list.getAdapter()).notifyDataSetChanged(); });
            waitForIdleSync();
            tap(0, false);
            check(taps.get() == 3 && pressed.get() == 0, "row tap after closing overflow");
            result.putString("stream", "PASS: folder tap, file tap, independent overflow, tap after menu\n");
            resultCode = Activity.RESULT_OK;
        } catch (Throwable error) {
            result.putString("stream", "FAIL: " + error + "\n");
        } finally {
            if (activity != null) runOnMainSync(() -> activity.finish());
            if (file != null) file.delete();
            if (folder != null) folder.delete();
            if (fixture != null) fixture.delete();
            finish(resultCode, result);
        }
    }

    private void tap(int position, boolean overflow) {
        final float[] point = new float[2];
        runOnMainSync(() -> {
            View row = list.getChildAt(position - list.getFirstVisiblePosition());
            check(row != null, "visible row " + position);
            View target = row;
            if (overflow) {
                ViewGroup content = (ViewGroup)((ViewGroup)row).getChildAt(0);
                target = content.getChildAt(content.getChildCount() - 1);
            }
            int[] location = new int[2]; target.getLocationOnScreen(location);
            point[0] = location[0] + target.getWidth() * (overflow ? .5f : .35f);
            point[1] = location[1] + target.getHeight() * .5f;
        });
        long down = SystemClock.uptimeMillis();
        MotionEvent first = MotionEvent.obtain(down, down, MotionEvent.ACTION_DOWN, point[0], point[1], 0);
        MotionEvent last = MotionEvent.obtain(down, down + 30, MotionEvent.ACTION_UP, point[0], point[1], 0);
        try { sendPointerSync(first); sendPointerSync(last); } finally { first.recycle(); last.recycle(); }
        // ListView may post the click after its pressed-state delay.
        runOnMainSync(() -> {});
        SystemClock.sleep(android.view.ViewConfiguration.getPressedStateDuration() + 80);
        waitForIdleSync();
    }

    private static void check(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
