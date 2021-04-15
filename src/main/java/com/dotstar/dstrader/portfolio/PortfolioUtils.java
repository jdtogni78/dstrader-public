package com.dotstar.dstrader.portfolio;

import com.dotstar.dstrader.SimpleWrapper;
import org.apache.log4j.Logger;

import java.time.format.DateTimeFormatter;
import java.util.function.BooleanSupplier;

import static java.lang.Thread.sleep;

public class PortfolioUtils {
    static Logger log = Logger.getLogger(PortfolioUtils.class.getName());

    public static final DateTimeFormatter dateFormatter = DateTimeFormatter.ofPattern("yyyyMMdd");
    public static final DateTimeFormatter dateTimeFormatter = DateTimeFormatter.ofPattern("yyyyMMdd HH:mm:ss");

    public static void waitAndRetry(BooleanSupplier cond, Runnable start) {
        int retries = 3;
        while (retries > 0 && !cond.getAsBoolean()) {
            start.run();
            waitResponse(() -> {return cond.getAsBoolean();}, 3000);
            retries--;
        }
    }

    public static void waitResponse(BooleanSupplier cond, int timeout) {
        if (!SimpleWrapper.mainClient().isConnected()) {
            log.debug("waitResponse client is not connected!");
            return;
        }

        int count=0;
        int wait=100;
        while (!cond.getAsBoolean() && timeout>0) {
            try {
                sleep(wait);
                Thread.yield();

                if (count++ % 10 == 0) {
                    log.debug("waitResponse retry " + timeout);
                }
            } catch (InterruptedException e) {
                e.printStackTrace();
            } finally {
                timeout -= wait;
            }
        }

//        Thread t = new Thread(() -> {
//            System.out.println("waitResponse");
//            while (cond.getAsBoolean()) {
//                try {
//                    Thread.yield();
//                    sleep(100);
////                    System.out.println("... retry "+timeout);
//                } catch (InterruptedException e) {
//                    e.printStackTrace();
//                }
//            }
//        });
//        t.start();
//        try {
//            t.join(timeout);
//        } catch (InterruptedException e) {
//            e.printStackTrace();
//        }
    }
}
