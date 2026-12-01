package com.scanify.assist;

import android.content.ComponentName;
import android.content.Context;
import android.service.voice.VoiceInteractionService;
import android.util.Log;

/**
 * Entry point for the platform assistant session. The system binds this service
 * when Scanify is the default assistant. The actual work happens in
 * {@link ScanifySession}, which receives the system screenshot.
 */
public class ScanifyVoiceInteractionService extends VoiceInteractionService {
    private static final String TAG = "Scanify";
    static boolean isSelected(Context context) {
        return isActiveService(context, new ComponentName(context, ScanifyVoiceInteractionService.class));
    }

    @Override
    public void onReady() {
        super.onReady();
        BootReceiver.assistantSelected(this);
        Log.i(TAG, "VoiceInteractionService ready");
    }

    @Override
    public void onShutdown() {
        super.onShutdown();
        Log.i(TAG, "VoiceInteractionService shutdown");
    }
}
