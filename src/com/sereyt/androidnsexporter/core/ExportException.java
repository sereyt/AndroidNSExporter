package com.sereyt.androidnsexporter.core;

/** Failure of an export step, classified so the UI does not parse translated text. */
public class ExportException extends Exception {

    public enum Source {
        APP, NIGHTSCOUT, LIBREVIEW
    }

    public enum Kind {
        VALIDATION, NETWORK, HTTP, AUTH, WRONG_DEVICE, INVALID_RESPONSE, SERVICE, OTHER
    }

    private final Source source;
    private final Kind kind;
    private final int httpCode;

    public ExportException(String message) {
        this(Source.APP, Kind.OTHER, 0, message, null);
    }

    public ExportException(String message, Throwable cause) {
        this(Source.APP, Kind.OTHER, 0, message, cause);
    }

    public ExportException(Source source, Kind kind, int httpCode, String message) {
        this(source, kind, httpCode, message, null);
    }

    public ExportException(Source source, Kind kind, int httpCode, String message,
                           Throwable cause) {
        super(message, cause);
        this.source = source == null ? Source.APP : source;
        this.kind = kind == null ? Kind.OTHER : kind;
        this.httpCode = httpCode;
    }

    public Source getSource() {
        return source;
    }

    public Kind getKind() {
        return kind;
    }

    public int getHttpCode() {
        return httpCode;
    }
}
