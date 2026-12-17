package com.sereyt.androidnsexporter.core;

import com.sereyt.androidnsexporter.BuildInfo;

import com.sereyt.androidnsexporter.data.Profile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.UnsupportedEncodingException;
import java.net.HttpURLConnection;
import java.net.MalformedURLException;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Nightscout API client. Implements the same lookup flow as the reference Go
 * project: API-secret (SHA-1 hex) takes precedence, then an access token is
 * exchanged for a JWT via /api/v2/authorization/request/{token}, otherwise
 * anonymous reads are attempted.
 */
public class NsClient {

    private static final String COUNT = "131072";

    private final String baseUrl;
    private final int timeoutMs;
    private final String apiSecretHash;
    private final String apiToken;
    private final Profile profile;
    private String jwtToken;
    private String apiSecretHeader;

    public NsClient(Profile profile) throws ExportException {
        this.profile = profile;
        String raw = profile.nsUrl == null ? "" : profile.nsUrl.trim();
        while (raw.endsWith("/")) {
            raw = raw.substring(0, raw.length() - 1);
        }
        if (raw.isEmpty()) {
            throw fail(ExportException.Kind.VALIDATION, 0, Messages.get("core_ns_url_missing",
                    "Nightscout: URL is not set"));
        }
        try {
            URL u = new URL(raw);
            String protocol = u.getProtocol();
            if (!("http".equalsIgnoreCase(protocol) || "https".equalsIgnoreCase(protocol))
                    || u.getHost() == null || u.getHost().isEmpty()) {
                throw fail(ExportException.Kind.VALIDATION, 0, Messages.get("core_ns_url_scheme",
                        "Nightscout: URL must start with http:// or https://"));
            }
        } catch (MalformedURLException e) {
            throw fail(ExportException.Kind.VALIDATION, 0, Messages.get("core_ns_url_invalid",
                    "Nightscout: invalid URL"));
        }
        this.baseUrl = raw;
        long timeout = Math.min(Profile.MAX_TIMEOUT_SECONDS,
                Math.max(1, profile.nsTimeoutSec)) * 1000L;
        this.timeoutMs = (int) timeout;

        String token = profile.nsApiToken == null ? "" : profile.nsApiToken.trim();
        String secret = profile.nsApiSecret == null ? "" : profile.nsApiSecret.trim();
        this.apiToken = token;
        if (!secret.isEmpty()) {
            this.apiSecretHash = sha1Hex(secret);
            this.apiSecretHeader = this.apiSecretHash;
            DiagLog.registerSecret(this.apiSecretHash);
        } else {
            this.apiSecretHash = "";
            this.apiSecretHeader = "";
        }
        String mode = !this.apiSecretHash.isEmpty() ? "api-secret"
                : (!this.apiToken.isEmpty() ? "token" : "anonymous");
        DiagLog.info("Nightscout client: auth=" + mode);
    }

    public JSONArray fetchGlucose(long fromMs, long toMs) throws ExportException {
        String url = baseUrl + "/api/v1/entries/sgv.json"
                + "?find%5Bdate%5D%5B%24gte%5D=" + fromMs
                + "&find%5Bdate%5D%5B%24lte%5D=" + toMs
                + "&count=" + COUNT;
        return getArray(url);
    }

    public JSONArray fetchTreatments(String kind, long fromMs, long toMs) throws ExportException {
        String query = "find%5Bcreated_at%5D%5B%24gte%5D=" + enc(TimeUtil.utcQueryIso(fromMs))
                + "&find%5Bcreated_at%5D%5B%24lte%5D=" + enc(TimeUtil.utcQueryIso(toMs))
                + "&count=" + COUNT
                + "&" + enc("find[" + kind + "][$gt]") + "=0";
        return getArray(baseUrl + "/api/v1/treatments.json?" + query);
    }

