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

    public void testFailConnecting() {
        ibWrapper.setPatientConnectTimeout(1*1000);
        ibWrapper.port += 10;
        ibWrapper.mainClient().eDisconnect();
        Assert.expectThrows(ConnectionException.class, () -> ibWrapper.patientlyConnect());
        ibWrapper.port = IBWrapper.ib_paper_port;
        ibWrapper.mainClient().eDisconnect();
    }

    public void testFailConnectingTimeout() {
        ibWrapper.port += 10;
        ibWrapper.mainClient().eDisconnect();

        ibWrapper.setPatientConnectTimeout(1*1000);
        connectAndCheck();

        ibWrapper.setPatientConnectTimeout(2*1000);
        connectAndCheck();
        ibWrapper.port = IBWrapper.ib_paper_port;
        ibWrapper.mainClient().eDisconnect();
    }

    private void connectAndCheck() {
        long now = System.currentTimeMillis();
        try {
            ibWrapper.patientlyConnect();
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("now  " + System.currentTimeMillis());
        System.out.println("wait " + (now + ibWrapper.getPatientConnectTimeout()));
        System.out.println("diff " + (System.currentTimeMillis() - (now + ibWrapper.getPatientConnectTimeout())));
        assertTrue(System.currentTimeMillis() >= now + ibWrapper.getPatientConnectTimeout());
    }

    public void testNotReady() throws ConnectionException {
        ibWrapper.port += 10;
        ibWrapper.setPatientConnectTimeout(1);
        ibWrapper.mainClient().eDisconnect();
        Assert.expectThrows(ConnectionException.class, () -> ibWrapper.patientlyConnect());
        ibWrapper.port = IBWrapper.ib_paper_port;
        ibWrapper.mainClient().eDisconnect();
    }

    public void testReady() throws Exception {
        ibWrapper.mainClient().eDisconnect();
        ibWrapper.setPatientConnectTimeout(100);
        ibWrapper.patientlyConnect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected());
    }
}
