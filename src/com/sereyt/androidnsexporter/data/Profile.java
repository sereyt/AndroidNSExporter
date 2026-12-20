package com.sereyt.androidnsexporter.data;

import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;
import java.util.UUID;

/**
 * One named export profile. Every value needed to talk to Nightscout and
 * LibreView is stored on the device, including credentials and timeout values.
 */
public class Profile {

    /** Upper bound used for Nightscout and LibreView request timeouts. */
    public static final int MAX_TIMEOUT_SECONDS = 3600;
    public static final int MIN_TARGET = 40;
    public static final int MAX_TARGET = 400;
    public static final int MAX_SCAN_FREQUENCY_MIN = 1440;
    public static final int MAX_MIN_INTERVAL_SEC = 86400;
    public static final int MIN_SCHEDULE_INTERVAL_MIN = 15;
    public static final int MAX_SCHEDULE_INTERVAL_MIN = 1440;

    public String id = "";
    public String name = "";

    // Nightscout
    public String nsUrl = "";
    public String nsApiToken = "";
    public String nsApiSecret = "";
    public int nsTimeoutSec = 60;

    // LibreView account and endpoint
    public String lvUsername = "";
    public String lvPassword = "";
    public String lvEndpoint = "https://api.libreview.ru";
    public String lvCulture = "ru-RU";
    public String lvDomain = "Libreview";
    public String lvGatewayType = "FSLibreLink.Android";
    public String lvUom = "mmol/L";
    public int lvTimeoutSec = 60;
    public boolean setDevice = true;

    // LibreView device header
    public String firmwareVersion = "2.10.1";
    public String hardwareDescriptor = "";
    public String hardwareName = "";
    public String osType = "Android";
    public String osVersion = "";
    public String modelName = "com.freestylelibre.app.ru";
    public String uniqueIdentifier = "";

    // LibreView device settings
    public String selectedLanguage = "ru_RU";
    public String selectedTimeFormat = "24hr";
    public String selectedCarbType = "grams of carbs";
    public int targetLow = 71;
    public int targetHigh = 180;

    // Export parameters
    public int scanFrequencyMin = 90;
    public int minIntervalSec = 610;
    public boolean exportScheduled = true;
    public boolean exportUnscheduled = true;
    public boolean exportInsulin = true;
    public boolean exportFood = true;

    /** Timestamp of the "to" field of the last successful export. */
    public long lastExportToMillis = 0;

    // Periodic export
    public boolean scheduleEnabled = false;
    public int scheduleIntervalMin = 30;
    public int scheduleFailureCount = 0;

    public static Profile newProfile() {
        Profile p = new Profile();
        p.id = UUID.randomUUID().toString();
        p.uniqueIdentifier = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        return p;
    }

    public JSONObject toJson() throws JSONException {
        JSONObject o = new JSONObject();
        o.put("id", id);
        o.put("name", name);
        o.put("nsUrl", nsUrl);
        o.put("nsApiToken", nsApiToken);
        o.put("nsApiSecret", nsApiSecret);
        o.put("nsTimeoutSec", nsTimeoutSec);
        o.put("lvUsername", lvUsername);
        o.put("lvPassword", lvPassword);
        o.put("lvEndpoint", lvEndpoint);
        o.put("lvCulture", lvCulture);
        o.put("lvDomain", lvDomain);
        o.put("lvGatewayType", lvGatewayType);
        o.put("lvUom", lvUom);
        o.put("lvTimeoutSec", lvTimeoutSec);
        o.put("setDevice", setDevice);
        o.put("firmwareVersion", firmwareVersion);
        o.put("hardwareDescriptor", hardwareDescriptor);
        o.put("hardwareName", hardwareName);
        o.put("osType", osType);
        o.put("osVersion", osVersion);
        o.put("modelName", modelName);
        o.put("uniqueIdentifier", uniqueIdentifier);
        o.put("selectedLanguage", selectedLanguage);
        o.put("selectedTimeFormat", selectedTimeFormat);
        o.put("selectedCarbType", selectedCarbType);
        o.put("targetLow", targetLow);
        o.put("targetHigh", targetHigh);
        o.put("scanFrequencyMin", scanFrequencyMin);
        o.put("minIntervalSec", minIntervalSec);
        o.put("exportScheduled", exportScheduled);
        o.put("exportUnscheduled", exportUnscheduled);
        o.put("exportInsulin", exportInsulin);
        o.put("exportFood", exportFood);
        o.put("lastExportToMillis", lastExportToMillis);
        o.put("scheduleEnabled", scheduleEnabled);
        o.put("scheduleIntervalMin", scheduleIntervalMin);
        o.put("scheduleFailureCount", scheduleFailureCount);
        return o;
    }

