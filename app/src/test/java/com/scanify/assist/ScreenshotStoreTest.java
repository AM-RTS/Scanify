package com.scanify.assist;

import org.junit.Test;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;

public class ScreenshotStoreTest {
    private final ScreenshotStore store = new ScreenshotStore();

    @Test
    public void eachCaptureKeepsItsOwnBytesAcrossRepeatedReads() {
        byte[] first = {1, 2};
        byte[] second = {3, 4};

        store.put("first", first, 0);
        assertArrayEquals(first, store.get("first", 1));
        store.put("second", second, 2);

        assertArrayEquals(first, store.get("first", 3));
        assertArrayEquals(second, store.get("second", 3));
        assertNull(store.get("unknown", 3));
    }

    @Test
    public void expiryIsPerCaptureAndReadsDoNotRenewIt() {
        byte[] first = {1};
        byte[] second = {2};
        long expiry = ScreenshotStore.RETENTION_MS;
        store.put("first", first, 0);
        store.put("second", second, 10);

        assertArrayEquals(first, store.get("first", expiry - 1));
        assertNull(store.get("first", expiry));
        store.remove("first");
        assertArrayEquals(second, store.get("second", expiry));
    }

    @Test
    public void retainsOnlyTheTwoMostRecentCaptures() {
        byte[] second = {2};
        byte[] third = {3};
        store.put("first", new byte[]{1}, 0);
        store.put("second", second, 1);

        assertEquals("first", store.put("third", third, 2));
        assertNull(store.get("first", 3));
        assertArrayEquals(second, store.get("second", 3));
        assertArrayEquals(third, store.get("third", 3));
    }
}
