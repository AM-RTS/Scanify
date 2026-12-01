package com.scanify.assist;

import java.util.LinkedHashMap;

final class ScreenshotStore {
    static final long RETENTION_MS = 60_000;
    private static final int MAX_CAPTURES = 2;

    private final LinkedHashMap<String, Capture> captures = new LinkedHashMap<>();

    synchronized String put(String id, byte[] png, long now) {
        captures.put(id, new Capture(png, now + RETENTION_MS));
        if (captures.size() <= MAX_CAPTURES) {
            return null;
        }
        String oldest = captures.keySet().iterator().next();
        captures.remove(oldest);
        return oldest;
    }

    synchronized byte[] get(String id, long now) {
        Capture capture = captures.get(id);
        return capture != null && now < capture.expiresAt() ? capture.png() : null;
    }

    synchronized void remove(String id) {
        captures.remove(id);
    }

    private record Capture(byte[] png, long expiresAt) {}
}
