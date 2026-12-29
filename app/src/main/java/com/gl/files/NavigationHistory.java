package com.gl.files;

import java.util.ArrayDeque;

final class NavigationHistory<T> {
    private final ArrayDeque<T> back = new ArrayDeque<>();
    private final ArrayDeque<T> forward = new ArrayDeque<>();

    void visit(T current) {
        if (back.size() == 60) back.removeFirst();
        back.addLast(current);
        forward.clear();
    }

    boolean canGoBack() { return !back.isEmpty(); }
    boolean canGoForward() { return !forward.isEmpty(); }

    T back(T current) {
        retreat(current);
        return back.removeLast();
    }

    void retreat(T current) { forward.addLast(current); }

    T forward(T current) {
        back.addLast(current);
        return forward.removeLast();
    }

    void clear() {
        back.clear();
        forward.clear();
    }
}
