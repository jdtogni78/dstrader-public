package com.dotstar.dstrader.portfolio.model;

import java.util.List;

public class GapsResponse {
    public int lookback_days;
    public String exchange;
    public int missing_count;
    public List<String> missing_dates;

    public int getLookbackDays() {
        return lookback_days;
    }

    public String getExchange() {
        return exchange;
    }

    public int getMissingCount() {
        return missing_count;
    }

    public List<String> getMissingDates() {
        return missing_dates;
    }

    @Override
    public String toString() {
        return "GapsResponse{" +
                "lookback_days=" + lookback_days +
                ", exchange='" + exchange + '\'' +
                ", missing_count=" + missing_count +
                ", missing_dates=" + missing_dates +
                '}';
    }
}
