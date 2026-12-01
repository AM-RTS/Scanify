package com.scanify.assist;

import android.content.ClipData;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.net.Uri;

import java.io.ByteArrayOutputStream;

final class CaptureFlow {
    static final String LENS_PACKAGE = "com.google.ar.lens";

    private CaptureFlow() {
    }

    static byte[] encodeScreenshot(Bitmap bitmap) {
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        if (!bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)) {
            return null;
        }
        return out.toByteArray();
    }

    static boolean isLensAvailable(Context context) {
        return context.getPackageManager().resolveActivity(lensIntent(),
                PackageManager.MATCH_DEFAULT_ONLY) != null;
    }

    static Intent lensIntent(Uri uri) {
        Intent send = lensIntent();
        send.putExtra(Intent.EXTRA_STREAM, uri);
        send.setClipData(ClipData.newRawUri("screenshot", uri));
        send.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        return send;
    }

    private static Intent lensIntent() {
        return new Intent(Intent.ACTION_SEND).setType("image/png").setPackage(LENS_PACKAGE);
    }
}
