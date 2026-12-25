package com.sereyt.androidnsexporter.core;

import com.sereyt.androidnsexporter.data.Profile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;
import java.util.Random;

/**
 * Orchestrates one Nightscout → LibreView export. The port keeps the reference
 * project's data selection rules (downsampling, treatment mapping, record
 * numbers) while fetching glucose in chunks so a month of one-minute readings
 * does not need to be held in memory at once.
 */
public final class ExportEngine {

    private static final long CHUNK_MS = 3L * 24L * 60L * 60L * 1000L;

    private ExportEngine() {
    }

    public interface Listener {
        void onProgress(String message);
    }

    /** Optional cooperative cancellation supplied by a scheduled job. */
    public interface Cancellation {
        boolean isCancelled();
    }

    public static class Result {
        public boolean success;
        public boolean empty;
        public boolean cancelled;
        public String message = "";
        public int scheduled;
        public int unscheduled;
        public int insulin;
        public int food;
        public LvClient.ImportResponse lvResponse;
        public ExportException failure;
        public final List<String> warnings = new ArrayList<>();
    }

    public static Result run(Profile profile, long fromMs, long toMs, Listener listener) {
        return run(profile, fromMs, toMs, listener, null);
    }

    public static Result run(Profile profile, long fromMs, long toMs, Listener listener,
                             Cancellation cancellation) {
        Result result = new Result();
        try {
            validate(profile, fromMs, toMs);
            if (isCancelled(cancellation)) {
                return cancelled(result);
            }
            progress(listener, Messages.get("core_export_progress_connecting",
                    "Nightscout: connecting…"));

            NsClient ns = new NsClient(profile);
            Random random = new Random();

            List<GlucoseEntry> scheduledSource = new ArrayList<>();
            List<GlucoseEntry> unscheduledSource = new ArrayList<>();
            if (profile.exportScheduled || profile.exportUnscheduled) {
                fetchGlucose(ns, profile, fromMs, toMs, scheduledSource, listener, cancellation);
                if (isCancelled(cancellation)) {
                    return cancelled(result);
                }
                if (profile.exportUnscheduled) {
                    buildUnscheduled(scheduledSource, profile, random, unscheduledSource);
                }
            }
            DiagLog.info("Nightscout glucose: scheduledSource=" + scheduledSource.size()
                    + ", unscheduled=" + unscheduledSource.size());

            List<Treatment> insulins = new ArrayList<>();
            if (isCancelled(cancellation)) {
                return cancelled(result);
            }
            if (profile.exportInsulin) {
                fetchTreatments(ns, profile, "insulin", fromMs, toMs, insulins, result, listener, cancellation);
            }
            List<Treatment> foods = new ArrayList<>();
            if (profile.exportFood) {
                fetchTreatments(ns, profile, "carbs", fromMs, toMs, foods, result, listener, cancellation);
            }
            if (isCancelled(cancellation)) {
                return cancelled(result);
            }
            DiagLog.info("Nightscout treatments: insulin=" + insulins.size()
                    + ", food=" + foods.size());

            JSONArray scheduledJson = new JSONArray();
            if (profile.exportScheduled) {
                for (GlucoseEntry e : scheduledSource) {
                    scheduledJson.put(Transform.toScheduled(e));
                }
            }
            JSONArray unscheduledJson = new JSONArray();
            if (profile.exportUnscheduled) {
                for (GlucoseEntry e : unscheduledSource) {
                    unscheduledJson.put(Transform.toUnscheduled(e, random));
                }
            }
            JSONArray insulinJson = new JSONArray();
            if (profile.exportInsulin) {
                for (Treatment t : insulins) {
                    insulinJson.put(Transform.toInsulin(t));
                }
            }
            JSONArray foodJson = new JSONArray();
            if (profile.exportFood) {
                for (Treatment t : foods) {
                    foodJson.put(Transform.toFood(t));
                }
            }

            result.scheduled = scheduledJson.length();
            result.unscheduled = unscheduledJson.length();
            result.insulin = insulinJson.length();
            result.food = foodJson.length();
            int selected = result.scheduled + result.unscheduled + result.insulin + result.food;

            if (selected == 0) {
                result.empty = true;
                result.message = Messages.get("core_export_no_data",
                        "No data for the selected period.");
                DiagLog.warn("Export: no selected data for the period");
                return result;
            }

            if (isCancelled(cancellation)) {
                return cancelled(result);
            }
            LvClient lv = new LvClient(profile);
            progress(listener, Messages.get("core_export_progress_lv_auth",
                    "LibreView: authenticating…"));
            String token = lv.authenticate();

            JSONObject payload = LvPayload.build(profile, token,
                    scheduledJson, unscheduledJson, insulinJson, foodJson);
            if (isCancelled(cancellation)) {
                return cancelled(result);
            }
            progress(listener, Messages.get("core_export_progress_lv_send",
                    "LibreView: sending %d entries…", selected));
            LvClient.ImportResponse response = lv.importMeasurements(payload);
            result.lvResponse = response;
            result.success = true;
            DiagLog.info("LibreView import accepted: prepared=" + selected
                    + ", resultStatus=" + response.resultStatus
                    + ", total=" + response.totalCount
                    + ", scheduled=" + response.scheduledCount
                    + ", unscheduled=" + response.unscheduledCount
                    + ", insulin=" + response.insulinCount
                    + ", food=" + response.foodCount);
            return result;
        } catch (Exception e) {
            if (isCancelled(cancellation)) {
                return cancelled(result);
            }
            ExportException failure = e instanceof ExportException
                    ? (ExportException) e
                    : new ExportException(ExportException.Source.APP,
                            ExportException.Kind.OTHER, 0,
                            e.getMessage() == null ? e.getClass().getSimpleName()
                                    : e.getMessage(), e);
            result.success = false;
            result.failure = failure;
            result.message = failure.getMessage() == null
                    ? e.getClass().getSimpleName() : failure.getMessage();
            // Expected network/API failures are already described by message.
            // Avoid writing full exception stacks that may echo response body
            // fragments (and therefore measurement data) into the shared log.
            DiagLog.error("Export stopped: " + result.message
                    + " (" + e.getClass().getSimpleName()
                    + ", source=" + failure.getSource()
                    + ", kind=" + failure.getKind()
                    + ", http=" + failure.getHttpCode() + ")");
            return result;
        }
    }

