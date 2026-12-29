package com.gl.files;

import java.util.Locale;

/** Semantic keys stay stable when a menu is translated or a choice is marked as selected. */
final class MenuIcons {
    static String kind(String label) {
        String n = label.toLowerCase(Locale.ROOT).replace("✓", "").trim();
        if (has(n, "о приложении", "about", "свойств", "properties", "лиценз", "license", "формат", "format")) return "info";
        if (has(n, "тема", "theme", "тёмная", "темная", "светлая", "dark", "light")) return "theme";
        if (has(n, "язык", "language", "русский", "english")) return "language";
        if (has(n, "уведомлен", "notification")) return "notifications";
        if (has(n, "управлен", "controls")) return "controls";
        if (has(n, "размер строк", "row size", "compact", "компакт", "обычн", "normal", "крупн", "large rows")) return "layout";
        if (has(n, "настройк", "settings")) return "settings";
        if (n.equals("на главную") || n.equals("home")) return "home";
        if (has(n, "свернуть раздел", "collapse sections")) return "chevron-up";
        if (has(n, "показать раздел", "show sections")) return "chevron-down";
        if (has(n, "скрытые", "hidden")) return "hidden";
        if (has(n, "выделить", "select all")) return "select-all";
        if (has(n, "новая папка", "создать папку", "new folder", "create folder")) return "new-folder";
        if (has(n, "переимен", "rename")) return "rename";
        if (has(n, "восстанов", "restore", "обнов", "refresh", "повторить", "retry")) return "refresh";
        if (has(n, "копир", "copy", "вставить", "paste")) return "copy";
        if (has(n, "перемест", "перенести", "move", "cut")) return "move";
        if (has(n, "удал", "корзин", "delete", "trash")) return "Корзина";
        if (has(n, "избран", "favorite", "favourite", "bookmark")) return "Избранное";
        if (has(n, "поиск", "найти", "search", "find")) return "Поиск";
        if (has(n, "анализ", "analysis", "analyz")) return "analysis";
        if (has(n, "архив", "archive", "zip", "7z", "резерв", "backup")) return "Архивы";
        if (n.startsWith("sftp")) return "remote-sftp";
        if (n.startsWith("ftp")) return "remote-ftp";
        if (n.startsWith("smb")) return "remote-smb";
        if (n.startsWith("webdav")) return "remote-dav";
        if (has(n, "облак", "cloud")) return "Облака";
        if (has(n, "локальная сеть", "local network", "компьютер", "computer", "сеть", "network")) return "Сеть";
        if (has(n, "подел", "share")) return "share";
        if (has(n, "новые", "дате", "recent", "date", "newest")) return "Новые файлы";
        if (has(n, "больш", "размер", "largest", "size")) return "Большие файлы";
        if (has(n, "сортир", "sort")) return "sort";
        if (has(n, "apk", "установ", "install")) return "APK-файлы";
        if (has(n, "открыть с помощью", "open with", "приложен", "application", "apps")) return "Приложения";
        if (has(n, "папк", "folder", "главн", "home") || n.startsWith("/")) return "folder";
        if (has(n, "назад", "back")) return "back";
        return "file";
    }

    private static boolean has(String value, String... parts) {
        for (String part : parts) if (value.contains(part)) return true;
        return false;
    }
}
