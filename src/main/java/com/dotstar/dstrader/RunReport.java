package com.dotstar.dstrader;


import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

public class RunReport {
    public static Logger log = LogManager.getLogger("RunReport");
    private static List<String> errors = new ArrayList<>();
    private static List<String> warns = new ArrayList<>();

    public static void clear() {
        errors.clear();
        warns.clear();
    }

    public static void runError(String msg) {
        log.error(msg);
        errors.add(msg);
    }

    public static void runError(Throwable e) {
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

    public static void runWarn(String s) {
        warns.add(s);
    }
}
