import com.sereyt.androidnsexporter.core.Downsample;
import com.sereyt.androidnsexporter.core.GlucoseEntry;
import com.sereyt.androidnsexporter.core.HttpText;
import com.sereyt.androidnsexporter.core.TimeUtil;
import com.sereyt.androidnsexporter.core.Transform;
import com.sereyt.androidnsexporter.core.Treatment;

import org.json.JSONObject;

/** Deterministic checks for pure mapping, time, HTML and downsampling helpers. */
public class PureLogicSmokeTest {

    public static void main(String[] args) throws Exception {
        if (TimeUtil.parseTimestamp(null) != null
                || TimeUtil.parseTimestamp("garbage") != null
                || TimeUtil.parseTimestamp(1700000000000.9) != 1700000000000L
                || TimeUtil.parseTimestamp("1700000000000") != 1700000000000L
                || !TimeUtil.parseTimestamp("2026-12-01T00:00:00Z")
                .equals(TimeUtil.parseTimestamp("2026-12-01T03:00:00+03:00"))) {
            throw new AssertionError("timestamp parsing failed");
        }
        if (!"Bad & Worse".equals(HttpText.detail(
                "<html><title>Bad &amp; Worse</title></html>", 100))) {
            throw new AssertionError("HTML title decoding failed");
        }
        if (!"&lt;b&gt;".equals(HttpText.excerpt("&amp;lt;b&amp;gt;", 100))) {
            throw new AssertionError("entity order caused double decoding");
        }
        if (!"Bad thing".equals(HttpText.detail("{\"message\":\"Bad <b>thing</b>\"}", 100))) {
            throw new AssertionError("JSON message cleanup failed");
        }

        GlucoseEntry g = new GlucoseEntry();
        g.timestampMs = 1700000000000L;
        g.factoryTimestampMs = g.timestampMs;
        g.sgv = 40;
        g.direction = "FortyFiveUp";
        JSONObject low = Transform.toScheduled(g);
        if (!"true".equals(low.getJSONObject("extendedProperties")
                .getString("lowOutOfRange"))
                || !"false".equals(low.getJSONObject("extendedProperties")
                .getString("highOutOfRange"))
                || low.getLong("recordNumber")
                != Transform.RECORD_SCHEDULED + g.timestampMs / 1000L) {
            throw new AssertionError("low boundary/recordNumber mapping failed");
        }
        g.sgv = 400;
        JSONObject high = Transform.toScheduled(g);
        if (!"false".equals(high.getJSONObject("extendedProperties")
                .getString("lowOutOfRange"))
                || !"true".equals(high.getJSONObject("extendedProperties")
                .getString("highOutOfRange"))) {
            throw new AssertionError("high boundary mapping failed");
        }
        Treatment t = new Treatment();
        t.createdAtMs = g.timestampMs;
        t.insulin = 1.0;
        t.insulinInjections = "[{\"insulin\":\"Lantus\",\"units\":1}]";
        if (!"LongActing".equals(Transform.toInsulin(t).getString("insulinType"))) {
            throw new AssertionError("long-acting insulin mapping failed");
        }
        t.insulinInjections = "[{\"insulin\":\"Fiasp\",\"units\":1}]";
        if (!"RapidActing".equals(Transform.toInsulin(t).getString("insulinType"))) {
            throw new AssertionError("rapid-acting insulin mapping failed");
        }

        Downsample d = new Downsample(300_000L);
        if (!d.keep(1_000L)
                || d.keep(301_000L)
                || !d.keep(301_001L)
                || !d.keep(601_002L)) {
            throw new AssertionError("downsample boundary failed");
        }
        System.out.println("pure logic ok");
    }
}
