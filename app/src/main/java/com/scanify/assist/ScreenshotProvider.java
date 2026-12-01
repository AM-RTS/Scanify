package com.scanify.assist;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.content.Intent;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.OpenableColumns;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.List;
import java.util.UUID;

/**
 * Read-only provider for short-lived captures. Each open gets a fresh pipe so
 * Lens can read the same capture more than once.
 */
public class ScreenshotProvider extends ContentProvider {
    private static final String AUTHORITY = "com.scanify.assist.screenshots";
    private static final String FILE_NAME = "screen.png";

    private static final ScreenshotStore CAPTURES = new ScreenshotStore();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());

    private static Uri uriFor(String id) {
        return new Uri.Builder()
                .scheme("content")
                .authority(AUTHORITY)
                .appendPath(id)
                .appendPath(FILE_NAME)
                .build();
    }

    static Uri publish(Context context, byte[] png) {
        Context app = context.getApplicationContext();
        String id = UUID.randomUUID().toString();
        Uri uri = uriFor(id);
        String evicted = CAPTURES.put(id, png, SystemClock.elapsedRealtime());
        if (evicted != null) {
            app.revokeUriPermission(uriFor(evicted), Intent.FLAG_GRANT_READ_URI_PERMISSION);
        }
        MAIN.postDelayed(() -> release(app, uri), ScreenshotStore.RETENTION_MS);
        return uri;
    }

    static void release(Context context, Uri uri) {
        CAPTURES.remove(captureId(uri));
        context.revokeUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        byte[] png = captureBytes(uri);
        String[] columns = projection != null
                ? projection
                : new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE};
        MatrixCursor cursor = new MatrixCursor(columns, 1);
        if (png == null) {
            return cursor;
        }
        Object[] row = new Object[columns.length];
        for (int i = 0; i < columns.length; i++) {
            if (OpenableColumns.DISPLAY_NAME.equals(columns[i])) {
                row[i] = FILE_NAME;
            } else if (OpenableColumns.SIZE.equals(columns[i])) {
                row[i] = png.length;
            }
        }
        cursor.addRow(row);
        return cursor;
    }

    @Override
    public String getType(Uri uri) {
        captureId(uri);
        return "image/png";
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException();
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!"r".equals(mode)) {
            throw new FileNotFoundException("Read-only provider");
        }
        byte[] png = captureBytes(uri);
        if (png == null) {
            throw new FileNotFoundException("Screenshot unavailable or expired");
        }

        try {
            ParcelFileDescriptor[] pipe = ParcelFileDescriptor.createPipe();
            Thread writer = new Thread(() -> {
                try (ParcelFileDescriptor.AutoCloseOutputStream out =
                             new ParcelFileDescriptor.AutoCloseOutputStream(pipe[1])) {
                    out.write(png);
                } catch (IOException ignored) {
                    // Lens closed the stream early.
                }
            }, "scanify-pipe");
            writer.setDaemon(true);
            writer.start();
            return pipe[0];
        } catch (IOException e) {
            throw new FileNotFoundException("Could not create pipe: " + e);
        }
    }

    private static byte[] captureBytes(Uri uri) {
        return CAPTURES.get(captureId(uri), SystemClock.elapsedRealtime());
    }

    private static String captureId(Uri uri) {
        List<String> path = uri.getPathSegments();
        if (!"content".equals(uri.getScheme()) || !AUTHORITY.equals(uri.getAuthority())
                || path.size() != 2 || !FILE_NAME.equals(path.get(1))) {
            throw new IllegalArgumentException("Unknown URI: " + uri);
        }
        return path.get(0);
    }
}
