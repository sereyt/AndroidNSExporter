package com.sereyt.androidnsexporter.data;

import com.sereyt.androidnsexporter.core.Messages;
import com.sereyt.androidnsexporter.core.TimeUtil;

import org.json.JSONArray;
import org.json.JSONObject;

import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;

import javax.crypto.AEADBadTagException;
import javax.crypto.Cipher;
import javax.crypto.SecretKeyFactory;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.PBEKeySpec;
import javax.crypto.spec.SecretKeySpec;

/** JSON format for exporting and importing profile settings. */
public final class SettingsTransfer {

    public static final String FORMAT = "settings";
    public static final String ENCRYPTED_FORMAT = "settings-encrypted";
    public static final String APP_NAME = "AndroidNSExporter";
    public static final int VERSION = 1;

    private static final String KDF = "PBKDF2WithHmacSHA256";
    private static final String CIPHER = "AES/GCM/NoPadding";
    private static final int ITERATIONS = 120_000;
    private static final int MAX_ITERATIONS = 600_000;
    private static final int SALT_BYTES = 16;
    private static final int IV_BYTES = 12;
    private static final int KEY_BITS = 256;

    private SettingsTransfer() {
    }

    static String toJson(List<Profile> profiles, String currentProfileId) throws Exception {
        JSONObject root = new JSONObject();
        root.put("app", APP_NAME);
        root.put("format", FORMAT);
        root.put("version", VERSION);
        root.put("exportedAt", TimeUtil.utcIso(System.currentTimeMillis()));
        root.put("currentProfileId", currentProfileId == null ? "" : currentProfileId);
        JSONArray array = new JSONArray();
        if (profiles != null) {
            for (Profile profile : profiles) {
                array.put(profile.toJson());
            }
        }
        root.put("profiles", array);
        return root.toString(2);
    }

