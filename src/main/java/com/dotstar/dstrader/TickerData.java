package com.dotstar.dstrader;

import com.ib.client.MarketDataType;
import com.ib.client.TickAttrib;
import com.ib.client.TickType;
import com.ib.controller.ApiController;

import javax.swing.table.AbstractTableModel;

import static com.ib.controller.Formats.fmtPct;

public class TickerData extends ApiController.TopMktDataAdapter {
    String m_description;
    double m_bid;
    double m_ask;
    double m_last;
    long m_lastTime;
    int m_bidSize;
    int m_askSize;
    double m_close;
    int m_volume;
    double m_open;
    boolean m_cancel;
    String m_marketDataType = MarketDataType.getField(MarketDataType.REALTIME);
    boolean m_frozen;
    boolean m_bidCanAutoExecute, m_askCanAutoExecute;
    boolean m_bidPastLimit, m_askPastLimit;
    boolean m_preOpenBid, m_preOpenAsk;
    double m_minTick;
    String m_bboExch;
    int m_snapshotPermissions;
    int m_bidMask, m_askMask;
    int m_futuresOpenInterest;
    int m_avgOptVolume;
    int m_shortableShares;

    TickerData(String description) {
        m_description = description;
    }

    public String change() {
        return m_close == 0	? null : fmtPct( (m_last - m_close) / m_close);
    }

    @Override public void tickPrice(TickType tickType, double price, TickAttrib attribs) {
        if ( m_marketDataType.equalsIgnoreCase(MarketDataType.getField(MarketDataType.REALTIME)) &&
                (tickType == TickType.DELAYED_BID ||
                        tickType == TickType.DELAYED_ASK ||
                        tickType == TickType.DELAYED_LAST ||
                        tickType == TickType.DELAYED_CLOSE ||
                        tickType == TickType.DELAYED_OPEN )) {
            m_marketDataType = MarketDataType.getField(MarketDataType.DELAYED);
        }

        switch( tickType) {
            case BID:
            case DELAYED_BID:
                m_bid = price;
                m_bidCanAutoExecute = attribs.canAutoExecute();
                m_bidPastLimit = attribs.pastLimit();
                m_preOpenBid = attribs.preOpen();
                break;
            case ASK:
            case DELAYED_ASK:
                m_ask = price;
                m_askCanAutoExecute = attribs.canAutoExecute();
                m_askPastLimit = attribs.pastLimit();
                m_preOpenAsk = attribs.preOpen();
                break;
            case LAST:
            case DELAYED_LAST:
                m_last = price;
                break;
            case CLOSE:
            case DELAYED_CLOSE:
                m_close = price;
                break;
            case OPEN:
            case DELAYED_OPEN:
                m_open = price;
                break;
            default: break;
        }
    }

    @Override public void tickSize( TickType tickType, int size) {
        if ( m_marketDataType.equalsIgnoreCase(MarketDataType.getField(MarketDataType.REALTIME)) &&
                (tickType == TickType.DELAYED_BID_SIZE ||
                        tickType == TickType.DELAYED_ASK_SIZE ||
                        tickType == TickType.DELAYED_VOLUME)) {
            m_marketDataType = MarketDataType.getField(MarketDataType.DELAYED);
        }

        switch( tickType) {
            case BID_SIZE:
            case DELAYED_BID_SIZE:
                m_bidSize = size;
                break;
            case ASK_SIZE:
            case DELAYED_ASK_SIZE:
                m_askSize = size;
                break;
            case VOLUME:
            case DELAYED_VOLUME:
                m_volume = size;
                break;
            case FUTURES_OPEN_INTEREST:
                m_futuresOpenInterest = size;
                break;
            case AVG_OPT_VOLUME:
                m_avgOptVolume = size;
                break;
            case SHORTABLE_SHARES:
                m_shortableShares = size;
                break;
            default: break;
        }
    }

    @Override public void tickString(TickType tickType, String value) {
        switch( tickType) {
            case LAST_TIMESTAMP:
            case DELAYED_LAST_TIMESTAMP:
                m_lastTime = Long.parseLong( value) * 1000;
                break;
            default: break;
        }
    }

    @Override public void marketDataType(int marketDataType) {
        m_marketDataType = MarketDataType.getField(marketDataType);
    }

    @Override public void tickReqParams(int tickerId, double minTick, String bboExchange, int snapshotPermissions) {
        m_minTick = minTick;
        m_bboExch = bboExchange;
        m_snapshotPermissions = snapshotPermissions;

    }
}