    private static ExportException validation(String message) {
        return new ExportException(ExportException.Source.APP,
                ExportException.Kind.VALIDATION, 0, message);
    }

    private static void validate(Profile p, long fromMs, long toMs) throws ExportException {
        if (p == null) {
            throw validation(Messages.get("core_export_profile_missing",
                    "No profile selected"));
        }
        if (p.nsUrl == null || p.nsUrl.trim().isEmpty()) {
            throw validation(Messages.get("core_ns_url_missing",
                    "Nightscout: URL is not set"));
        }
        if (p.lvEndpoint == null || p.lvEndpoint.trim().isEmpty()) {
            throw validation(Messages.get("core_lv_endpoint_missing",
                    "LibreView: API endpoint is not set"));
        }
        if (p.lvUsername == null || p.lvUsername.trim().isEmpty()
                || p.lvPassword == null || p.lvPassword.isEmpty()) {
            throw validation(Messages.get("core_export_lv_credentials_missing",
                    "LibreView: login or password is not set"));
        }
        if (p.uniqueIdentifier == null || p.uniqueIdentifier.trim().isEmpty()) {
            throw validation(Messages.get("core_export_lv_device_id_missing",
                    "LibreView: uniqueIdentifier is not set"));
        }
        if (p.hardwareDescriptor == null || p.hardwareDescriptor.trim().isEmpty()) {
            throw validation(Messages.get("core_export_lv_hardware_missing",
                    "LibreView: hardwareDescriptor is not set"));
        }
        if (p.nsTimeoutSec <= 0 || p.lvTimeoutSec <= 0) {
            throw validation(Messages.get("core_export_timeout_positive",
                    "Timeout must be greater than zero"));
        }
        if (p.nsTimeoutSec > Profile.MAX_TIMEOUT_SECONDS
                || p.lvTimeoutSec > Profile.MAX_TIMEOUT_SECONDS) {
            throw validation(Messages.get("core_export_timeout_range",
                    "Timeout must be between 1 and 3600 seconds"));
        }
        if (p.minIntervalSec <= 0) {
            throw validation(Messages.get("core_export_min_interval_positive",
                    "Minimum interval must be greater than zero"));
        }
        if (p.minIntervalSec > Profile.MAX_MIN_INTERVAL_SEC) {
            throw validation(Messages.get("core_export_min_interval_range",
                    "Minimum interval must be between 1 and 86400 seconds"));
        }
        if (p.scanFrequencyMin <= 0) {
            throw validation(Messages.get("core_export_scan_positive",
                    "Scan frequency must be greater than zero"));
        }
        if (p.scanFrequencyMin > Profile.MAX_SCAN_FREQUENCY_MIN) {
            throw validation(Messages.get("core_export_scan_range",
                    "Scan frequency must be between 1 and 1440 minutes"));
        }
        if (p.targetLow < Profile.MIN_TARGET || p.targetLow > Profile.MAX_TARGET
                || p.targetHigh < Profile.MIN_TARGET || p.targetHigh > Profile.MAX_TARGET
                || p.targetHigh <= p.targetLow) {
            throw validation(Messages.get("core_export_target_range",
                    "Target range must be 40–400 mg/dL and low must be below high"));
        }
        if (!p.exportScheduled && !p.exportUnscheduled && !p.exportInsulin && !p.exportFood) {
            throw validation(Messages.get("core_export_no_measurements",
                    "Select at least one data type for export"));
        }
        if (fromMs <= 0 || toMs <= 0 || toMs <= fromMs) {
            throw validation(Messages.get("core_export_invalid_period",
                    "Invalid period: the From date must be earlier than the To date"));
        }
    }

