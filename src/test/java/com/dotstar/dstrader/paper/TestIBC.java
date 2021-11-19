package com.dotstar.dstrader.paper;

//import ibcalpha.ibc.IbcGateway;
import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import org.testng.Assert;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.testng.AssertJUnit.assertTrue;

@Test
public class TestIBC {

    private IBWrapper ibWrapper;

    @BeforeMethod
    public void setup() {
        ibWrapper = new IBWrapper();
    }

    public void testReady() throws Exception {
        ibWrapper.mainClient().eDisconnect();
        ibWrapper.setPatientConnectTimeout(100);
        ibWrapper.patientlyConnect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected());
        ibWrapper.disconnect();
    }
}