    private JSONArray getArray(String url) throws ExportException {
        HttpResult res = get(url, true);
        if (res.code == 401 && apiSecretHeader.isEmpty() && !apiToken.isEmpty()) {
            // A JWT can expire during a long export. Refresh it once and retry
            // the idempotent GET; a second 401 is returned to the caller.
            DiagLog.warn("Nightscout: JWT rejected (HTTP 401); refreshing and retrying once");
            jwtToken = null;
            res = get(url, true);
        }
        if (res.code != 200) {
            String reason = HttpText.detail(res.body, 200);
            if (reason.isEmpty()) {
                reason = HttpText.statusReason(res.code);
            }
            throw fail(ExportException.Kind.HTTP, res.code, Messages.get("core_ns_http",
                    "Nightscout: HTTP %d%s", res.code, ": " + reason));
        }
        try {
            return new JSONArray(res.body);
        } catch (JSONException e) {
            String detail = HttpText.detail(res.body, 200);
            if (detail.isEmpty()) {
                detail = Messages.get("core_ns_invalid_response", "invalid response");
            }
            DiagLog.error("Nightscout: invalid JSON from " + safePath(url)
                    + ": " + HttpText.excerpt(res.body, 1000));
            throw fail(ExportException.Kind.INVALID_RESPONSE, 0, Messages.get("core_ns_bad_response",
                    "Nightscout: %s", detail));
        }
    }

    private static final long RETRY_DELAY_MS = 500L;

    private HttpResult get(String url, boolean withAuth) throws ExportException {
        boolean useSecret = withAuth && !apiSecretHeader.isEmpty();
        String authorization = null;
        if (withAuth && !useSecret && !apiToken.isEmpty()) {
            authorization = "Bearer " + jwt();
        }
        String currentUrl = url;
        int retries = 0;
        int redirects = 0;
        while (true) {
            HttpURLConnection conn = null;
            try {
                conn = (HttpURLConnection) new URL(currentUrl).openConnection();
                conn.setConnectTimeout(timeoutMs);
                conn.setReadTimeout(timeoutMs);
                conn.setRequestMethod("GET");
                conn.setUseCaches(false);
                conn.setInstanceFollowRedirects(false);
                conn.setRequestProperty("Accept", "application/json");
                conn.setRequestProperty("User-Agent", BuildInfo.USER_AGENT);
                if (useSecret) {
                    conn.setRequestProperty("api-secret", apiSecretHeader);
                } else if (authorization != null) {
                    conn.setRequestProperty("Authorization", authorization);
                }
                int code = conn.getResponseCode();
                String location = conn.getHeaderField("Location");
                if (HttpRedirect.isRedirect(code) && location != null) {
                    String next = HttpRedirect.resolve(currentUrl, location);
                    if (next != null) {
                        if (++redirects > 3) {
                            throw fail(ExportException.Kind.HTTP, code, Messages.get(
                                    "core_ns_too_many_redirects",
                                    "Nightscout: too many redirects"));
                        }
                        DiagLog.info("Nightscout: redirect " + code + " to " + safePath(next));
                        currentUrl = next;
                        continue;
                    }
                }
                InputStream stream = code >= 200 && code < 400
                        ? conn.getInputStream() : conn.getErrorStream();
                String body = readFully(stream);
                String path = safePath(currentUrl);
                if (code >= 200 && code < 300) {
                    DiagLog.info("Nightscout: GET " + path + " -> HTTP " + code
                            + " (" + body.length() + " bytes)");
                } else {
                    DiagLog.error("Nightscout: GET " + path + " -> HTTP " + code
                            + (body.isEmpty() ? "" : " | " + HttpText.excerpt(body, 1000)));
                }
                if ((code == 408 || code == 429 || code >= 500) && retries < 1) {
                    retries++;
                    DiagLog.warn("Nightscout: GET " + path + " -> HTTP " + code
                            + "; retrying once");
                    pause();
                    continue;
                }
                return new HttpResult(code, body);
            } catch (ResponseTooLargeException e) {
                DiagLog.error("Nightscout: response too large for " + safePath(currentUrl));
                throw fail(ExportException.Kind.INVALID_RESPONSE, 0, Messages.get(
                        "core_ns_response_too_large", "Nightscout: response is too large"));
            } catch (IOException e) {
                if (retries < 1) {
                    retries++;
                    DiagLog.warn("Nightscout: network error for " + safePath(currentUrl)
                            + ": " + safeMessage(e) + "; retrying once");
                    pause();
                    continue;
                }
                DiagLog.error("Nightscout: network error for " + safePath(currentUrl)
                        + ": " + safeMessage(e));
                throw fail(ExportException.Kind.NETWORK, 0, Messages.get("core_ns_network_error",
                        "Nightscout: network error: %s", safeMessage(e)));
            } finally {
                if (conn != null) {
                    conn.disconnect();
                }
            }
        }
    }

