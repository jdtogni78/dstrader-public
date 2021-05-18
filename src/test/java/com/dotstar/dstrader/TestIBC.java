package com.dotstar.dstrader;

//import ibcalpha.ibc.IbcGateway;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.core.appender.FileAppender;
import org.apache.logging.log4j.core.appender.WriterAppender;
import org.apache.logging.log4j.core.layout.PatternLayout;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.StringWriter;

import static org.testng.AssertJUnit.assertTrue;

@Test
public class TestIBC {

    @Test(expectedExceptions = Exception.class)
    public void testFailConnecting() throws Exception {
        SimpleWrapper.setPatientConnectTimeout(1*1000);
        SimpleWrapper.port = 10101;
        SimpleWrapper.mainWrapper().patientlyConnect();
    }

    public void testFailConnectingTimeout() {
        SimpleWrapper.port = 10101;

        SimpleWrapper.setPatientConnectTimeout(1*1000);
        connectAndCheck();

        SimpleWrapper.setPatientConnectTimeout(2*1000);
        connectAndCheck();
    }

    private void connectAndCheck() {
        long now = System.currentTimeMillis();
        try {
            SimpleWrapper.mainWrapper().patientlyConnect();
        } catch (Exception e) {
            e.printStackTrace();
        }
        System.out.println("now  " + System.currentTimeMillis());
        System.out.println("wait " + (now + SimpleWrapper.getPatientConnectTimeout()));
        System.out.println("diff " + (System.currentTimeMillis() - (now + SimpleWrapper.getPatientConnectTimeout())));
        assertTrue(System.currentTimeMillis() >= now + SimpleWrapper.getPatientConnectTimeout());
    }

    @Test(expectedExceptions = ConnectionException.class)
    public void testNotReady() throws ConnectionException {
        SimpleWrapper.port = 10101;
        SimpleWrapper.setPatientConnectTimeout(1);
        SimpleWrapper.mainWrapper().patientlyConnect();
    }

    public void testReady() throws Exception {
        SimpleWrapper.setPatientConnectTimeout(100);
        SimpleWrapper.mainWrapper().patientlyConnect();
        Assert.assertTrue(SimpleWrapper.mainClient().isConnected());
    }
}