    public static Profile fromJson(JSONObject o) {
        Profile p = new Profile();
        p.id = o.optString("id", "");
        if (p.id.isEmpty()) {
            p.id = UUID.randomUUID().toString();
        }
        p.name = o.optString("name", "");
        p.nsUrl = o.optString("nsUrl", "");
        p.nsApiToken = o.optString("nsApiToken", "");
        p.nsApiSecret = o.optString("nsApiSecret", "");
        p.nsTimeoutSec = o.optInt("nsTimeoutSec", p.nsTimeoutSec);

        p.lvUsername = o.optString("lvUsername", "");
        p.lvPassword = o.optString("lvPassword", "");
        p.lvEndpoint = o.has("lvEndpoint") ? o.optString("lvEndpoint", p.lvEndpoint) : p.lvEndpoint;
        p.lvCulture = o.has("lvCulture") ? o.optString("lvCulture", p.lvCulture) : p.lvCulture;
        p.lvDomain = o.has("lvDomain") ? o.optString("lvDomain", p.lvDomain) : p.lvDomain;
        p.lvGatewayType = o.has("lvGatewayType") ? o.optString("lvGatewayType", p.lvGatewayType) : p.lvGatewayType;
        p.lvUom = o.has("lvUom") ? o.optString("lvUom", p.lvUom) : p.lvUom;
        p.lvTimeoutSec = o.optInt("lvTimeoutSec", p.lvTimeoutSec);
        p.setDevice = o.optBoolean("setDevice", p.setDevice);

        p.firmwareVersion = o.has("firmwareVersion") ? o.optString("firmwareVersion", p.firmwareVersion) : p.firmwareVersion;
        p.hardwareDescriptor = o.optString("hardwareDescriptor", "");
        p.hardwareName = o.optString("hardwareName", "");
        p.osType = o.has("osType") ? o.optString("osType", p.osType) : p.osType;
        p.osVersion = o.optString("osVersion", "");
        p.modelName = o.has("modelName") ? o.optString("modelName", p.modelName) : p.modelName;
        p.uniqueIdentifier = o.optString("uniqueIdentifier", "");
        if (p.uniqueIdentifier.isEmpty()) {
            p.uniqueIdentifier = UUID.randomUUID().toString().toUpperCase(Locale.ROOT);
        }

        p.selectedLanguage = o.has("selectedLanguage") ? o.optString("selectedLanguage", p.selectedLanguage) : p.selectedLanguage;
        p.selectedTimeFormat = o.has("selectedTimeFormat") ? o.optString("selectedTimeFormat", p.selectedTimeFormat) : p.selectedTimeFormat;
        p.selectedCarbType = o.has("selectedCarbType") ? o.optString("selectedCarbType", p.selectedCarbType) : p.selectedCarbType;
        p.targetLow = o.optInt("targetLow", p.targetLow);
        p.targetHigh = o.optInt("targetHigh", p.targetHigh);

        p.scanFrequencyMin = o.optInt("scanFrequencyMin", p.scanFrequencyMin);
        p.minIntervalSec = o.optInt("minIntervalSec", p.minIntervalSec);
        p.exportScheduled = o.optBoolean("exportScheduled", true);
        p.exportUnscheduled = o.optBoolean("exportUnscheduled", true);
        p.exportInsulin = o.optBoolean("exportInsulin", true);
        p.exportFood = o.optBoolean("exportFood", true);
        p.lastExportToMillis = o.optLong("lastExportToMillis", 0);
        p.scheduleEnabled = o.optBoolean("scheduleEnabled", false);
        p.scheduleIntervalMin = o.optInt("scheduleIntervalMin", p.scheduleIntervalMin);
        p.scheduleFailureCount = o.optInt("scheduleFailureCount", 0);
        return p;
    }
}
