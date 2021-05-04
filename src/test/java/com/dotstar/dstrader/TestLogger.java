package com.dotstar.dstrader;

import org.apache.logging.log4j.Logger;
import org.testng.annotations.Test;


@Test
public class TestLogger {
    public void testLogger() {
        log(SimpleWrapper.log);
        log(RunReport.log);
    }

    private void log(Logger log) {
        log.traceEntry();
        log.debug("debug");
        log.info("info");
        log.error("error");
        log.traceExit();
    }
}
