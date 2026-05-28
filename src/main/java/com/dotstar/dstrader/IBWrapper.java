/* Copyright (C) 2019 Interactive Brokers LLC. All rights reserved. This code is subject to the terms
 * and conditions of the IB API Non-Commercial License or the IB API Commercial License, as applicable. */

package com.dotstar.dstrader;

import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Map.Entry;
import java.util.Set;

import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.ConnectionException;
import com.dotstar.dstrader.portfolio.history.HistoricalDateListener;
import com.dotstar.dstrader.portfolio.orders.IBOrderExecutor;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Bar;
import com.ib.client.CommissionReport;
import com.ib.client.Contract;
import com.ib.client.ContractDescription;
import com.ib.client.ContractDetails;
import com.ib.client.Decimal;
import com.ib.client.DeltaNeutralContract;
import com.ib.client.DepthMktDataDescription;
import com.ib.client.EClient;
import com.ib.client.EClientSocket;
import com.ib.client.EJavaSignal;
import com.ib.client.EReader;
import com.ib.client.EWrapper;
import com.ib.client.Execution;
import com.ib.client.FamilyCode;
import com.ib.client.HistogramEntry;
import com.ib.client.HistoricalSession;
import com.ib.client.HistoricalTick;
import com.ib.client.HistoricalTickBidAsk;
import com.ib.client.HistoricalTickLast;
import com.ib.client.NewsProvider;
import com.ib.client.Order;
import com.ib.client.OrderState;
import com.ib.client.PriceIncrement;
import com.ib.client.SoftDollarTier;
import com.ib.client.TickAttrib;
import com.ib.client.TickAttribBidAsk;
import com.ib.client.TickAttribLast;

import lombok.Getter;
import lombok.Setter;
import lombok.SneakyThrows;


public class IBWrapper implements EWrapper {
	public static final int ib_paper_port = 4002;
	public static final int tws_live_port = 7497;
	public static final double UNDEF_DOUBLE = 1.7976931348623157E308D;
	public int port = ib_paper_port;

    public static Logger log = LogManager.getLogger("IBWrapper");

	// main client
	private EJavaSignal m_signal = new EJavaSignal();
	private EClientSocket m_client = new EClientSocket(this, m_signal);

	@Getter @Setter private long patientConnectTimeout = 5 * 3 * 60 * 1000; // 15 minutes
	private int patienceStep = 1000;
	@Getter private final OrderStatusController orderStatusController = new OrderStatusController(this);
	@Setter @Getter private int clientId;
	@Getter private PortfolioManager portfolioManager;
	private boolean shouldDisconnect = false;
	private Thread connThread;
	private HistoricalDateListener historicalDateListener;
	@Setter private OptionsListener optionsListener;
	@Setter private ContractListener contractListener;

	// Track historical data requests for better error messages
	public record HistoricalDataRequest(String symbol, String queryTime, String duration) {}
	private final Map<Integer, HistoricalDataRequest> historicalDataRequests = new java.util.concurrent.ConcurrentHashMap<>();

	public void registerHistoricalDataRequest(int reqId, String symbol, String queryTime, String duration) {
		historicalDataRequests.put(reqId, new HistoricalDataRequest(symbol, queryTime, duration));
	}

	public void clearHistoricalDataRequest(int reqId) {
		historicalDataRequests.remove(reqId);
	}

	public EClient mainClient() {
		return this.client();
	}

	public void validateConnection() throws ConnectionException {
		if (!this.client().isConnected()) {
			throw new ConnectionException("Not Connected");
		}
	}

    protected EClientSocket client() { return m_client; }

	private static int lastId = (int) Math.floor(Math.random()*10000.0);
	public IBWrapper() {
		this.portfolioManager = new PortfolioManager(this);
		this.clientId = lastId++;
		attachDisconnectHook(this);

		// TODO: FISHY, sometimes it fails w message too long
		// TODO: must be kept enabled for fractional transactions
//		m_client.disableUseV100Plus();
	}

