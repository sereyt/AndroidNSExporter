package com.sereyt.androidnsexporter.core;

import com.sereyt.androidnsexporter.BuildInfo;

import com.sereyt.androidnsexporter.data.Profile;

import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.nio.charset.StandardCharsets;

/**
 * LibreView API client. Mirrors the request shapes from the reference Go
 * implementation (authentication + measurement import).
 */
public class LvClient {


    private final Profile profile;
    private final String baseUrl;
    private final int timeoutMs;

    public LvClient(Profile profile) throws ExportException {
        this.profile = profile;
        String raw = profile.lvEndpoint == null ? "" : profile.lvEndpoint.trim();
        while (raw.endsWith("/")) {
            raw = raw.substring(0, raw.length() - 1);
        }
        if (raw.isEmpty()) {
            throw fail(ExportException.Kind.VALIDATION, 0, Messages.get("core_lv_endpoint_missing",
                    "LibreView: API endpoint is not set"));
        }
        try {
            URL u = new URL(raw);
            String protocol = u.getProtocol();
            if (!("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol))
                    || u.getHost() == null || u.getHost().isEmpty()) {
                throw fail(ExportException.Kind.VALIDATION, 0, Messages.get("core_lv_endpoint_scheme",
                        "LibreView: API endpoint must start with http:// or https://"));
            }
        } catch (MalformedURLException e) {
            throw fail(ExportException.Kind.VALIDATION, 0, Messages.get("core_lv_endpoint_invalid",
                    "LibreView: invalid API endpoint"));
        }
        this.baseUrl = raw;
        long timeout = Math.min(Profile.MAX_TIMEOUT_SECONDS,
                Math.max(1, profile.lvTimeoutSec)) * 1000L;
        this.timeoutMs = (int) timeout;
    }

    public String authenticate() throws ExportException {
        JSONObject request = new JSONObject();
        try {
            request.put("Culture", profile.lvCulture);
            request.put("DeviceId", profile.uniqueIdentifier);
            request.put("GatewayType", profile.lvGatewayType);
            request.put("SetDevice", profile.setDevice);
            request.put("UserName", profile.lvUsername);
            request.put("Domain", profile.lvDomain);
            request.put("Password", profile.lvPassword);
        } catch (Exception e) {
            throw fail(ExportException.Kind.OTHER, 0, Messages.get("core_lv_auth_request_failed",
                    "LibreView: could not build the authentication request"));
        }

        HttpResult res = post("/lsl/api/nisperson/getauthentication", request);
        if (res.code != 200) {
            String reason = HttpText.detail(res.body, 200);
            if (reason.isEmpty()) {
                reason = HttpText.statusReason(res.code);
            }
            throw fail(ExportException.Kind.HTTP, res.code, Messages.get("core_lv_http",
                    "LibreView: HTTP %d%s", res.code, ": " + friendlyReason(reason, "")));
        }
        JSONObject json;
        try {
            json = new JSONObject(res.body);
        } catch (Exception e) {
            DiagLog.error("LibreView: invalid authentication response: "
                    + HttpText.excerpt(res.body, 1000));
            throw fail(ExportException.Kind.INVALID_RESPONSE, 0, Messages.get("core_lv_auth_bad_response",
                    "LibreView: invalid authentication response"));
        }
        String reason = json.optString("reason", "");
        int status = json.optInt("status", 0);
        JSONObject result = json.optJSONObject("result");
        String token = result == null ? "" : result.optString("UserToken", "");
        if (status != 0 || token.isEmpty()) {
            String friendly = friendlyReason(reason,
                    Messages.get("core_lv_token_missing", "could not obtain a token"));
            DiagLog.error("LibreView: authentication rejected: status=" + status
                    + ", reason=" + friendly);
            throw fail(status == 20 && isWrongDeviceReason(reason)
                    ? ExportException.Kind.WRONG_DEVICE : ExportException.Kind.AUTH,
                    200, Messages.get("core_lv_auth_failed", "LibreView: %s", friendly));
        }
        DiagLog.registerSecret(token);
        DiagLog.info("LibreView: authentication accepted");
        return token;
    }

    public ImportResponse importMeasurements(JSONObject payload) throws ExportException {
        HttpResult res = post("/lsl/api/measurements", payload);
        if (res.code != 200) {
            String reason = HttpText.detail(res.body, 200);
            if (reason.isEmpty()) {
                reason = HttpText.statusReason(res.code);
            }
            throw fail(ExportException.Kind.HTTP, res.code, Messages.get("core_lv_http",
                    "LibreView: HTTP %d%s", res.code, ": " + friendlyReason(reason, "")));
        }
        JSONObject json;
        try {
            json = new JSONObject(res.body);
        } catch (Exception e) {
            DiagLog.error("LibreView: invalid import response: "
                    + HttpText.excerpt(res.body, 1000));
            throw fail(ExportException.Kind.INVALID_RESPONSE, 0, Messages.get("core_lv_import_bad_response",
                    "LibreView: invalid import response"));
        }
        int status = json.optInt("status", 0);
        String reason = json.optString("reason", "");
        if (status != 0) {
            String friendly = friendlyReason(reason,
                    Messages.get("core_lv_import_error_default", "import failed"));
            DiagLog.error("LibreView: import rejected: status=" + status
                    + ", reason=" + friendly);
            throw fail(ExportException.Kind.SERVICE, 200, Messages.get("core_lv_import_failed",
                    "LibreView: %s", friendly));
        }
        JSONObject result = json.optJSONObject("result");

        ImportResponse response = new ImportResponse();
        response.topStatus = status;
        response.reason = reason;
        if (result == null) {
            DiagLog.error("LibreView: import response has no result object");
            throw fail(ExportException.Kind.INVALID_RESPONSE, 200,
                    Messages.get("core_lv_import_bad_response",
                            "LibreView: invalid import response"));
        }
        response.resultStatus = result.optInt("Status", 0);
        response.uploadId = result.optString("UploadId", "");
        JSONObject counts = result.optJSONObject("MeasurementCounts");
        if (counts != null) {
            response.totalCount = counts.optInt("TotalCount", 0);
            response.scheduledCount = counts.optInt("ScheduledGlucoseCount", 0);
            response.unscheduledCount = counts.optInt("UnScheduledGlucoseCount", 0);
            response.insulinCount = counts.optInt("InsulinCount", 0);
            response.foodCount = counts.optInt("FoodCount", 0);
        }
        if (response.resultStatus != 0) {
            String friendly = friendlyReason(reason,
                    Messages.get("core_lv_status", "status %d", response.resultStatus));
            DiagLog.error("LibreView: import result rejected: resultStatus="
                    + response.resultStatus + ", reason=" + friendly);
            throw fail(ExportException.Kind.SERVICE, 200,
                    Messages.get("core_lv_import_failed", "LibreView: %s", friendly));
        }
        return response;
    }


    private HttpResult post(String path, JSONObject body) throws ExportException {
        byte[] bytes;
        try {
            bytes = body.toString().getBytes(StandardCharsets.UTF_8);
        } catch (Exception e) {
            throw fail(ExportException.Kind.OTHER, 0, Messages.get("core_lv_request_failed",
                    "LibreView: could not build the request"));
        }
        String currentUrl = baseUrl + path;
        int redirects = 0;
        while (true) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(currentUrl).openConnection();
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setRequestMethod("POST");
                conn.setDoOutput(true);
                conn.setUseCaches(false);
                conn.setInstanceFollowRedirects(false);
                conn.setFixedLengthStreamingMode(bytes.length);
                conn.setRequestProperty("Content-Type", "application/json");
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", BuildInfo.USER_AGENT);
                OutputStream out = conn.getOutputStream();
                try {
                    out.write(bytes);
                    out.flush();
                } finally {
                    out.close();
                }
                int code = conn.getResponseCode();
                String location = conn.getHeaderField("Location");
                if (HttpRedirect.isRedirect(code) && location != null) {
                    // RFC 303 normally turns POST into GET, but the LibreView
                    // import endpoint only accepts POST. Keep the body so a
                    // reverse proxy that forces HTTPS does not break the API.
                    String next = HttpRedirect.resolve(currentUrl, location);
                    if (next != null) {
                        if (++redirects > 3) {
                            throw fail(ExportException.Kind.HTTP, code, Messages.get(
                                    "core_lv_too_many_redirects",
                                    "LibreView: too many redirects"));
                        }
                        DiagLog.info("LibreView: redirect " + code + " to " + safePath(next));
                        currentUrl = next;
                        continue;
                    }
                }
                InputStream stream = code >= 200 && code < 400
                        ? conn.getInputStream() : conn.getErrorStream();
                String responseBody = readFully(stream);
                if (code >= 200 && code < 300) {
                    DiagLog.info("LibreView: POST " + path + " -> HTTP " + code
                            + " (" + responseBody.length() + " bytes)");
                } else {
                    DiagLog.error("LibreView: POST " + path + " -> HTTP " + code
                            + (responseBody.isEmpty() ? ""
                            : " | " + HttpText.excerpt(responseBody, 1000)));
                }
                return new HttpResult(code, responseBody);
            } catch (ResponseTooLargeException e) {
                DiagLog.error("LibreView: response too large for " + path);
                throw fail(ExportException.Kind.INVALID_RESPONSE, 0, Messages.get(
                        "core_lv_response_too_large", "LibreView: response is too large"));
            } catch (IOException e) {
                DiagLog.error("LibreView: network error for " + path + ": " + safeMessage(e));
                throw fail(ExportException.Kind.NETWORK, 0, Messages.get("core_lv_network_error",
                        "LibreView: network error: %s", safeMessage(e)));
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
    }

    private static String safePath(String url) {
        try {
            return new URL(url).getPath();
        } catch (Exception e) {
            return "";
        }
    }

    private static ExportException fail(ExportException.Kind kind, int httpCode, String message) {
        return new ExportException(ExportException.Source.LIBREVIEW, kind, httpCode, message);
    }

    private static boolean isWrongDeviceReason(String reason) {
        if (reason == null) {
            return false;
        }
        return reason.replace(" ", "").equalsIgnoreCase("wrongDeviceForUser");
    }

    private static String friendlyReason(String reason, String fallback) {
        if (reason == null || reason.trim().isEmpty()) {
            return fallback;
        }
        if ("invalidUserOrPassword".equalsIgnoreCase(reason.trim())) {
            return Messages.get("core_lv_invalid_credentials",
                    "invalid email or password (invalidUserOrPassword)");
        }
        return reason;
    }

    private static String safeMessage(Exception e) {
        String m = e.getMessage();
        return m == null || m.trim().isEmpty() ? e.getClass().getSimpleName() : m;
    }

    private static String readFully(InputStream in) throws IOException {
        if (in == null) {
            return "";
        }
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            long total = 0;
            int n;
            while ((n = in.read(buf)) != -1) {
                total += n;
                if (total > ResponseTooLargeException.MAX_RESPONSE_BYTES) {
                    throw new ResponseTooLargeException();
                }
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }

    public static class ImportResponse {
        public int topStatus;
        public String reason = "";
        public int resultStatus;
        public String uploadId = "";
        public Integer totalCount;
        public Integer scheduledCount;
        public Integer unscheduledCount;
        public Integer insulinCount;
        public Integer foodCount;
    }

    private static class HttpResult {
        final int code;
        final String body;

        HttpResult(int code, String body) {
            this.code = code;
            this.body = body;
        }
    }
}
