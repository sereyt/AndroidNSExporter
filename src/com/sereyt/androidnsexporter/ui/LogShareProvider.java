package com.sereyt.androidnsexporter.ui;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.content.Context;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;

import java.io.File;
import java.io.FileNotFoundException;

/** Serves the single shareable diagnostic log without exposing app storage. */
public class LogShareProvider extends ContentProvider {

    public static final String AUTHORITY = "com.sereyt.androidnsexporter.logs";
    public static final String FILE_NAME = "diagnostics.txt";

    public static Uri shareUri() {
        return Uri.parse("content://" + AUTHORITY + "/" + FILE_NAME);
    }

    private static File file(Context context) {
        return new File(context.getCacheDir(), FILE_NAME);
    }

    @Override
    public boolean onCreate() {
        return true;
    }

    @Override
    public String getType(Uri uri) {
        return FILE_NAME.equals(uri.getLastPathSegment()) ? "text/plain" : null;
    }

    @Override
    public Cursor query(Uri uri, String[] projection, String selection,
                        String[] selectionArgs, String sortOrder) {
        if (!FILE_NAME.equals(uri.getLastPathSegment()) || getContext() == null) {
            return null;
        }
        File f = file(getContext());
        MatrixCursor cursor = new MatrixCursor(new String[]{
                OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE});
        cursor.addRow(new Object[]{FILE_NAME, f.length()});
        return cursor;
    }

    @Override
    public ParcelFileDescriptor openFile(Uri uri, String mode) throws FileNotFoundException {
        if (!FILE_NAME.equals(uri.getLastPathSegment()) || getContext() == null) {
            throw new FileNotFoundException("Unknown log file");
        }
        File f = file(getContext());
        if (!f.exists()) {
            throw new FileNotFoundException("Log file has not been prepared");
        }
        return ParcelFileDescriptor.open(f, ParcelFileDescriptor.MODE_READ_ONLY);
    }

    @Override
    public Uri insert(Uri uri, ContentValues values) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int update(Uri uri, ContentValues values, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }

    @Override
    public int delete(Uri uri, String selection, String[] selectionArgs) {
        throw new UnsupportedOperationException("Read-only provider");
    }
}