	public void connect() {
		shouldDisconnect = false;
//		String host = System.getProperty("jts.host");
		String host = "127.0.0.1";
		host = host != null ? host : "";
		log.info("Connect " + clientId + " @ " + host + ":" + port);
		m_client.eConnect(host, port, clientId);

        final EReader reader = new EReader(m_client, m_signal);
        reader.setDaemon(true);  // Prevent EReader from blocking JVM exit
        reader.start();
		try {
			// TODO some tests were failing, hanging on socket issues, not sure
			Thread.sleep(100);
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
		connThread = new Thread(() -> {
            while (m_client.isConnected()) {
				retries = 3;
                m_signal.waitForSignal();
                try {
                    reader.processMsgs();
                } catch (Exception e) {
					e.printStackTrace();
                    error(e);
                }
            }
        });
		connThread.setDaemon(true);  // Prevent connThread from blocking JVM exit
		connThread.start();
	}

	public void disconnect() {
		shouldDisconnect = true;
		// try to disconnect 3 times, waiting for 3*100ms each time
		int discRetries = 3;
		while (discRetries-- > 0) {
			client().eDisconnect();
			int waitRetries = 3;
			while (client().isConnected() && waitRetries-- > 0) {
				try {
					Thread.sleep(100);
				} catch (InterruptedException e) {
					e.printStackTrace();
				}
			}
		}
		if (connThread != null) {
			connThread.interrupt();
		}
		// force kill thread after 1 sec - hanging on waitForSignal
		Thread myThread = connThread;
		try {
			Thread.sleep(1000);
			if (myThread != null) {
				myThread.interrupt();
				try {
					myThread.join(5000); // Wait up to 5 seconds for thread to finish
				} catch (InterruptedException e) {
					log.warn("Interrupted while waiting for thread to stop", e);
				}
				log.debug("connThread {} interrupted", myThread);
			} else {
				log.debug("connThread is null, great!");
			}
		} catch (InterruptedException e) {
			e.printStackTrace();
		}
	}

	/*****************************************************************
	 * AnyWrapper
	 *****************************************************************/
// - ERR-EE Cannot invoke "java.io.DataInputStream.read(byte[], int, int)" because "this.m_dis" is null
// - ERR-EE Connection reset
// - ERR-EE Socket closed
// - ERR-EE message is too long: ...
// - ERR-EE For input string: "API client has been unsubscribed from account data."
// - ERR-EE For input string: "BuyingPower"
// - ERR-EE For input string: "Cryptocurrency"

	public void error(Exception e) {
		if (e != null) {
			if (e.getMessage() != null) {
				switch (e.getMessage()) {
					case "Cannot invoke \"java.io.DataInputStream.read(byte[], int, int)\" because \"this.m_dis\" is null":
					case "For input string: \"API client has been unsubscribed from account data.\"":
					// TODO - those exclusions should be reviewed, they sound like internal TWS api errors, that should be fixed over time
					case "For input string: \"BuyingPower\"":
					case "For input string: \"AccountOrGroup\"":
					case "For input string: \"Cryptocurrency\"":
					case "For input string: \"AccountReady\"":
					case "For input string: \"WhatIfPMEnabled\"":
					case "For input string: \"FullAvailableFunds-P\"":
					case "For input string: \"AccruedCash\"":
					case "For input string: \"AccountCode\"":
						log.warn(e.getMessage());
						break;
					default: // extra log for unknown
						// check if message starts with "message is too long" - IB API connection desync, recoverable
						if (e.getMessage().startsWith("message is too long")) {
							log.warn("ERR-EE " + e.getMessage());
						} else {
							log.error("ERR-EE " + e.getMessage());
							RunReport.loggedError(e);
						}
						break;
				}
			} else {
				log.error(e);
			}
		} else {
			RunReport.loggedError("NULL Error");
		}
		reconnectIfNeeded();
	}

	private void reconnectIfNeeded() {
		log.debug("Reconnecting? " + (!shouldDisconnect));
		if (!shouldDisconnect) {
			reconnect();
		}
	}

	public void error(String str) {
		log.error("ERR-STR " + str);
		RunReport.loggedError(str);
	}

	@Override
	public void error(int id, int errorCode, String errorMessage, String errorString) {
		error(id, errorCode, errorMessage + " " + errorString);
	}

	// grep ERR tws.log | sed -e 's/.*ERROR/ERROR/' -e 's/\(.*connection is \S+:\).*/\1/'| sort -u
// - ERR-ID -1, 2107, HMDS data farm connection is inactive but should be available upon demand.ushmds
// - ERR-ID -1, 2104, Market data farm connection is OK:xxx
// - ERR-ID -1, 2105, HMDS data farm connection is broken:xxx
// - ERR-ID -1, 2106, HMDS data farm connection is OK:xxx
// - ERR-ID -1, 2119, Market data farm is connecting:xxx
// - ERR-ID -1, 2157, Sec-def data farm connection is broken:xxx
// - ERR-ID -1, 2158, Sec-def data farm connection is OK:xxx
// - ERR-ID XX, 201, Order rejected - reason:The account does not have trading permissions for this product.
// Please visit the Trading Access section of Account Management to review or request trading permissions.
// - ERR-ID  2, 201, Order rejected - reason:Order rejected - if executed, your order would cause your crypto account(s)
// to exceed the lesser of: 10% of your total account equity across your brokerage and crypto account(s);
// and USD 1 million. <a href="https://www.clientam.com/portal.proxy/v1/portal/faq/tag/crypto_limit?isEmbedded=1">More information </a>.
// - ERR-ID XX, 399, Order Message:
// - ERR-ID -1, 501, Already connected.
// - ERR-ID -1, 502, Couldn't connect to TWS. Confirm that "Enable ActiveX and Socket Clients" is enabled and connection port is the same as "Socket Port" on the TWS "Edit->Global Configuration...->API->Settings" menu. Live Trading ports: TWS: 7496; IB Gateway: 4001. Simulated Trading ports for new installations of version 954.1 or newer: TWS: 7497; IB Gateway: 4002
// - ERR-ID -1, 504, Not connected
// - ERR-ID -1, 513, Account Update Request Sending Error -java.net.SocketException: Broken pipe
// - ERR-ID -1, 505, Fatal Error: Unknown message id.
	// TODO Did not get message about FTBFX trading permissions error
	private int retries = 3;
	private int reconnectDepth = 0;
	private static final int MAX_RECONNECT_DEPTH = 3;

	private String resolveRequestInfo(int id) {
		// First check tracked historical data requests
		HistoricalDataRequest req = historicalDataRequests.get(id);
		if (req != null) {
			return req.symbol() + " " + req.queryTime() + " " + req.duration();
		}
		// Fall back to portfolio lookup
		if (id <= 0 || portfolioManager == null || portfolioManager.getPortfolio() == null) {
			return null;
		}
		try {
			var stockInfo = portfolioManager.getPortfolio().getStockInfoById(id);
			return stockInfo != null ? stockInfo.getSymbol() : null;
		} catch (Exception e) {
			return null;
		}
	}

	public void error(int id, int errorCode, String errorMsg) {
		String requestInfo = resolveRequestInfo(id);
		String infoStr = requestInfo != null ? " [" + requestInfo + "]" : "";
		String message = "ERR-ID " + id + infoStr + ", " + errorCode + ", " + errorMsg;
		switch (errorCode) {
			// skip RunReport for some errors
			case 2100: // API client has been unsubscribed from account data.
				log.info(message);
				break;
			case 501:
				log.warn(message);
				break;
			case 502, 504, 513:
				// connection related
			if (retries-- > 0 && reconnectDepth < MAX_RECONNECT_DEPTH) {
				log.warn(message + " (reconnect attempt, depth=" + reconnectDepth + ")");
				Thread.dumpStack();
				reconnectDepth++;
				try {
					patientlyConnect();
				} catch (ConnectionException e) {
					e.printStackTrace();
					RunReport.loggedError(e);
				} finally {
					reconnectDepth--;
				}
				break;
			} else if (reconnectDepth >= MAX_RECONNECT_DEPTH) {
				log.error(message + " - Max reconnect depth reached, giving up");
				break;
			} else {
				// retries exhausted, just log and break without additional reconnect attempts
				log.warn(message + " - Retries exhausted");
				break;
			}
		case 2103, 2104, 2105, 2106, 2107, 2108, 2119, 2157, 2158:
				// market data farm connection status - informational, not errors
				log.warn(message);
				break;
			case 10299: // Expected what to show is AGGTRADES - informational hint
				log.warn(message);
				break;
			case 162: // Historical Market Data Service error message:No market data permissions for ISLAND STK
			case 366: // No historical data query found for ticker id:1619
			case 399, 201:
				// order related
			default:
				log.error(message);
				RunReport.loggedError(message);
				Thread.dumpStack();
				break;
		}
	}

	public void connectionClosed() {
		log.debug("--------------------- CLOSED ---------------------");
		reconnectIfNeeded();
	}	

	/* ***************************************************************
	 * EWrapper
	 *****************************************************************/

	public void tickPrice(int tickerId, int field, double price, TickAttrib attribs) {
		trace("tickPrice");
		log.debug("tickPrice tickerId = " + tickerId +
				", field = " + field +
				", price = " + price +
				", attribs = " + attribs);
		portfolioManager.getPriceUpdateManager().tickPrice(tickerId, field, price);
	}

	@Override
	public void tickSize(int i, int i1, Decimal decimal) {
		
	}

	//	@Override
	public void tickSize(int i, int i1, long l) {
		trace("tickSize iil");
		log.debug("tickSize i = " + i + ", i1 = " + i1 + ", l = " + l);
	}

	@Override
	public void tickOptionComputation(int i, int i1, int i2, double v, double v1, double v2, double v3, double v4, double v5, double v6, double v7) {
		log.debug("tickOptionComputation " + "i = " + i + ", i1 = " + i1 + ", i2 = " + i2 + ", v = " + v + ", v1 = " + v1 + ", v2 = " + v2 + ", v3 = " + v3 + ", v4 = " + v4 + ", v5 = " + v5 + ", v6 = " + v6 + ", v7 = " + v7);
	}

	public void tickSize(int tickerId, int field, int size) {
		log.debug("tickSize tickerId = " + tickerId +
				", field = " + field +
				", size = " + size);
	}

	public void tickGeneric(int tickerId, int tickType, double value) {
		log.debug("tickGeneric tickerId = " + tickerId +
				", tickType = " + tickType +
				", value = " + value);
	}

	public void tickString(int tickerId, int tickType, String value) {
		log.debug("tickString tickerId = " + tickerId +
				", tickType = " + tickType +
				", value = " + value);
	}	

	public void tickSnapshotEnd(int tickerId) {
		log.debug("IBWrapper.tickSnapshotEnd " + "tickerId = " + tickerId);
		portfolioManager.getPriceUpdateManager().tickSnapshotEnd(tickerId);
	}	

//	public void tickOptionComputation(int tickerId, int field, double impliedVol,
//			double delta, double optPrice, double pvDividend,
//			double gamma, double vega, double theta, double undPrice) {
//		log.debug("IBWrapper.tickOptionComputation " + "tickerId = " + tickerId + ", field = " + field + ", impliedVol = " + impliedVol + ", delta = " + delta + ", optPrice = " + optPrice + ", pvDividend = " + pvDividend + ", gamma = " + gamma + ", vega = " + vega + ", theta = " + theta + ", undPrice = " + undPrice);
//	}	

	public void tickEFP(int tickerId, int tickType, double basisPoints,
			String formattedBasisPoints, double impliedFuture, int holdDays,
			String futureLastTradeDate, double dividendImpact, double dividendsToLastTradeDate) {
		log.debug("IBWrapper.tickEFP " + "tickerId = " + tickerId + ", tickType = " + tickType + ", basisPoints = " + basisPoints + ", formattedBasisPoints = " + formattedBasisPoints + ", impliedFuture = " + impliedFuture + ", holdDays = " + holdDays + ", futureLastTradeDate = " + futureLastTradeDate + ", dividendImpact = " + dividendImpact + ", dividendsToLastTradeDate = " + dividendsToLastTradeDate);
	}

	@Override
	public void orderStatus(int orderId, String status, Decimal filled, Decimal remaining, 
							double avgFillPrice, int permId, int parentId, double lastFillPrice, 
							int clientId, String whyHeld, double mktCapPrice) {
		log.debug("orderStatus orderId = " + orderId +
				", status = " + status +
				", filled = " + filled +
				", remaining = " + remaining +
				", avgFillPrice = " + avgFillPrice +
				", permId = " + permId +
				", parentId = " + parentId +
				", lastFillPrice = " + lastFillPrice +
				", clientId = " + clientId +
				", whyHeld = " + whyHeld +
				", mktCapPrice = " + mktCapPrice);
		orderStatusController.orderStatus(orderId,status,filled.value().doubleValue(),remaining.value().doubleValue(),avgFillPrice,permId,parentId,
				lastFillPrice,clientId,whyHeld,mktCapPrice);
	}

	public void openOrder(int orderId, Contract contract, Order order, OrderState orderState) {
		log.debug("openOrder orderId = " + orderId +
				", account = " + order.account() +
				", contract = " + PortfolioUtils.contractString(contract) +
				", order = " + order +
				", orderState = " + orderState);
		orderStatusController.openOrder(orderId, contract, order, orderState);
	}

	public void openOrderEnd() {
		trace("openOrderEnd");
		orderStatusController.openOrderEnd();
	}

	public void updateAccountValue(String key, String value, String currency, String accountName) {
		log.debug("updateAccountValue key = " + key +
				", value = " + value +
				", currency = " + currency +
				", accountName = " + accountName);
		portfolioManager.getAccountManager().updateAccountValue(key, value, currency, accountName);
	}

	@SneakyThrows
	@Override
	public void updatePortfolio(Contract contract, Decimal position, double marketPrice, double marketValue,
			double averageCost, double unrealizedPNL, double realizedPNL, String accountName) {
		log.debug("updatePortfolio contract = " + PortfolioUtils.contractString(contract) +
				", position = " + position +
				", marketPrice = " + marketPrice +
				", marketValue = " + marketValue +
				", averageCost = " + averageCost +
				", unrealizedPNL = " + unrealizedPNL +
				", realizedPNL = " + realizedPNL +
				", accountName = " + accountName);
		portfolioManager.getAccountManager().updatePortfolio(contract, position.value().doubleValue(), marketPrice, marketValue, averageCost,
				unrealizedPNL, realizedPNL, accountName);
	}

	public void updateAccountTime(String timeStamp) {
		log.debug("updateAccountTime " + "timeStamp = " + timeStamp);
		portfolioManager.getAccountManager().updateAccountTime(timeStamp);
	}

	public void accountDownloadEnd(String accountName) {
		log.debug("accountDownloadEnd " + "accountName = " + accountName);
		portfolioManager.getAccountManager().accountDownloadEnd(accountName);
	}

	public void nextValidId(int orderId) {
		log.debug("nextValidId " + "orderId = " + orderId);
		IBOrderExecutor.nextValidId(orderId);
	}

	public void contractDetails(int reqId, ContractDetails contractDetails) {
		if (contractListener != null) {
			contractListener.contractDetails(reqId, contractDetails);
		}
		trace("contractDetails");
	}

	public void contractDetailsEnd(int reqId) {
		trace("contractDetailsEnd");
		if (contractListener != null) {
			contractListener.contractDetailsEnd(reqId);
		}
	}

	public void bondContractDetails(int reqId, ContractDetails contractDetails) {
		trace("bondContractDetails");
	}

	public void execDetails(int reqId, Contract contract, Execution execution) {
		trace("execDetails");
	}

	public void execDetailsEnd(int reqId) {
		trace("execDetailsEnd");
	}

	@Override
	public void updateMktDepth(int i, int i1, int i2, int i3, double v, Decimal decimal) {
		log.debug("IBWrapper.updateMktDepth " + "i = " + i + ", i1 = " + i1 + ", i2 = " + i2 + ", i3 = " + i3 + ", v = " + v + ", decimal = " + decimal);
	}

	@Override
	public void updateMktDepthL2(int i, int i1, String s, int i2, int i3, double v, Decimal decimal, boolean b) {
		log.debug("IBWrapper.updateMktDepthL2 " + "i = " + i + ", i1 = " + i1 + ", s = " + s + ", i2 = " + i2 + ", i3 = " + i3 + ", v = " + v + ", decimal = " + decimal + ", b = " + b);
	}

//	@Override
//	public void updateMktDepth(int i, int i1, int i2, int i3, double v, long l) {
//		log.debug("updateMktDepth " + "i = " + i + ", i1 = " + i1 + ", i2 = " + i2 + ", i3 = " + i3 + ", v = " + v + ", l = " + l);
//	}
//
//	@Override
//	public void updateMktDepthL2(int i, int i1, String s, int i2, int i3, double v, long l, boolean b) {
//		log.debug("updateMktDepthL2 " + "i = " + i + ", i1 = " + i1 + ", s = " + s + ", i2 = " + i2 + ", i3 = " + i3 + ", v = " + v + ", l = " + l + ", b = " + b);
//	}
//
//	public void updateMktDepth(int tickerId, int position, int operation, int side, double price, int size) {
//		trace("updateMktDepth");
//	}
//
//	public void updateMktDepthL2(int tickerId, int position, String marketMaker, int operation,
//			int side, double price, int size, boolean isSmartDepth) {
//		trace("updateMktDepthL2");
//	}

	public void updateNewsBulletin(int msgId, int msgType, String message, String origExchange) {
		trace("updateNewsBulletin");
	}

	public void managedAccounts(String accountsList) {
		trace("managedAccounts");
		portfolioManager.getAccountManager().managedAccounts(accountsList);
	}

	public void receiveFA(int faDataType, String xml) {
		trace("receiveFA");
	}

	public void historicalData(int reqId, Bar bar) {
		trace("historicalData");
		log.debug("historicalData " +
				"reqId = " + reqId +
				", bar = " + bar);
		historicalDateListener.historicalData(reqId, bar);
	}

	public void scannerParameters(String xml) {
		trace("scannerParameters");
	}

	public void scannerData(int reqId, int rank, ContractDetails contractDetails, String distance,
			String benchmark, String projection, String legsStr) {
		trace("scannerData");
	}

	public void scannerDataEnd(int reqId) {
		trace("scannerDataEnd");
	}

	@Override
	public void realtimeBar(int i, long l, double v, double v1, double v2, double v3, Decimal decimal, Decimal decimal1, int i1) {

	}

//	public void realtimeBar(int reqId, long time, double open, double high, double low, double close, 
//			long volume, double wap, int count) {
//		trace("realtimeBar");
//	}

	public void currentTime(long millis) {
		trace("currentTime");
	}

	public void fundamentalData(int reqId, String data) {
		trace("fundamentalData");    	
	}

	public void deltaNeutralValidation(int reqId, DeltaNeutralContract deltaNeutralContract) {
		trace("deltaNeutralValidation");    	
	}

	public void marketDataType(int reqId, int marketDataType) {
		trace("marketDataType");
	}

	public void commissionReport(CommissionReport commissionReport) {
		trace("commissionReport");
	}

	@Override
	public void position(String account, Contract contract, Decimal pos, double avgCost) {
		trace("position");
	}
	
	public void positionEnd() {
		trace("positionEnd");
	}
	
	public void accountSummary( int reqId, String account, String tag, String value, String currency) {
		trace("accountSummary");
	}

	public void accountSummaryEnd( int reqId) {
		trace("accountSummaryEnd");
	}

	public void verifyMessageAPI( String apiData) {
		trace("verifyMessageAPI");
	}

	public void verifyCompleted( boolean isSuccessful, String errorText){
		trace("verifyCompleted");
	}

	public void verifyAndAuthMessageAPI( String apiData, String xyzChallenge) {
		trace("verifyAndAuthMessageAPI");
	}

	public void verifyAndAuthCompleted( boolean isSuccessful, String errorText){
		trace("verifyAndAuthCompleted");
	}

	public void displayGroupList( int reqId, String groups){
		trace("displayGroupList");
	}

	public void displayGroupUpdated( int reqId, String contractInfo){
		trace("displayGroupUpdated");
	}

//	public void positionMulti( int reqId, String account, String modelCode, Contract contract, double pos, double avgCost) {
//		trace("positionMulti");
//	}
	
	public void positionMultiEnd( int reqId) {
		trace("positionMultiEnd");
	}
	
	public void accountUpdateMulti( int reqId, String account, String modelCode, String key, String value, String currency) {
		trace("accountUpdateMulti");
	}

	public void accountUpdateMultiEnd( int reqId) {
		trace("accountUpdateMultiEnd");
	}

	/* ***************************************************************
	 * Helpers
	 *****************************************************************/
	protected void trace(String method) {
		log.trace(method);
	}

	private void sleep(int msec) {
		try {
			Thread.sleep(msec);
		} catch (InterruptedException e) {
			e.printStackTrace();
			Thread.currentThread().interrupt();
		}
	}

	private void attachDisconnectHook(final IBWrapper ut) {
		Runtime.getRuntime().addShutdownHook(new Thread(ut::disconnect));
	}
	
	public void connectAck() {
		m_client.startAPI();
	}

	@Override
	public void positionMulti(int i, String s, String s1, Contract contract, Decimal decimal, double v) {
		log.debug("IBWrapper.positionMulti " + "i = " + i + ", s = " + s + ", s1 = " + s1 + ", contract = " + contract + ", decimal = " + decimal + ", v = " + v);
	}

	@Override
	public void securityDefinitionOptionalParameter(int reqId, String exchange, int underlyingConId, String tradingClass, String multiplier, Set<String> expirations, Set<Double> strikes) {
		log.debug("IBWrapper.securityDefinitionOptionalParameter " + "reqId = " + reqId + ", exchange = " + exchange + ", underlyingConId = " + underlyingConId + ", tradingClass = " + tradingClass + ", multiplier = " + multiplier + ", expirations = " + expirations + ", strikes = " + strikes);
		optionsListener.securityDefinitionOptionalParameter(reqId, exchange, underlyingConId, tradingClass, multiplier, expirations, strikes);
	}

	@Override
	public void securityDefinitionOptionalParameterEnd(int reqId) {
		log.debug("IBWrapper.securityDefinitionOptionalParameterEnd " + "reqId = " + reqId);
		optionsListener.securityDefinitionOptionalParameterEnd(reqId);
	}

	@Override
	public void softDollarTiers(int reqId, SoftDollarTier[] tiers) {
		log.debug("IBWrapper.softDollarTiers " + "reqId = " + reqId + ", tiers = " + Arrays.deepToString(tiers));
	}

    @Override
    public void familyCodes(FamilyCode[] familyCodes) {
		log.debug("IBWrapper.familyCodes " + "familyCodes = " + java.util.Arrays.deepToString(familyCodes));
    }

    @Override
    public void symbolSamples(int reqId, ContractDescription[] contractDescriptions) {
		System.out.println("Contract Descriptions. Request: " + reqId + "\n");
		for (ContractDescription  cd : contractDescriptions) {
			Contract c = cd.contract();
			StringBuilder derivativeSecTypesSB = new StringBuilder();
			for (String str : cd.derivativeSecTypes()) {
				derivativeSecTypesSB.append(str);
				derivativeSecTypesSB.append(",");
			}
			System.out.print("Contract. ConId: " + c.conid() + ", Symbol: " + c.symbol() + ", SecType: " + c.secType() +
					", PrimaryExch: " + c.primaryExch() + ", Currency: " + c.currency() +
					", DerivativeSecTypes:[" + derivativeSecTypesSB + "]");
		}
		System.out.println();
	}

	@Override
	public void historicalDataEnd(int reqId, String startDateStr, String endDateStr) {
		log.debug("historicalDataEnd " +
				"reqId = " + reqId +
				", startDateStr = " + startDateStr +
				", endDateStr = " + endDateStr);
		historicalDateListener.historicalDataEnd(reqId, startDateStr, endDateStr);
	}

	@Override
	public void mktDepthExchanges(DepthMktDataDescription[] depthMktDataDescriptions) {
		log.debug("IBWrapper.mktDepthExchanges " + "depthMktDataDescriptions = " + Arrays.deepToString(depthMktDataDescriptions));
	}

	@Override
	public void tickNews(int tickerId, long timeStamp, String providerCode, String articleId, String headline, String extraData) {
		log.debug("IBWrapper.tickNews " + "tickerId = " + tickerId + ", timeStamp = " + timeStamp + ", providerCode = " + providerCode + ", articleId = " + articleId + ", headline = " + headline + ", extraData = " + extraData);		
	}

	@Override
	public void smartComponents(int reqId, Map<Integer, Entry<String, Character>> theMap) {
		log.debug("IBWrapper.smartComponents " + "reqId = " + reqId + ", theMap = " + theMap);
	}

	@Override
	public void tickReqParams(int tickerId, double minTick, String bboExchange, int snapshotPermissions) {
		log.debug("IBWrapper.tickReqParams " + "tickerId = " + tickerId + ", minTick = " + minTick + ", bboExchange = " + bboExchange + ", snapshotPermissions = " + snapshotPermissions);		
	}

	@Override
	public void newsProviders(NewsProvider[] newsProviders) {
		log.debug("IBWrapper.newsProviders " + "newsProviders = " + Arrays.deepToString(newsProviders));
	}

	@Override
	public void newsArticle(int requestId, int articleType, String articleText) {
		log.debug("IBWrapper.newsArticle " + "requestId = " + requestId + ", articleType = " + articleType + ", articleText = " + articleText);		
	}

	@Override
	public void historicalNews(int requestId, String time, String providerCode, String articleId, String headline) {
		log.debug("IBWrapper.historicalNews " + "requestId = " + requestId + ", time = " + time + ", providerCode = " + providerCode + ", articleId = " + articleId + ", headline = " + headline);
	}

	@Override
	public void historicalNewsEnd(int requestId, boolean hasMore) {
		log.debug("IBWrapper.historicalNewsEnd " + "requestId = " + requestId + ", hasMore = " + hasMore);		
	}

	@Override
	public void headTimestamp(int reqId, String headTimestamp) {
		historicalDateListener.headTimestamp(reqId, headTimestamp);
	}

	@Override
	public void histogramData(int reqId, List<HistogramEntry> items) {
		log.debug("IBWrapper.histogramData " + "reqId = " + reqId + ", items = " + items);
	}

    @Override
    public void historicalDataUpdate(int reqId, Bar bar) {
		log.debug("historicalDataUpdate " +
				"reqId = " + reqId +
				", bar = " + bar);
        historicalDateListener.historicalDataUpdate(reqId, bar);
    }

    @Override
    public void pnl(int reqId, double dailyPnL, double unrealizedPnL, double realizedPnL) {
		log.debug("IBWrapper.pnl " + "reqId = " + reqId + ", dailyPnL = " + dailyPnL + ", unrealizedPnL = " + unrealizedPnL + ", realizedPnL = " + realizedPnL);
    }

	@Override
    public void pnlSingle(int reqId, Decimal pos, double dailyPnL, double unrealizedPnL, double realizedPnL, double value) {
//	public void pnlSingle(int i, Decimal decimal, double v, double v1, double v2, double v3) {
		log.debug("IBWrapper.pnlSingle " + "reqId = " + reqId + ", pos = " + pos + ", dailyPnL = " + dailyPnL + ", unrealizedPnL = " + unrealizedPnL + ", realizedPnL = " + realizedPnL + ", value = " + value);
	}

	@Override
	public void rerouteMktDataReq(int reqId, int conId, String exchange) {
		log.debug("IBWrapper.rerouteMktDataReq " + "reqId = " + reqId + ", conId = " + conId + ", exchange = " + exchange);
	}

	@Override
	public void rerouteMktDepthReq(int reqId, int conId, String exchange) {
		log.debug("IBWrapper.rerouteMktDepthReq " + "reqId = " + reqId + ", conId = " + conId + ", exchange = " + exchange);
	}

	@Override
	public void marketRule(int marketRuleId, PriceIncrement[] priceIncrements) {
		log.debug("IBWrapper.marketRule " + "marketRuleId = " + marketRuleId + ", priceIncrements = " + Arrays.deepToString(priceIncrements));		
	}


    @Override
    public void historicalTicks(int reqId, List<HistoricalTick> ticks, boolean last) {
		log.debug("IBWrapper.historicalTicks " + "reqId = " + reqId + ", ticks = " + ticks + ", last = " + last);
    }

    @Override
    public void historicalTicksBidAsk(int reqId, List<HistoricalTickBidAsk> ticks, boolean done) {
		log.debug("historicalTicksBidAsk " + "reqId = " + reqId + ", ticks = " + ticks + ", done = " + done);
    }


    @Override
    public void historicalTicksLast(int reqId, List<HistoricalTickLast> ticks, boolean done) {
		log.debug("historicalTicksLast " + "reqId = " + reqId + ", ticks = " + ticks + ", done = " + done);
    }

	@Override
	public void tickByTickAllLast(int i, int i1, long l, double v, Decimal decimal, TickAttribLast tickAttribLast, String s, String s1) {
		log.debug("IBWrapper.tickByTickAllLast " + "i = " + i + ", i1 = " + i1 + ", l = " + l + ", v = " + v + ", decimal = " + decimal + ", tickAttribLast = " + tickAttribLast + ", s = " + s + ", s1 = " + s1);
	}

	@Override
	public void tickByTickBidAsk(int i, long l, double v, double v1, Decimal decimal, Decimal decimal1, TickAttribBidAsk tickAttribBidAsk) {
		log.debug("IBWrapper.tickByTickBidAsk " + "i = " + i + ", l = " + l + ", v = " + v + ", v1 = " + v1 + ", decimal = " + decimal + ", decimal1 = " + decimal1 + ", tickAttribBidAsk = " + tickAttribBidAsk);
	}

//	@Override
//	public void tickByTickAllLast(int i, int i1, long l, double v, long l1, TickAttribLast tickAttribLast, String s, String s1) {
//		log.debug("tickByTickAllLast " + "i = " + i + ", i1 = " + i1 + ", l = " + l + ", v = " + v + ", l1 = " + l1 + ", tickAttribLast = " + tickAttribLast + ", s = " + s + ", s1 = " + s1);
//	}

//	@Override
//	public void tickByTickBidAsk(int i, long l, double v, double v1, long l1, long l2, TickAttribBidAsk tickAttribBidAsk) {
//		log.debug("tickByTickBidAsk " + "i = " + i + ", l = " + l + ", v = " + v + ", v1 = " + v1 + ", l1 = " + l1 + ", l2 = " + l2 + ", tickAttribBidAsk = " + tickAttribBidAsk);
//	}
//
//	@Override
//    public void tickByTickAllLast(int reqId, int tickType, long time, double price, int size, TickAttribLast tickAttribLast,
//            String exchange, String specialConditions) {
//        // TODO Auto-generated method stub
//    }
//
//    @Override
//    public void tickByTickBidAsk(int reqId, long time, double bidPrice, double askPrice, int bidSize, int askSize,
//            TickAttribBidAsk tickAttribBidAsk) {
//        // TODO Auto-generated method stub
//    }

    @Override
    public void tickByTickMidPoint(int reqId, long time, double midPoint) {
		log.debug("IBWrapper.tickByTickMidPoint " + "reqId = " + reqId + ", time = " + time + ", midPoint = " + midPoint);
	}

    @Override
    public void orderBound(long orderId, int apiClientId, int apiOrderId) {
		log.debug("IBWrapper.orderBound " + "orderId = " + orderId + ", apiClientId = " + apiClientId + ", apiOrderId = " + apiOrderId);
    }

    @Override
    public void completedOrder(Contract contract, Order order, OrderState orderState) {
		log.debug("IBWrapper.completedOrder " + "contract = " + contract + ", order = " + order + ", orderState = " + orderState);
    }

    @Override
    public void completedOrdersEnd() {
		log.debug("IBWrapper.completedOrdersEnd");
    }

	@Override
	public void replaceFAEnd(int i, String s) {
		log.debug("replaceFAEnd " + "i = " + i + ", s = " + s);
	}

	@Override
	public void wshMetaData(int i, String s) {
		log.debug("wshMetaData " + "i = " + i + ", s = " + s);
	}

	@Override
	public void wshEventData(int i, String s) {
		log.debug("wshEventData " + "i = " + i + ", s = " + s);
	}

	@Override
	public void historicalSchedule(int i, String s, String s1, String s2, List<HistoricalSession> list) {
		log.debug("historicalSchedule i = " + i + ", s = " + s + ", s1 = " + s1 + ", s2 = " + s2 + ", list = " + list);
	}

	@Override
	public void userInfo(int i, String s) {
		log.debug("userInfo " + i + " " + s);
	}

//	public EJavaSignal getSignal() {
//		return m_signal;
//	}

	public void patientlyConnect() throws ConnectionException {
		long start = System.currentTimeMillis();
		long end = start + patientConnectTimeout;
		long now;
		while ((now = System.currentTimeMillis()) < end && !client().isConnected()) {
			log.debug("patientlyConnect " + (now-start) + " < " + (end-start));
			connect();
			sleep(patienceStep);
		}
		if (!client().isConnected()) {
			RunReport.loggedError("connect: Failed to connect");
			throw new ConnectionException("Cannot connect");
		} else {
			RunReport.info("Connected to TWS");
		}
	}

	public void reconnect() {
		if (!mainClient().isConnected()) {
			connect();
		}
	}

	public void setPortfolioManager(PortfolioManager portfolioManager) {
		this.portfolioManager = portfolioManager;
		this.historicalDateListener = portfolioManager.getHistoryManager();
	}
}