    private static void pause() {
        try {
            Thread.sleep(RETRY_DELAY_MS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    private String jwt() throws ExportException {
        if (jwtToken != null) {
            return jwtToken;
        }
        String token = enc(apiToken);
        HttpResult res = get(baseUrl + "/api/v2/authorization/request/" + token, false);
        if (res.code != 200) {
            String reason = HttpText.detail(res.body, 200);
            if (reason.isEmpty()) {
                reason = HttpText.statusReason(res.code);
            }
            throw fail(ExportException.Kind.HTTP, res.code, Messages.get("core_ns_jwt_http",
                    "Nightscout: could not obtain JWT (HTTP %d)%s",
                    res.code, ": " + reason));
        }
        try {
            JSONObject o = new JSONObject(res.body);
            String tokenValue = o.optString("token", "");
            if (tokenValue.isEmpty()) {
                String message = o.optString("message", o.optString("reason", ""));
                DiagLog.error("Nightscout: JWT response has no token"
                        + (message.isEmpty() ? "" : ": " + message));
                throw fail(ExportException.Kind.AUTH, 0, Messages.get("core_ns_jwt_failed",
                        "Nightscout: could not obtain JWT%s",
                        message.isEmpty() ? "" : ": " + message));
            }
            jwtToken = tokenValue;
            DiagLog.registerSecret(jwtToken);
            DiagLog.info("Nightscout: JWT received");
            return jwtToken;
        } catch (JSONException e) {
            DiagLog.error("Nightscout: invalid JWT response: "
                    + HttpText.excerpt(res.body, 1000));
            throw fail(ExportException.Kind.INVALID_RESPONSE, 0, Messages.get("core_ns_jwt_bad_response",
                    "Nightscout: invalid response while obtaining JWT"));
        }
    }

    private static ExportException fail(ExportException.Kind kind, int httpCode, String message) {
        return new ExportException(ExportException.Source.NIGHTSCOUT, kind, httpCode, message);
    }

    private static String safePath(String url) {
        try {
            String path = new URL(url).getPath();
            if (path.startsWith("/api/v2/authorization/request/")) {
                return "/api/v2/authorization/request/***";
            }
            return path;
        } catch (Exception e) {
            return "(invalid URL)";
        }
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

    private static String enc(String value) throws ExportException {
        try {
            return URLEncoder.encode(value, "UTF-8");
        } catch (UnsupportedEncodingException e) {
            throw fail(ExportException.Kind.OTHER, 0, Messages.get("core_ns_encode_failed",
                    "Nightscout: could not encode the request"));
        }
    }

    private static String sha1Hex(String value) throws ExportException {
        try {
            MessageDigest md = MessageDigest.getInstance("SHA-1");
            byte[] digest = md.digest(value.getBytes(StandardCharsets.UTF_8));
            StringBuilder sb = new StringBuilder(digest.length * 2);
            for (byte b : digest) {
                sb.append(Character.forDigit((b >> 4) & 0xF, 16));
                sb.append(Character.forDigit(b & 0xF, 16));
            }
            return sb.toString();
        } catch (Exception e) {
            throw fail(ExportException.Kind.OTHER, 0, Messages.get("core_ns_secret_failed",
                    "Nightscout: could not compute api-secret"));
        }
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
