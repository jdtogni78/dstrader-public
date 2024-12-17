package com.dotstar.dstrader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.apache.logging.log4j.core.Appender;
import java.util.ArrayList;
import java.util.List;

public class RunReport {
    private static Logger log = LogManager.getLogger("RunReport");
    private static List<String> errors = new ArrayList<>();
    private static List<String> warns = new ArrayList<>();

    public static List<String> getErrors() {
        return errors;
    }
    public static List<String> getWarns() {
        return warns;
    }

    public static void clear() {
        errors.clear();
        warns.clear();
    }

    public static void rotateLogs() throws Exception {
//        MBeanServer mBeanServer = ManagementFactory.getPlatformMBeanServer();
//        ObjectName serverMBeanName = new ObjectName("org.apache.logging.log4j2:type=Server");
//        mBeanServer.invoke(serverMBeanName, "rollOver", null, null);
    }

    public static void loggedError(String msg) {
        try {
            throw new Exception("Stacktrace");
        } catch (Exception e) {
            log.error(msg, e);
        }
        errors.add(msg);
    }

    public static void loggedError(Throwable e) {
        log.error(e);
        errors.add(e.getMessage());
        while (e.getCause() != null) {
            e = e.getCause();
            log.error(e);
            errors.add(e.getMessage());
        }
    }

    public static int errorCount() {
        return errors.size();
    }

    public static void loggedWarn(String s) {
        log.warn(s);
        warns.add(s);
    }

    public static void info(String s) {
        log.info(s);
    }

    public static void error(String msg) {
        log.error(msg);
    }

    public static Logger getLogger() {
        return log;
    }

    public static int warnCount() {
        return warns.size();
    }

    public static void finalReport(String task) throws Exception {
        if (RunReport.warnCount() > 0) {
            log.info("Warning count: " + RunReport.warnCount());
        }
        if (RunReport.errorCount() > 0) {
            throw new Exception("Error count: " + RunReport.errorCount());
        }
        RunReport.info("Finished " + task + " with no errors.");
    }

}
