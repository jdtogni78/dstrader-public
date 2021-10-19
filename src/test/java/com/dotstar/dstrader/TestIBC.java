package com.dotstar.dstrader;

//import ibcalpha.ibc.IbcGateway;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import org.testng.Assert;
import org.testng.annotations.Test;

import static org.testng.AssertJUnit.assertTrue;

@Test
public class TestIBC {

    @Test()
    public void testFailConnecting() {
        IBWrapper.setPatientConnectTimeout(1*1000);
        IBWrapper.port += 10;
        IBWrapper.mainClient().eDisconnect();
        Assert.expectThrows(ConnectionException.class, () -> IBWrapper.mainWrapper().patientlyConnect());
        IBWrapper.port = IBWrapper.ib_paper_port;
        IBWrapper.mainClient().eDisconnect();
    }

    public void testFailConnectingTimeout() {
        IBWrapper.port += 10;
        IBWrapper.mainClient().eDisconnect();

        IBWrapper.setPatientConnectTimeout(1*1000);
        connectAndCheck();

        IBWrapper.setPatientConnectTimeout(2*1000);
        connectAndCheck();
        IBWrapper.port = IBWrapper.ib_paper_port;
        IBWrapper.mainClient().eDisconnect();
    }

    private void connectAndCheck() {
        long now = System.currentTimeMillis();
        try {
            IBWrapper.mainWrapper().patientlyConnect();
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("now  " + System.currentTimeMillis());
        System.out.println("wait " + (now + IBWrapper.getPatientConnectTimeout()));
        System.out.println("diff " + (System.currentTimeMillis() - (now + IBWrapper.getPatientConnectTimeout())));
        assertTrue(System.currentTimeMillis() >= now + IBWrapper.getPatientConnectTimeout());
    }

    public void testNotReady() throws ConnectionException {
        IBWrapper.port += 10;
        IBWrapper.setPatientConnectTimeout(1);
        IBWrapper.mainClient().eDisconnect();
        Assert.expectThrows(ConnectionException.class, () -> IBWrapper.mainWrapper().patientlyConnect());
        IBWrapper.port = IBWrapper.ib_paper_port;
        IBWrapper.mainClient().eDisconnect();
    }

    public void testReady() throws Exception {
        IBWrapper.mainClient().eDisconnect();
        IBWrapper.setPatientConnectTimeout(100);
        IBWrapper.mainWrapper().patientlyConnect();
        Assert.assertTrue(IBWrapper.mainClient().isConnected());
    }
}
