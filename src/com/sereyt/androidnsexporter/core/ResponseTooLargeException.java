package com.sereyt.androidnsexporter.core;

import java.io.IOException;

/** Raised when an HTTP response exceeds the client-side safety limit. */
public class ResponseTooLargeException extends IOException {

    public static final int MAX_RESPONSE_BYTES = 32 * 1024 * 1024;

    public ResponseTooLargeException() {
        super("response exceeds " + MAX_RESPONSE_BYTES + " bytes");
    }
}
