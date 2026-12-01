package com.scanify.assist;

import android.app.Dialog;
import android.content.ActivityNotFoundException;
import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.ColorDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.service.voice.VoiceInteractionSession;
import android.util.Log;
import android.view.View;
import android.view.Window;
import android.view.WindowManager;
import android.widget.Toast;

/**
 * Receives the platform screenshot that the "Use screenshot" assist setting
 * allows, then opens Lens with it.
 */
public class ScanifySession extends VoiceInteractionSession {
    private static final String TAG = "Scanify";
    private static final long SCREENSHOT_TIMEOUT_MS = 1200;

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final Runnable timeoutRunnable = this::noScreenshot;
    private Object activeInvocation;
    private long shownAt;
    private boolean handled;

    ScanifySession(Context context) {
        super(context);
    }

    @Override
    public View onCreateContentView() {
        return new View(getContext());
    }

    @Override
    public void onShow(Bundle args, int showFlags) {
        super.onShow(args, showFlags);
        Log.i(TAG, "voice session shown, flags=" + showFlags);
        shownAt = SystemClock.uptimeMillis();
        activeInvocation = new Object();
        handled = false;
        handler.removeCallbacks(timeoutRunnable);
        makeWindowInvisible();

        if ((showFlags & SHOW_WITH_SCREENSHOT) == 0) {
            Log.w(TAG, "system screenshot was not requested");
            noScreenshot();
        } else if (!CaptureFlow.isLensAvailable(getContext())) {
            fail(R.string.lens_unavailable);
        } else {
            handler.postDelayed(timeoutRunnable, SCREENSHOT_TIMEOUT_MS);
        }
    }

    @Override
    public void onHandleScreenshot(Bitmap screenshot) {
        long shotAt = SystemClock.uptimeMillis();
        Log.i(TAG, "onHandleScreenshot: "
                + (screenshot == null ? "null" : screenshot.getWidth() + "x" + screenshot.getHeight())
                + " (+" + (shotAt - shownAt) + "ms)");

        if (activeInvocation == null || handled) {
            if (screenshot != null) {
                screenshot.recycle();
            }
            return;
        }
        if (screenshot == null) {
            noScreenshot();
            return;
        }

        handled = true;
        handler.removeCallbacks(timeoutRunnable);

        Object invocation = activeInvocation;
        new Thread(() -> {
            byte[] png = encodeAndRecycle(screenshot);
            long encodeTime = SystemClock.uptimeMillis() - shotAt;
            handler.post(() -> onEncoded(invocation, png, encodeTime));
        }, "scanify-encode").start();
    }

    private byte[] encodeAndRecycle(Bitmap screenshot) {
        try {
            return CaptureFlow.encodeScreenshot(screenshot);
        } catch (RuntimeException e) {
            Log.w(TAG, "Screenshot encoding failed", e);
            return null;
        } finally {
            screenshot.recycle();
        }
    }

    private void onEncoded(Object invocation, byte[] png, long encodeTime) {
        if (invocation != activeInvocation) {
            return;
        }
        if (png == null) {
            fail(R.string.encode_failed);
            return;
        }

        Log.i(TAG, "screenshot encoded in " + encodeTime + "ms");
        launchLens(ScreenshotProvider.publish(getContext(), png));
    }

    @Override
    public void onHide() {
        invalidateCapture();
        super.onHide();
    }

    @Override
    public void onDestroy() {
        invalidateCapture();
        super.onDestroy();
    }

    private void invalidateCapture() {
        activeInvocation = null;
        handler.removeCallbacks(timeoutRunnable);
    }

    private void launchLens(Uri uri) {
        try {
            startAssistantActivity(CaptureFlow.lensIntent(uri));
        } catch (ActivityNotFoundException e) {
            ScreenshotProvider.release(getContext(), uri);
            fail(R.string.lens_unavailable);
            return;
        } catch (RuntimeException e) {
            ScreenshotProvider.release(getContext(), uri);
            Log.w(TAG, "Lens launch failed", e);
            fail(R.string.share_failed);
            return;
        }
        invalidateCapture();
        finish();
    }

    private void noScreenshot() {
        if (activeInvocation == null || handled) {
            return;
        }
        Log.i(TAG, "no system screenshot");
        fail(R.string.voice_no_screenshot);
    }

    private void fail(int message) {
        Toast.makeText(getContext(), message, Toast.LENGTH_LONG).show();
        invalidateCapture();
        finish();
    }

    private void makeWindowInvisible() {
        try {
            Dialog dialog = getWindow();
            if (dialog == null) {
                return;
            }
            Window window = dialog.getWindow();
            if (window == null) {
                return;
            }
            window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
            WindowManager.LayoutParams params = window.getAttributes();
            params.dimAmount = 0f;
            params.flags &= ~WindowManager.LayoutParams.FLAG_DIM_BEHIND;
            window.setAttributes(params);
        } catch (RuntimeException ignored) {
            // A transparent session window is cosmetic; never let it break capture.
        }
    }
}
