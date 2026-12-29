package com.gl.files;

import static com.gl.files.Ui.tr;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.res.Configuration;
import android.net.Uri;
import android.os.Bundle;
import android.provider.Settings;
import android.view.View;

public abstract class ThemedActivity extends Activity {
    private static final int APK_SOURCE_SETTINGS = 190;
    private static final String PENDING_APK = "pending_apk";
    private Uri pendingApk;

    @Override protected void attachBaseContext(Context base) {
        Configuration config = new Configuration(base.getResources().getConfiguration());
        config.setLocale(Ui.locale());
        super.attachBaseContext(base.createConfigurationContext(config));
    }

    @Override protected void onCreate(Bundle saved) {
        setTheme(Ui.colors.light ? R.style.AppThemeLight : R.style.AppTheme);
        super.onCreate(saved);
        if (saved != null) pendingApk = saved.getParcelable(PENDING_APK);
        getWindow().setStatusBarColor(Ui.colors.background);
        getWindow().setNavigationBarColor(Ui.colors.background);
        getWindow().getDecorView().setSystemUiVisibility(Ui.colors.light
                ? View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR | View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR : 0);
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putParcelable(PENDING_APK, pendingApk);
    }

    final void installApk(Uri apk) {
        if (getPackageManager().canRequestPackageInstalls()) {
            openPackageInstaller(apk);
            return;
        }
        new GlDialog.Builder(this).setTitle(tr("Установка APK"))
                .setMessage(tr("Разреши установку из этого источника для GL Files. После возвращения Android предложит подтвердить установку."))
                .setPositiveButton(tr("Настройки"), (dialog, which) -> {
                    Intent settings = new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                            Uri.fromParts("package", getPackageName(), null));
                    pendingApk = apk;
                    try {
                        startActivityForResult(settings, APK_SOURCE_SETTINGS);
                    } catch (ActivityNotFoundException | SecurityException error) {
                        pendingApk = null;
                        apkMessage("Не удалось открыть системные настройки установки.");
                    }
                })
                .setNegativeButton(tr("Отмена"), null).show();
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (request != APK_SOURCE_SETTINGS || pendingApk == null) return;
        Uri apk = pendingApk;
        pendingApk = null;
        if (getPackageManager().canRequestPackageInstalls()) openPackageInstaller(apk);
    }

    private void openPackageInstaller(Uri apk) {
        Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(apk, ShareProvider.APK_MIME)
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("APK", apk));
        int flags = PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY;
        for (ResolveInfo match : getPackageManager().queryIntentActivities(intent, flags)) {
            if (match.activityInfo == null || !match.activityInfo.exported) continue;
            intent.setClassName(match.activityInfo.packageName, match.activityInfo.name);
            try {
                startActivity(intent);
                return;
            } catch (ActivityNotFoundException ignored) {
                // The installer may have been disabled after the query.
            } catch (SecurityException error) {
                apkMessage("Android не разрешил передать APK установщику. Проверь доступ к файлу и разрешение на установку.");
                return;
            }
        }
        apkMessage("Системный установщик пакетов Android недоступен. Проверь, включён ли он в списке системных приложений.");
    }

    private void apkMessage(String message) {
        new GlDialog.Builder(this).setTitle(tr("Установка APK")).setMessage(tr(message))
                .setPositiveButton(tr("Понятно"), null).show();
    }
}
