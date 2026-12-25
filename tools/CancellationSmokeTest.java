import com.sereyt.androidnsexporter.core.ExportEngine;
import com.sereyt.androidnsexporter.data.Profile;

/** Verifies cooperative cancellation before any scheduled network work starts. */
public class CancellationSmokeTest {
    public static void main(String[] args) {
        Profile profile = Profile.newProfile();
        profile.nsUrl = "https://example.invalid";
        profile.lvEndpoint = "https://example.invalid";
        profile.lvUsername = "user";
        profile.lvPassword = "password";
        profile.hardwareDescriptor = "test-device";

        final int[] checks = {0};
        ExportEngine.Cancellation cancellation = new ExportEngine.Cancellation() {
            @Override
            public boolean isCancelled() {
                checks[0]++;
                return checks[0] >= 2;
            }
        };
        long from = 1700000000000L;
        ExportEngine.Result result = ExportEngine.run(profile, from, from + 3600000L,
                null, cancellation);
        if (!result.cancelled || result.success || result.failure != null || result.empty
                || checks[0] < 2) {
            throw new AssertionError("cancellation was not honored before network access");
        }
        System.out.println("cancellation ok");
    }
}
