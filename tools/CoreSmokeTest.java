import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.ExportEngine;
import com.sereyt.androidnsexporter.core.LvClient;
import com.sereyt.androidnsexporter.data.Profile;

import java.io.File;
import java.time.Instant;

/**
 * Desktop smoke test for the Android-independent exporter core.
 * Reads all connection values from environment variables so no credentials are
 * stored in the repository. Point LV_ENDPOINT at tools/mock-server.js for a
 * safe end-to-end run.
 *
 * Required for the mock test: nothing (defaults to the local mock).
 * Real Nightscout: NS_URL, NS_TOKEN (or NS_SECRET), FROM, TO.
 */
public class CoreSmokeTest {

    public static void main(String[] args) {
        String diagPath = System.getenv("DIAG_LOG");
        if (diagPath != null && !diagPath.trim().isEmpty()) {
            DiagLog.init(new File(diagPath), 1024L * 1024L);
        }
        String nsUrl = env("NS_URL", "http://127.0.0.1:18080");
        String nsToken = env("NS_TOKEN", "testtoken");
        String nsSecret = env("NS_SECRET", "");
        String lvEndpoint = env("LV_ENDPOINT", "http://127.0.0.1:18080");

        long from = envLong("FROM", Instant.parse("2026-12-01T00:00:00Z").toEpochMilli());
        long to = envLong("TO", Instant.parse("2026-12-06T00:00:00Z").toEpochMilli());

        Profile p = new Profile();
        p.name = "Smoke";
        p.nsUrl = nsUrl;
        p.nsApiToken = nsToken;
        p.nsApiSecret = nsSecret;
        p.nsTimeoutSec = 60;

        p.lvUsername = env("LV_USER", "test@example.com");
        p.lvPassword = env("LV_PASS", "test-password");
        p.lvEndpoint = lvEndpoint;
        p.lvCulture = "ru-RU";
        p.lvDomain = "Libreview";
        p.lvGatewayType = "FSLibreLink.Android";
        p.lvUom = "mmol/L";
        p.lvTimeoutSec = 60;
        p.setDevice = true;

        p.firmwareVersion = "2.10.1";
        p.hardwareDescriptor = "Test Device";
        p.hardwareName = "Test";
        p.osType = "Android";
        p.osVersion = "31";
        p.modelName = "com.freestylelibre.app.ru";
        p.uniqueIdentifier = "123E4567-E89B-12D3-A456-426614174000";

        p.selectedLanguage = "ru_RU";
        p.selectedTimeFormat = "24hr";
        p.selectedCarbType = "grams of carbs";
        p.targetLow = 71;
        p.targetHigh = 180;
        p.scanFrequencyMin = 90;
        p.minIntervalSec = 610;
        p.exportScheduled = true;
        p.exportUnscheduled = true;
        p.exportInsulin = true;
        p.exportFood = true;

        ExportEngine.Result r = ExportEngine.run(p, from, to, new ExportEngine.Listener() {
            @Override
            public void onProgress(String message) {
                System.out.println("progress: " + message);
            }
        });

        System.out.println("success=" + r.success + " empty=" + r.empty);
        System.out.println("prepared scheduled=" + r.scheduled
                + " unscheduled=" + r.unscheduled
                + " insulin=" + r.insulin
                + " food=" + r.food);
        if ("1".equals(System.getenv("ASSERT_COUNTS")) && r.success) {
            // Defaults of tools/mock-server.js: 5 days, minute data.
            if (r.scheduled != 655 || r.insulin != 5 || r.food != 2) {
                throw new AssertionError("unexpected deterministic counts: scheduled="
                        + r.scheduled + " insulin=" + r.insulin + " food=" + r.food);
            }
            if (r.unscheduled < 70 || r.unscheduled > 100) {
                throw new AssertionError("unexpected unscheduled count: " + r.unscheduled);
            }
        }
        LvClient.ImportResponse lv = r.lvResponse;
        if (lv != null) {
            System.out.println("libreview status=" + lv.resultStatus
                    + " total=" + lv.totalCount
                    + " scheduled=" + lv.scheduledCount
                    + " unscheduled=" + lv.unscheduledCount
                    + " insulin=" + lv.insulinCount
                    + " food=" + lv.foodCount);
        }
        if (!r.success) {
            System.out.println("message=" + r.message);
            if (r.failure != null) {
                System.out.println("failure source=" + r.failure.getSource()
                        + " kind=" + r.failure.getKind()
                        + " http=" + r.failure.getHttpCode());
            }
        }
        for (String w : r.warnings) {
            System.out.println("warning=" + w);
        }
        if (!r.success && !r.empty) {
            System.exit(2);
        }
    }

    private static String env(String name, String fallback) {
        String v = System.getenv(name);
        return v == null ? fallback : v;
    }

    private static long envLong(String name, long fallback) {
        String v = System.getenv(name);
        if (v == null || v.trim().isEmpty()) {
            return fallback;
        }
        Object parsed = com.sereyt.androidnsexporter.core.TimeUtil.parseTimestamp(v.trim());
        if (parsed instanceof Long) {
            return (Long) parsed;
        }
        throw new IllegalArgumentException("Cannot parse " + name + " as timestamp");
    }
}
