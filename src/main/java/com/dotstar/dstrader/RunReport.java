package com.dotstar.dstrader;


import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.List;

public class RunReport {
    public static Logger log = LogManager.getLogger("RunReport");
    private static List<String> errors = new ArrayList<>();

    public static void runError(String msg) {
        log.error(msg);
        errors.add(msg);
    }

    public static void runError(Exception e) {
        log.error(e);
        errors.add(e.getMessage());
    }

    public static int errorCount() {
        return errors.size();
    }
}
