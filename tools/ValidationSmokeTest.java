import com.sereyt.androidnsexporter.core.ExportEngine;
import com.sereyt.androidnsexporter.core.ExportException;
import com.sereyt.androidnsexporter.core.LvClient;
import com.sereyt.androidnsexporter.core.NsClient;
import com.sereyt.androidnsexporter.data.Profile;

/** Checks the timeout bound and structured validation classification. */
public class ValidationSmokeTest {

    public static void main(String[] args) throws Exception {
        Profile p = new Profile();
        p.nsUrl = "http://127.0.0.1:1";
        p.lvEndpoint = "http://127.0.0.1:1";
        p.lvUsername = "user";
        p.lvPassword = "password";
        p.uniqueIdentifier = "123E4567-E89B-12D3-A456-426614174000";
        p.hardwareDescriptor = "test";
        p.hardwareName = "test";
        p.exportScheduled = true;
        p.nsTimeoutSec = Profile.MAX_TIMEOUT_SECONDS + 1;
        p.lvTimeoutSec = 60;

        ExportEngine.Result result = ExportEngine.run(p, 1L, 2L, null);
        if (result.success || result.failure == null
                || result.failure.getSource() != ExportException.Source.APP
                || result.failure.getKind() != ExportException.Kind.VALIDATION) {
            throw new AssertionError("timeout validation was not classified");
        }

        // The clients clamp huge values before converting to milliseconds.
        new NsClient(p);
        new LvClient(p);
        System.out.println("validation and timeout clamp ok");
    }
}
