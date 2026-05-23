package com.dotstar.dstrader;

import org.testng.Assert;
import org.testng.annotations.Test;

import java.time.LocalDate;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;

/**
 * Unit tests for the pure gap-alert decision logic in {@link AssetReportRun}.
 * The email/IB side effects are not exercised here.
 */
@Test
public class TestAssetReportRunGaps {

    public void excludesTodayKeepsPastGaps() {
        LocalDate today = LocalDate.of(2026, 5, 22);
        List<String> missing = Arrays.asList("2026-05-20", "2026-05-21", "2026-05-22");
        List<String> past = AssetReportRun.unfilledPastGaps(missing, today);
        Assert.assertEquals(past, Arrays.asList("2026-05-20", "2026-05-21"),
                "today should be excluded, prior trading days retained");
    }

    public void emptyWhenOnlyTodayMissing() {
        LocalDate today = LocalDate.of(2026, 5, 22);
        List<String> past = AssetReportRun.unfilledPastGaps(
                Collections.singletonList("2026-05-22"), today);
        Assert.assertTrue(past.isEmpty(),
                "today-only is the expected pre-post state, not a gap");
    }

    public void keepsAllWhenNoneAreToday() {
        LocalDate today = LocalDate.of(2026, 5, 22);
        List<String> missing = Arrays.asList("2026-04-01", "2026-04-02");
        Assert.assertEquals(AssetReportRun.unfilledPastGaps(missing, today), missing);
    }

    public void nullMissingDatesIsEmpty() {
        Assert.assertTrue(AssetReportRun.unfilledPastGaps(null, LocalDate.now()).isEmpty());
    }

    public void emptyMissingDatesIsEmpty() {
        Assert.assertTrue(
                AssetReportRun.unfilledPastGaps(Collections.emptyList(), LocalDate.now()).isEmpty());
    }

    public void thresholdDefaultsToZeroWhenEnvUnset() {
        // GAP_ALERT_THRESHOLD is not set in the test environment.
        if (System.getenv("GAP_ALERT_THRESHOLD") == null) {
            Assert.assertEquals(AssetReportRun.gapAlertThreshold(), 0);
        }
    }
}