    private static void progress(Listener listener, String message) {
        if (listener != null) {
            listener.onProgress(message);
        }
    }

    private static boolean isCancelled(Cancellation cancellation) {
        return cancellation != null && cancellation.isCancelled();
    }

    private static Result cancelled(Result result) {
        result.cancelled = true;
        result.message = Messages.get("core_export_cancelled", "Export cancelled");
        return result;
    }

    private static void fetchGlucose(NsClient ns, Profile p, long fromMs, long toMs,
                                     List<GlucoseEntry> out, Listener listener,
                                     Cancellation cancellation) throws ExportException {
        Downsample downsample = new Downsample(Math.max(1, p.minIntervalSec) * 1000L);
        long span = toMs - fromMs + 1;
        int totalChunks = (int) ((span + CHUNK_MS - 1) / CHUNK_MS);
        if (totalChunks < 1) {
            totalChunks = 1;
        }
        int chunkNo = 0;
        long chunkEnd = toMs;
        while (chunkEnd >= fromMs) {
            if (isCancelled(cancellation)) {
                return;
            }
            long chunkStart = Math.max(fromMs, chunkEnd - CHUNK_MS + 1);
            chunkNo++;
            progress(listener, Messages.get("core_export_progress_glucose_chunk",
                    "Nightscout: glucose (%d/%d)…", chunkNo, totalChunks));
            JSONArray arr = ns.fetchGlucose(chunkStart, chunkEnd);
            ArrayList<GlucoseEntry> chunk = new ArrayList<>();
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    GlucoseEntry e = GlucoseEntry.fromJson(arr.optJSONObject(i));
                    if (e == null) {
                        continue;
                    }
                    if (e.timestampMs < chunkStart || e.timestampMs > chunkEnd) {
                        continue;
                    }
                    chunk.add(e);
                }
            }
            Collections.sort(chunk, new Comparator<GlucoseEntry>() {
                @Override
                public int compare(GlucoseEntry a, GlucoseEntry b) {
                    return Long.compare(b.timestampMs, a.timestampMs);
                }
            });
            for (GlucoseEntry e : chunk) {
                if (downsample.keep(e.timestampMs)) {
                    out.add(e);
                }
            }
            if (chunkStart <= fromMs) {
                break;
            }
            chunkEnd = chunkStart - 1;
        }
    }

    private static void buildUnscheduled(List<GlucoseEntry> source, Profile p,
                                         Random random, List<GlucoseEntry> out) {
        long lastKept = 0;
        int min = (int) (p.scanFrequencyMin - (p.scanFrequencyMin * 30.0 / 100.0));
        int max = (int) (p.scanFrequencyMin + (p.scanFrequencyMin * 30.0 / 100.0));
        int span = Math.max(0, max - min);
        for (GlucoseEntry e : source) {
            if (lastKept == 0) {
                out.add(e);
                lastKept = e.timestampMs;
            } else {
                int minutes = min + (span > 0 ? random.nextInt(span) : 0);
                long intervalMs = minutes * 60000L;
                if (Math.abs(e.timestampMs - lastKept) > intervalMs) {
                    out.add(e);
                    lastKept = e.timestampMs;
                }
            }
        }
    }

    private static void fetchTreatments(NsClient ns, Profile p, String kind, long fromMs, long toMs,
                                        List<Treatment> out, Result result, Listener listener,
                                        Cancellation cancellation) throws ExportException {
        if (isCancelled(cancellation)) {
            return;
        }
        String label = "insulin".equals(kind)
                ? Messages.get("core_export_kind_insulin", "insulin")
                : Messages.get("core_export_kind_food", "food");
        progress(listener, Messages.get("core_export_progress_treatment",
                "Nightscout: %s…", label));
        JSONArray arr = ns.fetchTreatments(kind, fromMs, toMs);
        int skipped = 0;
        if (arr != null) {
            for (int i = 0; i < arr.length(); i++) {
                Treatment t = Treatment.fromJson(arr.optJSONObject(i));
                if (t == null) {
                    skipped++;
                } else {
                    out.add(t);
                }
            }
        }
        if (skipped > 0) {
            result.warnings.add(Messages.get("core_export_skipped_treatments",
                    "Nightscout: skipped %d entries without a date (%s)", skipped, label));
        }
    }
}
