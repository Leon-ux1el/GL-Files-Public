package com.gl.files;

import static com.gl.files.Ui.tr;

import android.content.Intent;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.Process;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import android.widget.Toast;
import java.util.Locale;

public final class OpenFileActivity extends ThemedActivity {
    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        Intent request = getIntent();
        Uri uri = request.getData();
        if (!Intent.ACTION_VIEW.equals(request.getAction()) || uri == null
                || !"content".equals(uri.getScheme())) {
            finish();
            return;
        }
        try {
            if (checkUriPermission(uri, Process.myPid(), Process.myUid(),
                            Intent.FLAG_GRANT_READ_URI_PERMISSION) != PackageManager.PERMISSION_GRANTED) {
                throw new SecurityException();
            }
            String name = displayName(uri);
            String mime = request.getType();
            if (mime == null) mime = getContentResolver().getType(uri);
            if (!supports(name)) {
                String extension = extensionFor(mime);
                if (extension != null) name += "." + extension;
            }
            Class<?> viewer = ArchiveActivity.supports(name) ? ArchiveActivity.class : ReaderActivity.class;
            if (!supports(name)) {
                Toast.makeText(this, tr("GL Files не поддерживает этот формат."), Toast.LENGTH_LONG).show();
            } else {
                startActivity(new Intent(this, viewer).setDataAndType(uri, mime)
                        .putExtra("name", name).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
            }
        } catch (SecurityException error) {
            Toast.makeText(this, tr("Нет доступа к выбранному файлу."), Toast.LENGTH_LONG).show();
        }
        finish();
    }

    private String displayName(Uri uri) {
        try (Cursor cursor = getContentResolver().query(uri,
                new String[]{OpenableColumns.DISPLAY_NAME}, null, null, null)) {
            if (cursor != null && cursor.moveToFirst() && cursor.getColumnCount() > 0) {
                String name = cursor.getString(0);
                if (name != null && !name.trim().isEmpty()) return name;
            }
        } catch (IllegalArgumentException | UnsupportedOperationException ignored) {}
        String name = uri.getLastPathSegment();
        return name == null || name.isEmpty() ? tr("Файл") : name;
    }

    private static boolean supports(String name) {
        return ArchiveActivity.supports(name) || ReaderActivity.supports(name);
    }

    private static String extensionFor(String mime) {
        if (mime == null) return null;
        String normalized = mime.split(";", 2)[0].trim().toLowerCase(Locale.ROOT);
        switch (normalized) {
            case "application/x-zip-compressed": return "zip";
            case "application/x-rar-compressed": case "application/vnd.rar": return "rar";
            case "application/x-gzip": return "gz";
            case "application/x-bzip2": return "bz2";
            case "application/json": return "json";
            case "application/xml": return "xml";
            default:
                String extension = MimeTypeMap.getSingleton().getExtensionFromMimeType(normalized);
                if (extension != null && supports("file." + extension)) return extension;
                return normalized.startsWith("text/") ? "txt" : null;
        }
    }
}
