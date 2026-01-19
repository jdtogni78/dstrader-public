package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.util.stream.Collectors;
import java.util.stream.Stream;

@Test
public class TestIBWrapper {
    public void testUnsubscribed() {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.error(-1, 2100, "API client has been unsubscribed from account data.");
        //Error id=-1 code=2100 msg=API client has been unsubscribed from account data.

        // should only log on IBWrapper
    }

    public void test513() {
        RunReport.clear();
        Assert.assertEquals(RunReport.errorCount(), 0);
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.setPatientConnectTimeout(0);
        ibWrapper.error(-1, 513, "Account Update Request Sending Error -java.net.SocketException: Broken pipe");
        Stream<String> notFailedToConnect = RunReport.getErrors().stream()
                .filter(s -> !s.contains("Failed to connect"))
                .filter(s -> !s.contains("Cannot connect"));
//        System.out.println(notFailedToConnect.collect(Collectors.joining("\n")));
        Assert.assertEquals(notFailedToConnect.count(), 0);
    }

    // no exception
    public void testOrderReportNullPlan() {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.getOrderStatusController().report(null);
    }

    public void testHistoricalDataRequestTracking() {
        RunReport.clear();
        IBWrapper ibWrapper = new IBWrapper();

        // Register a historical data request
        ibWrapper.registerHistoricalDataRequest(9726, "BTC", "20260118 10:00:00 America/Los_Angeles", "1 D");

        // Simulate error for that request - should include symbol and period info
        ibWrapper.error(9726, 366, "No historical data query found for ticker id:9726");

        // Check that the error was logged with the request info
        Assert.assertEquals(RunReport.errorCount(), 1);
        String error = RunReport.getErrors().get(0);
        System.out.println("error = " + error);
        Assert.assertTrue(error.contains("BTC"), "Error should contain symbol BTC");
        Assert.assertTrue(error.contains("20260118"), "Error should contain query time");
        Assert.assertTrue(error.contains("1 D"), "Error should contain duration");
    }

    public void testHistoricalDataRequestTracking_ClearAfterUse() {
        RunReport.clear();
        IBWrapper ibWrapper = new IBWrapper();

        // Register and then clear
        ibWrapper.registerHistoricalDataRequest(1234, "SPXL", "20260118 10:00:00", "5 D");
        ibWrapper.clearHistoricalDataRequest(1234);

        // Error should not contain the cleared request info
        ibWrapper.error(1234, 366, "No historical data query found for ticker id:1234");

        String error = RunReport.getErrors().get(0);
        // Since request was cleared, it should fall back to portfolio lookup (which will be null)
        // so it should NOT contain the symbol from the registered request
        Assert.assertFalse(error.contains("SPXL 20260118"), "Error should not contain cleared request info");
    }

    public void testError10299_IsWarnLevel() {
        RunReport.clear();
        IBWrapper ibWrapper = new IBWrapper();

        // Error 10299 should be logged as warn, not added to RunReport errors
        ibWrapper.error(1, 10299, "Expected what to show is AGGTRADES, please use that instead of TRADES.");

        Assert.assertEquals(RunReport.errorCount(), 0, "10299 should not be logged as error");
    }

}
