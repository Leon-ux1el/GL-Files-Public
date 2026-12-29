package com.gl.files;

public final class NavigationHistoryTest {
    public static void main(String[] args) {
        NavigationHistory<String> history = new NavigationHistory<>();
        history.visit("home");
        history.visit("drive");
        String directory = history.back("folder");
        require(directory.equals("drive") && history.canGoForward(), "Back restores parent and enables forward");
        require(history.forward(directory).equals("folder") && !history.canGoForward(), "Forward restores child");
        require(history.back("folder").equals("drive"), "Forward keeps previous page");
        history.visit("drive");
        require(!history.canGoForward(), "New visit clears forward history");
        history.clear();
        require(!history.canGoBack() && !history.canGoForward(), "Home resets history");
        history.retreat("startup/folder");
        require(history.forward("startup").equals("startup/folder"), "Startup folder can be revisited after moving up");
        System.out.println("PASS navigation history: 6 checks");
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new AssertionError(message);
    }
}
