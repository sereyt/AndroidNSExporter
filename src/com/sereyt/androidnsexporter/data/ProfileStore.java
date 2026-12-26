package com.sereyt.androidnsexporter.data;

import android.content.Context;

import com.sereyt.androidnsexporter.core.DiagLog;
import com.sereyt.androidnsexporter.core.Messages;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.FileOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.List;

/** Stores all profiles in the app-private files directory. */
public class ProfileStore {

    private static final String FILE_NAME = "profiles.json";
    private static final Object LOCK = new Object();

    private final Context context;
    private final List<Profile> profiles = new ArrayList<>();
    private String currentId = "";
    private String loadError = "";

    public ProfileStore(Context context) {
        this.context = context.getApplicationContext();
        load();
    }

    private void load() {
        synchronized (LOCK) {
            profiles.clear();
            currentId = "";
            loadError = "";
            loadLocked();
        }
    }

    private void loadLocked() {
        File file = new File(context.getFilesDir(), FILE_NAME);
        if (!file.exists()) {
            return;
        }
        try {
            String text = readFile(file);
            JSONObject root = new JSONObject(text);
            currentId = root.optString("currentProfileId", "");
            JSONArray arr = root.optJSONArray("profiles");
            if (arr != null) {
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject o = arr.optJSONObject(i);
                    if (o != null) {
                        profiles.add(Profile.fromJson(o));
                    }
                }
            }
            if (currentId.isEmpty() || findById(currentId) == null) {
                currentId = profiles.isEmpty() ? "" : profiles.get(0).id;
            }
        } catch (Exception e) {
            // Do not log the exception text or the file contents: the profile
            // file contains credentials and a JSON parse error can echo them.
            File backup = backupCorrupt(file);
            if (backup != null) {
                loadError = Messages.get("store_load_failed_backup",
                        "Could not read profiles. The damaged file was saved as %1$s",
                        backup.getName());
                DiagLog.error("Profile store load failed; damaged file moved to "
                        + backup.getName());
            } else {
                loadError = Messages.get("store_load_failed", "Could not read profiles");
                DiagLog.error("Profile store load failed (profile file is unreadable)");
            }
            profiles.clear();
            currentId = "";
        }
    }

    public String getLoadError() {
        return loadError;
    }

    public List<Profile> getProfiles() {
        return new ArrayList<>(profiles);
    }

    public Profile findById(String id) {
        if (id == null) {
            return null;
        }
        for (Profile p : profiles) {
            if (id.equals(p.id)) {
                return p;
            }
        }
        return null;
    }

    public Profile getCurrent() {
        Profile p = findById(currentId);
        if (p == null && !profiles.isEmpty()) {
            p = profiles.get(0);
        }
        return p;
    }

    public String getCurrentId() {
        Profile p = getCurrent();
        return p == null ? "" : p.id;
    }

    public boolean isEmpty() {
        return profiles.isEmpty();
    }

    public void setCurrent(String id) throws IOException {
        synchronized (LOCK) {
            load();
            if (findById(id) == null) {
                throw new IOException(Messages.get("store_profile_not_found", "Profile not found"));
            }
            currentId = id;
            save();
        }
    }

    public void addOrUpdate(Profile profile) throws IOException {
        synchronized (LOCK) {
            load();
            if (profile == null) {
                throw new IOException(Messages.get("store_empty_profile", "Empty profile"));
            }
            if (profile.id == null || profile.id.isEmpty()) {
                profile.id = Profile.newProfile().id;
            }
            Profile existing = findById(profile.id);
            if (existing != null && profile.lastExportToMillis < existing.lastExportToMillis) {
                profile.lastExportToMillis = existing.lastExportToMillis;
            }
            boolean found = false;
        for (int i = 0; i < profiles.size(); i++) {
            if (profiles.get(i).id.equals(profile.id)) {
                profiles.set(i, profile);
                found = true;
                break;
            }
        }
        if (!found) {
            profiles.add(profile);
        }
            if (currentId.isEmpty() || findById(currentId) == null) {
                currentId = profile.id;
            }
            save();
        }
    }

    public void delete(String id) throws IOException {
        synchronized (LOCK) {
            load();
            for (int i = profiles.size() - 1; i >= 0; i--) {
                if (profiles.get(i).id.equals(id)) {
                    profiles.remove(i);
                }
            }
            if (id != null && id.equals(currentId)) {
                currentId = profiles.isEmpty() ? "" : profiles.get(0).id;
            }
            save();
        }
    }

    /** Updates only the export cursor without touching user-edited fields. */
    public Profile setLastExportToMillis(String id, long value) throws IOException {
        synchronized (LOCK) {
            load();
            Profile profile = findById(id);
            if (profile == null) {
                return null;
            }
            profile.lastExportToMillis = value;
            save();
            return profile;
        }
    }

    /** Updates the cursor and clears the schedule failure counter. */
    public Profile recordScheduleSuccess(String id, long cursor) throws IOException {
        synchronized (LOCK) {
            load();
            Profile profile = findById(id);
            if (profile == null) {
                return null;
            }
            profile.lastExportToMillis = cursor;
            profile.scheduleFailureCount = 0;
            save();
            return profile;
        }
    }

    public Profile clearScheduleFailures(String id) throws IOException {
        synchronized (LOCK) {
            load();
            Profile profile = findById(id);
            if (profile == null) {
                return null;
            }
            if (profile.scheduleFailureCount != 0) {
                profile.scheduleFailureCount = 0;
                save();
            }
            return profile;
        }
    }

    /**
     * Atomically records a permanent scheduled failure. Returns null when the
     * profile is missing or the schedule is already disabled. The returned
     * profile has scheduleEnabled=false when the pause threshold was reached.
     */
    public Profile recordScheduleFailure(String id, int maxFailures) throws IOException {
        synchronized (LOCK) {
            load();
            Profile profile = findById(id);
            if (profile == null || !profile.scheduleEnabled) {
                return null;
            }
            profile.scheduleFailureCount++;
            if (profile.scheduleFailureCount >= maxFailures) {
                profile.scheduleEnabled = false;
                profile.scheduleFailureCount = 0;
            }
            save();
            return profile;
        }
    }

    public boolean nameTaken(String name, String exceptId) {
        if (name == null) {
            return false;
        }
        String candidate = name.trim();
        for (Profile p : profiles) {
            if (exceptId != null && exceptId.equals(p.id)) {
                continue;
            }
            if (p.name != null && p.name.trim().equalsIgnoreCase(candidate)) {
                return true;
            }
        }
        return false;
    }

    private void save() throws IOException {
        synchronized (LOCK) {
            saveLocked();
        }
    }

    private void saveLocked() throws IOException {
        JSONObject root = new JSONObject();
        try {
            root.put("currentProfileId", currentId == null ? "" : currentId);
            JSONArray arr = new JSONArray();
            for (Profile p : profiles) {
                arr.put(p.toJson());
            }
            root.put("profiles", arr);
        } catch (Exception e) {
            throw new IOException(Messages.get("store_save_failed", "Could not save profiles"));
        }
        File file = new File(context.getFilesDir(), FILE_NAME);
        File tmp = new File(context.getFilesDir(), FILE_NAME + ".tmp");
        FileOutputStream out = null;
        try {
            out = new FileOutputStream(tmp);
            out.write(root.toString().getBytes(StandardCharsets.UTF_8));
            out.flush();
            out.getFD().sync();
        } finally {
            if (out != null) {
                out.close();
            }
        }
        // On Android/Linux renameTo replaces an existing target atomically,
        // so there is no window in which the profile file is missing.
        if (!tmp.renameTo(file)) {
            // Last-resort direct write so data is not lost.
            FileOutputStream direct = null;
            try {
                direct = new FileOutputStream(file);
                direct.write(root.toString().getBytes(StandardCharsets.UTF_8));
                direct.flush();
                direct.getFD().sync();
            } finally {
                if (direct != null) {
                    direct.close();
                }
            }
            //noinspection ResultOfMethodCallIgnored
            tmp.delete();
        }
        // Keep the file owner-only where the filesystem supports it.
        try {
            file.setReadable(true, true);
            file.setWritable(true, true);
        } catch (Exception ignored) {
        }
    }

    private static File backupCorrupt(File file) {
        if (file == null || !file.exists()) {
            return null;
        }
        File parent = file.getParentFile();
        if (parent == null) {
            return null;
        }
        File backup = new File(parent, FILE_NAME + ".corrupt-"
                + System.currentTimeMillis());
        if (file.renameTo(backup)) {
            pruneCorrupt(parent);
            return backup;
        }
        // If rename is not possible, copy the bytes so the next save does not
        // destroy the only recoverable copy.
        FileInputStream in = null;
        FileOutputStream out = null;
        try {
            in = new FileInputStream(file);
            out = new FileOutputStream(backup);
            byte[] buffer = new byte[8192];
            int n;
            while ((n = in.read(buffer)) != -1) {
                out.write(buffer, 0, n);
            }
            out.flush();
            out.getFD().sync();
            in.close();
            in = null;
            out.close();
            out = null;
            //noinspection ResultOfMethodCallIgnored
            file.delete();
            pruneCorrupt(parent);
            return backup;
        } catch (Exception e) {
            return null;
        } finally {
            try {
                if (in != null) in.close();
            } catch (Exception ignored) {
            }
            try {
                if (out != null) out.close();
            } catch (Exception ignored) {
            }
        }
    }

    private static void pruneCorrupt(File parent) {
        File[] files = parent.listFiles();
        if (files == null) {
            return;
        }
        ArrayList<File> backups = new ArrayList<>();
        for (File f : files) {
            if (f.getName().startsWith(FILE_NAME + ".corrupt-")) {
                backups.add(f);
            }
        }
        if (backups.size() <= 3) {
            return;
        }
        Collections.sort(backups, new Comparator<File>() {
            @Override
            public int compare(File a, File b) {
                return Long.compare(b.lastModified(), a.lastModified());
            }
        });
        for (int i = 3; i < backups.size(); i++) {
            //noinspection ResultOfMethodCallIgnored
            backups.get(i).delete();
        }
    }

    private static String readFile(File file) throws IOException {
        FileInputStream in = new FileInputStream(file);
        try {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[8192];
            int n;
            while ((n = in.read(buf)) != -1) {
                out.write(buf, 0, n);
            }
            return new String(out.toByteArray(), StandardCharsets.UTF_8);
        } finally {
            in.close();
        }
    }
}
