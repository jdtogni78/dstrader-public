package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.RunReport;
import org.testng.Assert;
import org.testng.annotations.Test;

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
        ibWrapper.error(-1, 513, "Account Update Request Sending Error -java.net.SocketException: Broken pipe");
        Assert.assertEquals(RunReport.errorCount(), 0);
    }

    // no exception
    public void testOrderReportNullPlan() {
        IBWrapper ibWrapper = new IBWrapper();
        ibWrapper.getOrderStatusController().report(null);
    }

}
