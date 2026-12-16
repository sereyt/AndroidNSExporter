package com.sereyt.androidnsexporter.ui;

import android.content.ContentResolver;
import android.net.Uri;

import com.sereyt.androidnsexporter.core.Messages;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

/** Reads and writes a user-chosen settings file through the Storage Access Framework. */
public final class SettingsFileIo {

    private static final int MAX_BYTES = 4 * 1024 * 1024;

    private SettingsFileIo() {
    }

    public static String read(ContentResolver resolver, Uri uri) throws IOException {
        InputStream input = null;
        try {
            input = resolver.openInputStream(uri);
            if (input == null) {
                throw new IOException(Messages.get("transfer_read_failed", "Could not read the file"));
            }
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[8192];
            int total = 0;
            int n;
            while ((n = input.read(buffer)) != -1) {
                total += n;
                if (total > MAX_BYTES) {
                    throw new IOException(Messages.get("transfer_file_too_large",
                            "The settings file is too large"));
                }
                out.write(buffer, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            if (e.getMessage() != null && !e.getMessage().isEmpty()) {
                throw e;
            }
            throw new IOException(Messages.get("transfer_read_failed", "Could not read the file"));
        } finally {
            if (input != null) {
                try {
                    input.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
    }

    public static void write(ContentResolver resolver, Uri uri, String text) throws IOException {
        OutputStream output = null;
        try {
            output = resolver.openOutputStream(uri);
            if (output == null) {
                throw new IOException(Messages.get("transfer_write_failed", "Could not write the file"));
            }
            output.write(text.getBytes(StandardCharsets.UTF_8));
            output.flush();
        } catch (IOException e) {
            if (e.getMessage() != null && !e.getMessage().isEmpty()) {
                throw e;
            }
            throw new IOException(Messages.get("transfer_write_failed", "Could not write the file"));
        } finally {
            if (output != null) {
                try {
                    output.close();
                } catch (Exception ignored) {
                    // nothing to do
                }
            }
        }
    }
}
