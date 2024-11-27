package com.dotstar.dstrader;

import com.dotstar.dstrader.portfolio.exceptions.CannotCreateStockInfo;
import com.ib.client.ContractDetails;

public interface ContractListener {
    void contractDetails(int reqId, ContractDetails contractDetails);
    void contractDetailsEnd(int reqId);
}
