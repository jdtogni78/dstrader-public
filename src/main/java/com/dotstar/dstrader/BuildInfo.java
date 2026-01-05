package com.dotstar.dstrader;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.io.IOException;
import java.io.InputStream;
import java.util.Properties;

public class BuildInfo {
    private static final Logger log = LogManager.getLogger(BuildInfo.class);
    private static final Properties props = new Properties();

    static {
        try (InputStream is = BuildInfo.class.getResourceAsStream("/build-info.properties")) {
            if (is != null) {
                props.load(is);
            }
        } catch (IOException e) {
            log.warn("Could not load build-info.properties", e);
        }
    }

    public static String getVersion() {
        return props.getProperty("build.version", "unknown");
    }

    public static String getTimestamp() {
        return props.getProperty("build.timestamp", "unknown");
    }

    public static String getGitCommit() {
        return props.getProperty("git.commit", "unknown");
    }

    public static String getGitBranch() {
        return props.getProperty("git.branch", "unknown");
    }

    public static String getSummary() {
        return String.format("DSTrader v%s (commit: %s, branch: %s, built: %s)",
                getVersion(), getGitCommit(), getGitBranch(), getTimestamp());
    }

    public static void logBuildInfo() {
        log.info("=== {} ===", getSummary());
    }

    public static void main(String[] args) {
        System.out.println(getSummary());
    }
}
