package com.dotstar.dstrader.portfolio.report;

import org.apache.logging.log4j.ThreadContext;

/**
 * Manages per-portfolio logging context using Log4j2 ThreadContext (MDC).
 * When a portfolio context is set, logs will be routed to portfolio-specific files
 * via the RoutingAppender configuration in log4j2.xml.
 */
public class PortfolioLogManager {

    private static final String PORTFOLIO_KEY = "portfolioId";
    private static final String LOG_DIR = "logs";

    /**
     * Set the current portfolio context for logging.
     * All subsequent log messages in this thread will be tagged with this portfolio ID.
     *
     * @param portfolioId The portfolio/account identifier
     */
    public static void setPortfolioContext(String portfolioId) {
        if (portfolioId != null && !portfolioId.isBlank()) {
            ThreadContext.put(PORTFOLIO_KEY, sanitizeId(portfolioId));
        }
    }

    /**
     * Clear the portfolio context from the current thread.
     * Should be called in a finally block after portfolio processing completes.
     */
    public static void clearPortfolioContext() {
        ThreadContext.remove(PORTFOLIO_KEY);
    }

    /**
     * Get the current portfolio ID from context (if any).
     *
     * @return The current portfolio ID, or null if not set
     */
    public static String getCurrentPortfolioId() {
        return ThreadContext.get(PORTFOLIO_KEY);
    }

    /**
     * Get the log file path for a specific portfolio.
     *
     * @param portfolioId The portfolio identifier
     * @return Full path to the portfolio's log file
     */
    public static String getLogFilePath(String portfolioId) {
        return LOG_DIR + "/portfolio-" + sanitizeId(portfolioId) + ".log";
    }

    /**
     * Get the log file path for the current portfolio context.
     *
     * @return Log file path for current context, or default log if no context
     */
    public static String getLogFilePath() {
        String id = getCurrentPortfolioId();
        return id != null ? getLogFilePath(id) : LOG_DIR + "/dstrader.log";
    }

    /**
     * Check if a portfolio context is currently active.
     *
     * @return true if a portfolio context is set
     */
    public static boolean hasContext() {
        return getCurrentPortfolioId() != null;
    }

    /**
     * Sanitize the portfolio ID for use in file names.
     * Removes/replaces characters that could cause issues in file paths.
     *
     * @param id The raw portfolio ID
     * @return Sanitized ID safe for file names
     */
    private static String sanitizeId(String id) {
        if (id == null) return "unknown";
        return id.replaceAll("[^a-zA-Z0-9_-]", "_");
    }

    /**
     * Execute a runnable within a portfolio context.
     * Ensures the context is properly cleared even if an exception occurs.
     *
     * @param portfolioId The portfolio ID to set
     * @param runnable The code to execute within the context
     */
    public static void withContext(String portfolioId, Runnable runnable) {
        try {
            setPortfolioContext(portfolioId);
            runnable.run();
        } finally {
            clearPortfolioContext();
        }
    }

    /**
     * Execute a callable within a portfolio context and return its result.
     *
     * @param portfolioId The portfolio ID to set
     * @param callable The code to execute within the context
     * @return The result of the callable
     * @throws Exception If the callable throws an exception
     */
    public static <T> T withContext(String portfolioId, java.util.concurrent.Callable<T> callable) throws Exception {
        try {
            setPortfolioContext(portfolioId);
            return callable.call();
        } finally {
            clearPortfolioContext();
        }
    }
}
