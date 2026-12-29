package com.gl.files;

public final class MenuIconsTest {
    public static void main(String[] args) {
        String[][] pairs = {
            {"Настройки", "settings"}, {"Settings", "settings"},
            {"✓  На главную", "home"}, {"✓  Home", "home"},
            {"О приложении", "info"}, {"About", "info"}, {"Properties", "info"},
            {"Тема · Тёмная", "theme"}, {"Theme · Light", "theme"},
            {"✓  English", "language"}, {"Язык · Русский", "language"},
            {"Управление и уведомления", "notifications"}, {"Controls and notifications", "notifications"},
            {"Размер строк · Компактные", "layout"}, {"Row size · Compact", "layout"},
            {"Новая папка", "new-folder"}, {"New folder", "new-folder"},
            {"Select all", "select-all"}, {"Выделить всё", "select-all"},
            {"Показать скрытые файлы", "hidden"}, {"Show hidden files", "hidden"},
            {"Переименовать", "rename"}, {"Rename", "rename"},
            {"Копировать", "copy"}, {"Copy", "copy"}, {"Move", "move"},
            {"В корзину", "Корзина"}, {"Delete permanently", "Корзина"},
            {"В избранное / убрать", "Избранное"}, {"Favorites", "Избранное"},
            {"Обновить", "refresh"}, {"Refresh", "refresh"}, {"Restore", "refresh"},
            {"Свойства", "info"}, {"Create archive", "Архивы"},
            {"SMB — папки Windows / NAS", "remote-smb"}, {"SFTP", "remote-sftp"},
            {"FTP", "remote-ftp"}, {"FTPS (TLS)", "remote-ftp"}, {"WebDAV HTTPS", "remote-dav"},
            {"Local network", "Сеть"}, {"Clouds", "Облака"},
            {"Поделиться", "share"}, {"Share", "share"},
            {"Поиск", "Поиск"}, {"Search", "Поиск"},
            {"Сортировка", "sort"}, {"Sort", "sort"},
            {"Открыть с помощью", "Приложения"}, {"Open with", "Приложения"},
            {"/storage/emulated/0", "folder"}, {"My_document.txt", "file"},
            {"Свернуть разделы", "chevron-up"}, {"Show sections", "chevron-down"}
        };
        for (String[] pair : pairs) {
            String actual = MenuIcons.kind(pair[0]);
            if (!actual.equals(pair[1])) throw new AssertionError(pair[0] + ": " + actual + " != " + pair[1]);
        }
        System.out.println("PASS menu icons: " + pairs.length + " checks");
    }
}
