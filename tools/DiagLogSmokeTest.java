import com.sereyt.androidnsexporter.core.DiagLog;

import java.io.File;

/** Verifies masking, rotation and clearing of the diagnostic log. */
public class DiagLogSmokeTest {

    public static void main(String[] args) throws Exception {
        File file = new File("/tmp/androidnsexporter-diaglog-test.log");
        //noinspection ResultOfMethodCallIgnored
        file.delete();
        //noinspection ResultOfMethodCallIgnored
        new File(file.getAbsolutePath() + ".1").delete();

        DiagLog.init(file, 1024);
        DiagLog.registerSecret("super-secret-token-123");
        DiagLog.registerSecret("QZ");
        DiagLog.registerSecret("x");
        DiagLog.info("plain message");
        DiagLog.info("short QZ token");
        DiagLog.info("one x and xxxxx");
        DiagLog.info("message with super-secret-token-123 inside");
        DiagLog.error("failure", new RuntimeException("token super-secret-token-123"));

        String initial = DiagLog.readAll();
        if (initial.contains("super-secret-token-123")) {
            throw new AssertionError("secret leaked into the log");
        }
        if (!initial.contains("***")) {
            throw new AssertionError("secret was not masked");
        }
        if (initial.contains("QZ")) {
            throw new AssertionError("short secret leaked into the log");
        }
        if (!initial.contains("one *** and xxxxx")) {
            throw new AssertionError("short secret was not masked as a token");
        }
        if (!initial.contains("plain message")) {
            throw new AssertionError("plain line missing");
        }

        for (int i = 0; i < 100; i++) {
            DiagLog.info("rotation line " + i + " " + "x".repeat(40));
        }
        String all = DiagLog.readAll();
        if (all.contains("super-secret-token-123")) {
            throw new AssertionError("secret leaked after rotation");
        }
        if (!new File(file.getAbsolutePath() + ".1").exists()) {
            throw new AssertionError("rotated log file not created");
        }
        System.out.println("masking and rotation ok, size=" + all.length());

        DiagLog.clear();
        if (!DiagLog.readAll().isEmpty()) {
            throw new AssertionError("log not cleared");
        }
        System.out.println("clear ok");
    }
}
