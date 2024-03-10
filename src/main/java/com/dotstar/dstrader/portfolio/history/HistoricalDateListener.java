package com.dotstar.dstrader.portfolio.history;

import com.ib.client.Bar;

public interface HistoricalDateListener {
    void historicalDataEnd(int reqId, String startDateStr, String endDateStr);
    void historicalData(int reqId, Bar bar);
    void headTimestamp(int reqId, String headTimestamp);
    void historicalDataUpdate(int reqId, Bar bar);
}
