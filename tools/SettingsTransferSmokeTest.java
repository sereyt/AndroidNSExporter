package com.sereyt.androidnsexporter.data;

import java.util.Arrays;

/** Round-trips the settings export format and checks that secrets survive. */
public class SettingsTransferSmokeTest {

    public static void main(String[] args) throws Exception {
        Profile first = new Profile();
        first.id = "first-id";
        first.name = "Alpha";
        first.nsUrl = "https://example.test";
        first.nsApiToken = "token-value";
        first.lvUsername = "user@example.test";
        first.lvPassword = "secret-value";
        first.uniqueIdentifier = "123E4567-E89B-12D3-A456-426614174000";
        first.lastExportToMillis = 1234567890123L;
        first.scheduleEnabled = true;
        first.scheduleIntervalMin = 15;
        first.scheduleFailureCount = 2;

        Profile second = new Profile();
        second.id = "second-id";
        second.name = "Beta";
        second.nsUrl = "https://second.test";

        String json = SettingsTransfer.toJson(Arrays.asList(first, second), "first-id");
        SettingsTransfer.ImportData data = SettingsTransfer.parse(json);
        if (data.profiles.size() != 2) {
            throw new AssertionError("profile count: " + data.profiles.size());
        }
        Profile copy = data.profiles.get(0);
        if (!"Alpha".equals(copy.name)
                || !"https://example.test".equals(copy.nsUrl)
                || !"token-value".equals(copy.nsApiToken)
                || !"secret-value".equals(copy.lvPassword)
                || !first.uniqueIdentifier.equals(copy.uniqueIdentifier)
                || copy.lastExportToMillis != first.lastExportToMillis
                || !copy.scheduleEnabled || copy.scheduleIntervalMin != 15
                || copy.scheduleFailureCount != 2) {
            throw new AssertionError("settings round-trip lost a field");
        }
        if (!"first-id".equals(data.currentProfileId)) {
            throw new AssertionError("current profile id was not preserved");
        }
        boolean rejected = false;
        try {
            SettingsTransfer.parse("{\"format\":\"other\"}");
        } catch (IllegalArgumentException e) {
            rejected = true;
        }
        if (!rejected) {
            throw new AssertionError("invalid format was accepted");
        }

        Profile badRange = new Profile();
        badRange.id = "bad-range";
        badRange.name = "Bad Target";
        badRange.targetHigh = 9999;
        boolean rangeRejected = false;
        try {
            SettingsTransfer.parse(SettingsTransfer.toJson(Arrays.asList(badRange), "bad-range"));
        } catch (IllegalArgumentException e) {
            rangeRejected = true;
            if (!e.getMessage().contains("Bad Target")) {
                throw new AssertionError("range error did not identify the profile: "
                        + e.getMessage());
            }
        }
        if (!rangeRejected) {
            throw new AssertionError("out-of-range target was accepted on import");
        }

        String password = "correct horse battery staple";
        String encrypted = SettingsTransfer.exportEncrypted(Arrays.asList(first, second),
                "first-id", password);
        if (encrypted.contains("token-value") || encrypted.contains("secret-value")
                || encrypted.contains("Alpha") || encrypted.contains("example.test")) {
            throw new AssertionError("encrypted export contains plaintext secrets");
        }
        SettingsTransfer.ImportData decrypted = SettingsTransfer.parseEncrypted(encrypted, password);
        if (decrypted.profiles.size() != 2
                || !"token-value".equals(decrypted.profiles.get(0).nsApiToken)
                || !"secret-value".equals(decrypted.profiles.get(0).lvPassword)
                || !"first-id".equals(decrypted.currentProfileId)) {
            throw new AssertionError("encrypted round-trip lost a field");
        }
        boolean wrongPasswordRejected = false;
        try {
            SettingsTransfer.parseEncrypted(encrypted, "wrong password");
        } catch (IllegalArgumentException e) {
            wrongPasswordRejected = true;
        }
        if (!wrongPasswordRejected) {
            throw new AssertionError("wrong password was accepted");
        }
        boolean plaintextRejected = false;
        try {
            SettingsTransfer.parseEncrypted(json, password);
        } catch (IllegalArgumentException e) {
            plaintextRejected = true;
        }
        if (!plaintextRejected) {
            throw new AssertionError("unencrypted settings were accepted for password import");
        }
        boolean tooManyIterationsRejected = false;
        try {
            SettingsTransfer.parseEncrypted(
                    "{\"format\":\"settings-encrypted\",\"version\":1,"
                            + "\"kdf\":\"PBKDF2WithHmacSHA256\",\"iterations\":700000,"
                            + "\"salt\":\"\",\"cipher\":\"AES/GCM/NoPadding\","
                            + "\"iv\":\"\",\"data\":\"\"}",
                    password);
        } catch (IllegalArgumentException e) {
            tooManyIterationsRejected = true;
        }
        if (!tooManyIterationsRejected) {
            throw new AssertionError("excessive PBKDF2 iterations were accepted");
        }
        boolean shortPasswordRejected = false;
        try {
            SettingsTransfer.exportEncrypted(Arrays.asList(first), "first-id", "short");
        } catch (IllegalArgumentException e) {
            shortPasswordRejected = true;
        }
        if (!shortPasswordRejected) {
            throw new AssertionError("short export password was accepted");
        }
        boolean legacyFormatRejected = false;
        try {
            SettingsTransfer.parse("{\"format\":\"androidnsexporter-settings\","
                    + "\"version\":1,\"profiles\":[{}]}");
        } catch (IllegalArgumentException e) {
            legacyFormatRejected = true;
        }
        if (!legacyFormatRejected) {
            throw new AssertionError("legacy plaintext format was accepted");
        }
        System.out.println("settings transfer ok");
    }
}
