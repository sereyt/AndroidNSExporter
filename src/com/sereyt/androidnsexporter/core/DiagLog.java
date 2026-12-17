package com.sereyt.androidnsexporter.core;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashSet;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Small file logger used for support diagnostics. It is deliberately free of
 * Android imports so the exporter core can write to it from JVM tests too.
 *
 * Passwords, tokens, API secrets and the LibreView address are registered as
 * secrets by the app and masked before a line is written. The application never
 * logs request bodies or measurement values.
 */
public final class DiagLog {

    private static final DateTimeFormatter TIMESTAMP =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS");
    private static final Object LOCK = new Object();
    private static final Set<String> SECRETS = new LinkedHashSet<>();
    private static final int MAX_SECRETS = 256;
    private static final int MIN_SECRET_LENGTH = 1;
    private static final long DEFAULT_MAX_BYTES = 256L * 1024L;

    private static File logFile;
    private static long maxBytes = DEFAULT_MAX_BYTES;

    private DiagLog() {
    }

    public static void init(File file, long limitBytes) {
        synchronized (LOCK) {
            logFile = file;
            if (limitBytes > 0) {
                maxBytes = limitBytes;
            }
            if (file != null && file.getParentFile() != null) {
                //noinspection ResultOfMethodCallIgnored
                file.getParentFile().mkdirs();
            }
        }
    }

    public static void registerSecret(String value) {
        if (value == null) {
            return;
        }
        String trimmed = value.trim();
        if (trimmed.length() < MIN_SECRET_LENGTH) {
            return;
        }
        synchronized (LOCK) {
            while (SECRETS.size() >= MAX_SECRETS) {
                java.util.Iterator<String> iterator = SECRETS.iterator();
                if (!iterator.hasNext()) {
                    break;
                }
                iterator.next();
                iterator.remove();
            }
            SECRETS.add(trimmed);
            if (!trimmed.equals(value)) {
                SECRETS.add(value);
            }
        }
    }

    public static void info(String message) {
        append("INFO", message, null);
    }

    public static void warn(String message) {
        append("WARN", message, null);
    }

    public static void error(String message) {
        append("ERROR", message, null);
    }

    public static void error(String message, Throwable error) {
        append("ERROR", message, error);
    }

    public static String readAll() {
        synchronized (LOCK) {
            if (logFile == null) {
                return "";
            }
            String previous = readText(new File(logFile.getAbsolutePath() + ".1"));
            String current = readText(logFile);
            return previous + current;
        }
    }

    public static String readForShare(int maxChars) {
        String text = readAll();
        if (maxChars <= 0 || text.length() <= maxChars) {
            return text;
        }
        return Messages.get("log_truncated_prefix",
                "… (beginning of the log omitted)\n") + text.substring(text.length() - maxChars);
    }

    public static void clear() {
        synchronized (LOCK) {
            if (logFile == null) {
                return;
            }
            //noinspection ResultOfMethodCallIgnored
            logFile.delete();
            //noinspection ResultOfMethodCallIgnored
            new File(logFile.getAbsolutePath() + ".1").delete();
        }
    }

    private static void append(String level, String message, Throwable error) {
        synchronized (LOCK) {
            if (logFile == null) {
                return;
            }
            try {
                StringBuilder sb = new StringBuilder();
                sb.append(LocalDateTime.now().format(TIMESTAMP))
                        .append(' ').append(level).append(' ')
                        .append(redact(message == null ? "" : message))
                        .append('\n');
                if (error != null) {
                    StringWriter sw = new StringWriter();
                    error.printStackTrace(new PrintWriter(sw));
                    sb.append(redact(sw.toString()));
                    if (sb.length() > 0 && sb.charAt(sb.length() - 1) != '\n') {
                        sb.append('\n');
                    }
                }
                byte[] bytes = sb.toString().getBytes(StandardCharsets.UTF_8);
                rotateIfNeeded(bytes.length);
                FileOutputStream out = null;
                try {
                    out = new FileOutputStream(logFile, true);
                    out.write(bytes);
                    out.flush();
                } finally {
                    if (out != null) {
                        out.close();
                    }
                }
            } catch (Exception ignored) {
                // Logging must never break an export or crash the app.
            }
        }
    }

    private static void rotateIfNeeded(long incomingBytes) {
        if (logFile.exists() && logFile.length() + incomingBytes > maxBytes) {
            File old = new File(logFile.getAbsolutePath() + ".1");
            //noinspection ResultOfMethodCallIgnored
            old.delete();
            //noinspection ResultOfMethodCallIgnored
            logFile.renameTo(old);
        }
    }

    private static String redact(String text) {
        String result = text;
        for (String secret : SECRETS) {
            if (secret == null || secret.isEmpty()) {
                continue;
            }
            if (secret.length() <= 3) {
                // A one-character secret must not replace every occurrence of
                // that character in the log. Mask short secrets only as tokens.
                String pattern = "(?<![A-Za-z0-9])" + Pattern.quote(secret)
                        + "(?![A-Za-z0-9])";
                result = result.replaceAll(pattern, "***");
            } else {
                result = result.replace(secret, "***");
            }
        }
        return result;
    }

    private static String readText(File file) {
        if (file == null || !file.exists()) {
            return "";
        }
        FileInputStream in = null;
        try {
            in = new FileInputStream(file);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (Exception ignored) {
            return "";
        } finally {
            if (in != null) {
                try {
                    in.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
    }
}