    /** Encrypts the settings JSON with a password and returns the on-disk envelope. */
    public static String exportEncrypted(List<Profile> profiles, String currentProfileId,
                                         String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException(Messages.get("transfer_password_required",
                    "Enter a password"));
        }
        if (password.length() < 8) {
            throw new IllegalArgumentException(Messages.get("password_min_length",
                    "Password must be at least 8 characters"));
        }
        try {
            String plaintext = toJson(profiles, currentProfileId);
            SecureRandom random = new SecureRandom();
            byte[] salt = new byte[SALT_BYTES];
            random.nextBytes(salt);
            byte[] iv = new byte[IV_BYTES];
            random.nextBytes(iv);

            byte[] key = deriveKey(password, salt, ITERATIONS);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.ENCRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
            byte[] encrypted = cipher.doFinal(plaintext.getBytes(StandardCharsets.UTF_8));

            JSONObject root = new JSONObject();
            root.put("app", APP_NAME);
            root.put("format", ENCRYPTED_FORMAT);
            root.put("version", VERSION);
            root.put("kdf", KDF);
            root.put("iterations", ITERATIONS);
            root.put("salt", Base64.getEncoder().encodeToString(salt));
            root.put("cipher", CIPHER);
            root.put("iv", Base64.getEncoder().encodeToString(iv));
            root.put("data", Base64.getEncoder().encodeToString(encrypted));
            return root.toString(2);
        } catch (Exception e) {
            throw new IllegalArgumentException(Messages.get("transfer_encrypt_failed",
                    "Could not encrypt the settings file"));
        }
    }

    /** Decrypts an encrypted settings envelope and parses the inner settings object. */
    public static ImportData parseEncrypted(String text, String password) {
        if (password == null || password.isEmpty()) {
            throw new IllegalArgumentException(Messages.get("transfer_password_required",
                    "Enter a password"));
        }
        JSONObject root;
        try {
            root = new JSONObject(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(Messages.get("transfer_invalid_file",
                    "The file is not a valid AndroidNSExporter settings export"));
        }
        if (!ENCRYPTED_FORMAT.equals(root.optString("format", ""))) {
            throw new IllegalArgumentException(Messages.get("transfer_not_encrypted",
                    "The file is not an encrypted AndroidNSExporter settings file"));
        }
        int version = root.optInt("version", 0);
        String kdf = root.optString("kdf", "");
        String cipherName = root.optString("cipher", "");
        int iterations = root.optInt("iterations", 0);
        if (version != VERSION || !KDF.equals(kdf) || !CIPHER.equals(cipherName)
                || iterations < 10_000 || iterations > MAX_ITERATIONS) {
            throw new IllegalArgumentException(Messages.get("transfer_unsupported_encryption",
                    "Unsupported encryption format"));
        }
        byte[] salt;
        byte[] iv;
        byte[] encrypted;
        try {
            salt = Base64.getDecoder().decode(root.optString("salt", ""));
            iv = Base64.getDecoder().decode(root.optString("iv", ""));
            encrypted = Base64.getDecoder().decode(root.optString("data", ""));
        } catch (Exception e) {
            throw new IllegalArgumentException(Messages.get("transfer_decrypt_failed",
                    "Could not decrypt the file. The password is wrong or the file is corrupted."));
        }
        if (salt.length != SALT_BYTES || iv.length != IV_BYTES || encrypted.length == 0) {
            throw new IllegalArgumentException(Messages.get("transfer_unsupported_encryption",
                    "Unsupported encryption format"));
        }
        byte[] plaintext;
        try {
            byte[] key = deriveKey(password, salt, iterations);
            Cipher cipher = Cipher.getInstance(CIPHER);
            cipher.init(Cipher.DECRYPT_MODE, new SecretKeySpec(key, "AES"),
                    new GCMParameterSpec(128, iv));
            plaintext = cipher.doFinal(encrypted);
        } catch (AEADBadTagException e) {
            throw new IllegalArgumentException(Messages.get("transfer_decrypt_failed",
                    "Could not decrypt the file. The password is wrong or the file is corrupted."));
        } catch (Exception e) {
            throw new IllegalArgumentException(Messages.get("transfer_decrypt_failed",
                    "Could not decrypt the file. The password is wrong or the file is corrupted."));
        }
        return parse(new String(plaintext, StandardCharsets.UTF_8));
    }

    private static byte[] deriveKey(String password, byte[] salt, int iterations)
            throws Exception {
        PBEKeySpec spec = new PBEKeySpec(password.toCharArray(), salt, iterations, KEY_BITS);
        try {
            SecretKeyFactory factory = SecretKeyFactory.getInstance(KDF);
            return factory.generateSecret(spec).getEncoded();
        } finally {
            spec.clearPassword();
        }
    }

    static ImportData parse(String text) {
        JSONObject root;
        try {
            root = new JSONObject(text);
        } catch (Exception e) {
            throw new IllegalArgumentException(Messages.get("transfer_invalid_file",
                    "The file is not a valid AndroidNSExporter settings export"));
        }
        String format = root.optString("format", "");
        if (!FORMAT.equals(format)) {
            throw new IllegalArgumentException(Messages.get("transfer_invalid_format",
                    "The file is not an AndroidNSExporter settings export"));
        }
        int version = root.optInt("version", 0);
        if (version < 1 || version > VERSION) {
            throw new IllegalArgumentException(Messages.get("transfer_unsupported_version",
                    "Unsupported settings file version"));
        }
        JSONArray array = root.optJSONArray("profiles");
        if (array == null || array.length() == 0) {
            throw new IllegalArgumentException(Messages.get("transfer_no_profiles",
                    "The settings file contains no profiles"));
        }
        List<Profile> profiles = new ArrayList<>();
        for (int i = 0; i < array.length(); i++) {
            JSONObject object = array.optJSONObject(i);
            if (object != null) {
                profiles.add(Profile.fromJson(object));
            }
        }
        if (profiles.isEmpty()) {
            throw new IllegalArgumentException(Messages.get("transfer_no_profiles",
                    "The settings file contains no profiles"));
        }
        ImportData data = new ImportData();
        data.profiles = profiles;
        data.currentProfileId = root.optString("currentProfileId", "");
        return data;
    }

    public static class ImportData {
        public List<Profile> profiles;
        public String currentProfileId;
    }
}
