package com.sereyt.androidnsexporter.data;

import android.os.Build;

import com.sereyt.androidnsexporter.core.Messages;

/**
 * Fills the device header with the phone the app is actually running on.
 * hardwareDescriptor is the marketing model name (Build.MODEL), hardwareName
 * is the manufacturer. uniqueIdentifier is generated once and kept in the
 * profile, matching the reference project's UUID v4 approach.
 */
public final class DeviceInfo {

    private DeviceInfo() {
    }

    public static void fill(Profile profile) {
        if (profile == null) {
            return;
        }
        String model = Build.MODEL == null ? "" : Build.MODEL.trim();
        String manufacturer = Build.MANUFACTURER == null ? "" : Build.MANUFACTURER.trim();
        profile.hardwareDescriptor = model.isEmpty()
                ? Messages.get("device_fallback_model", "Android device") : model;
        profile.hardwareName = manufacturer.isEmpty()
                ? Messages.get("device_fallback_manufacturer", "Android") : manufacturer;
        profile.osType = "Android";
        if (profile.osVersion == null || profile.osVersion.trim().isEmpty()) {
            profile.osVersion = String.valueOf(Build.VERSION.SDK_INT);
        }
    }
}
