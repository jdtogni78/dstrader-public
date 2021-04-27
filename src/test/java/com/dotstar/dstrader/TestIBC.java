package com.dotstar.dstrader;

import ibcalpha.ibc.IbcGateway;
import org.apache.log4j.Appender;
import org.apache.log4j.FileAppender;
import org.apache.log4j.PatternLayout;
import org.apache.log4j.WriterAppender;
import org.testng.Assert;
import org.testng.annotations.Test;

import java.io.File;
import java.io.StringWriter;

import static org.testng.AssertJUnit.assertTrue;

@Test
public class TestIBC {

    @Test(expectedExceptions = Exception.class)
    public void testFailConnecting() throws Exception {
        SimpleWrapper.setPatientConnectTimeout(1*1000);
        SimpleWrapper.mainWrapper().patientlyConnect();
    }

    public void testFailConnectingTimeout() {
        SimpleWrapper.setPatientConnectTimeout(10*1000);
        long now = System.currentTimeMillis();
        try {
            SimpleWrapper.mainWrapper().patientlyConnect();
        } catch (Exception e) {
            e.printStackTrace();
        }
        assertTrue(System.currentTimeMillis() >= now + SimpleWrapper.getPatientConnectTimeout());

        SimpleWrapper.setPatientConnectTimeout(20*1000);
        now = System.currentTimeMillis();
        try {
            SimpleWrapper.mainWrapper().patientlyConnect();
        } catch (Exception e) {
            e.printStackTrace();
        }
        assertTrue(System.currentTimeMillis() >= now + SimpleWrapper.getPatientConnectTimeout());
    }

    public void testNotReady() {
        StringWriter writer = new StringWriter();

        WriterAppender appender;
        RunReport.log.addAppender(appender = new WriterAppender(new PatternLayout("%p, %m%n"),writer));
        SimpleWrapper.setPatientConnectTimeout(1);
        Main.main(null);
        FileAppender logger = (FileAppender) RunReport.log.getAllAppenders().nextElement();
        System.out.println("logger.getFile() = " + logger.getFile());
        System.out.println("writer = " + writer.toString());
        Assert.assertEquals(writer.toString(),"ERROR, Failed to connect" + System.lineSeparator());

        RunReport.log.removeAppender(appender);
    }

    public void testReady() throws Exception {
        SimpleWrapper.setPatientConnectTimeout(100);
        SimpleWrapper.mainWrapper().patientlyConnect();
        Assert.assertTrue(SimpleWrapper.mainClient().isConnected());
    }
}
