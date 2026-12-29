package com.gl.files;

import android.app.Application;
import android.content.Context;
import android.content.SharedPreferences;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

public final class Ui extends Application {
    static final class Palette {
        final boolean light;
        final int background, surface, text, muted, accent, link, selected, error, highlight;

        Palette(boolean light, int background, int surface, int text, int muted, int accent,
                int link, int selected, int error, int highlight) {
            this.light = light;
            this.background = background;
            this.surface = surface;
            this.text = text;
            this.muted = muted;
            this.accent = accent;
            this.link = link;
            this.selected = selected;
            this.error = error;
            this.highlight = highlight;
        }

        int icon(int color) {
            return light ? android.graphics.Color.rgb(
                    (int) (android.graphics.Color.red(color) * .59),
                    (int) (android.graphics.Color.green(color) * .59),
                    (int) (android.graphics.Color.blue(color) * .59)) : color;
        }
    }

    private static final Palette DARK = new Palette(false, 0xff000000, 0xff080808, 0xffeef5fa,
            0xff91a2b4, 0xff63a6ff, 0xffb6d7ff, 0xff102921, 0xffffb383, 0xff345d8d);
    private static final Palette LIGHT = new Palette(true, 0xffe2eaf4, 0xffffffff, 0xff152538,
            0xff496178, 0xff1759ab, 0xff1a4f8e, 0xffd9efe7, 0xff9a3718, 0xffb6d7ff);

    static volatile Palette colors = DARK;
    private static volatile Locale locale = Locale.forLanguageTag("ru");
    private static JSONObject english = new JSONObject();

    @Override public void onCreate() {
        super.onCreate();
        try (InputStream in = getAssets().open("english.json");
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            int count;
            while ((count = in.read(buffer)) != -1) out.write(buffer, 0, count);
            english = new JSONObject(new String(out.toByteArray(), StandardCharsets.UTF_8));
        } catch (Exception e) {
            android.util.Log.e("GL Files", "Cannot load English strings", e);
        }
        readSettings(this);
    }

    static SharedPreferences settings(Context context) {
        return context.getSharedPreferences("glfiles", MODE_PRIVATE);
    }

    static void readSettings(Context context) {
        SharedPreferences prefs = settings(context);
        colors = prefs.getBoolean("light_theme", false) ? LIGHT : DARK;
        locale = Locale.forLanguageTag(prefs.getBoolean("english_ui", false) ? "en" : "ru");
    }

    static Locale locale() { return locale; }
    static boolean isEnglish() { return "en".equals(locale.getLanguage()); }

    static String tr(String text) {
        return isEnglish() ? english.optString(text, text) : text;
    }

    static String[] labels(String[] keys) {
        String[] labels = new String[keys.length];
        for (int i = 0; i < keys.length; i++) labels[i] = tr(keys[i]);
        return labels;
    }

    static String error(Throwable error) {
        String message = error.getMessage();
        if (message == null) return error.getClass().getSimpleName();
        return errorText(message);
    }

    static String errorText(String message) {
        if (!isEnglish() || message == null) return message;
        if (english.has(message)) return tr(message);
        int separator = message.indexOf(": ");
        while (separator >= 0) {
            String prefix = message.substring(0, separator + 2);
            if (english.has(prefix)) return tr(prefix) + message.substring(separator + 2);
            separator = message.indexOf(": ", separator + 2);
        }
        return message;
    }
}
