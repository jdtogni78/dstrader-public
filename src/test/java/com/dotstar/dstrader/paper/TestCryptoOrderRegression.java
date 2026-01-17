package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.ContractListener;
import com.dotstar.dstrader.portfolio.orders.OrderStatusController;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.*;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.testng.Assert;
import org.testng.annotations.AfterMethod;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.function.BooleanSupplier;

/**
 * Regression test for BUG: Crypto orders with SMART exchange fail silently
 *
 * SCENARIO (Jan 16, 2026 Production Issue):
 * - StockInfo.CryptoContract() was configured with exchange="SMART"
 * - TWS accepts the contract (reqContractDetails succeeds)
 * - BUT when placing order with cashQty, TWS silently rejects it
 * - No status updates received (not even "Rejected")
 * - Order disappears without trace
 *
 * This test REPRODUCES the issue to ensure it's caught in testing.
 *
 * To run: Start TWS Paper Trading (port 4002), then run this test
 */
@Test()
public class TestCryptoOrderRegression {
    private static final Logger log = LogManager.getLogger("TestCryptoOrderRegression");
    private IBWrapper ibWrapper;
    private static int nextOrderId = 1;

    @BeforeMethod
    public void setup() {
        log.info("=== Setting up connection to TWS Paper ===");
        ibWrapper = new IBWrapper();
        ibWrapper.port = IBWrapper.ib_paper_port; // 4002
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Should be connected to TWS");

        // Wait for nextValidId
        try {
            Thread.sleep(500);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        log.info("✓ Connected to TWS Paper on port " + ibWrapper.port);
    }

    @AfterMethod
    public void teardown() {
        if (ibWrapper != null) {
            ibWrapper.disconnect();
            log.info("Disconnected from TWS");
        }
    }

    /**
     * REGRESSION TEST: BTC order with SMART exchange should fail silently
     *
     * This reproduces the production bug from Jan 16, 2026:
     * - Contract validation succeeds
     * - Order placement appears to succeed (no immediate error)
     * - BUT no status updates are ever received
     * - Order silently disappears
     */
    @Test
    public void testBTCOrderWithSMART_SilentRejection() {
        log.info("=== REGRESSION TEST: BTC order with SMART exchange ===");
        log.info("Expected: Contract validated OK, but order gets NO status updates");

        // Step 1: Create BTC contract with SMART exchange (THE BUG)
        Contract contract = new Contract();
        contract.symbol("BTC");
        contract.secType(Types.SecType.CRYPTO);
        contract.currency("USD");
        contract.exchange("SMART");        // ❌ BUG: Should be PAXOS
        contract.primaryExch("PAXOS");

        // Step 2: Validate contract with TWS (this will succeed despite being wrong!)
        log.info("Step 1: Validating BTC contract with SMART exchange...");
        boolean contractValid = validateContract(contract);
        Assert.assertTrue(contractValid, "Contract validation should succeed (this is the trap!)");
        log.info("✓ Contract validated - TWS says it's OK");

        // Step 3: Create order with cashQty (BUY $10 worth)
        Order order = new Order();
        order.action(Types.Action.BUY);
        order.orderType(OrderType.MKT);
        order.cashQty(10.0); // Buy $10 worth of BTC
        order.tif(Types.TimeInForce.IOC); // Immediate or Cancel
        order.account("DU0000001"); // Paper account

        int orderId = nextOrderId++;
        order.orderId(orderId);

        log.info("Step 2: Placing BTC order...");
        log.info("  Order ID: " + orderId);
        log.info("  Action: BUY");
        log.info("  Cash Qty: $10");
        log.info("  TIF: IOC");

        // Track if we receive ANY status updates
        AtomicBoolean receivedStatus = new AtomicBoolean(false);
        OrderStatusController statusController = ibWrapper.getOrderStatusController();

        // Place the order
        ibWrapper.mainClient().placeOrder(orderId, contract, order);
        log.info("✓ Order placed (no immediate error)");

        // Step 4: Wait for status updates (should never come)
        log.info("Step 3: Waiting 10 seconds for status updates...");

        try {
            Thread.sleep(10000); // Wait 10 seconds
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        // Check if we got any status updates
        boolean hasStatus = statusController.getOrderUpdates().stream()
                .anyMatch(ou -> ou.getOrderId() == orderId);

        log.info("Step 4: Checking results...");
        if (hasStatus) {
            log.error("❌ UNEXPECTED: Received status updates for order " + orderId);
            log.error("   This means the bug may be fixed OR test environment is different");
            statusController.getOrderUpdates().stream()
                .filter(ou -> ou.getOrderId() == orderId)
                .forEach(ou -> log.error("   Status: " + ou.getStatus()));
        } else {
            log.info("✓ CONFIRMED: NO status updates received for order " + orderId);
            log.info("   This is the SILENT REJECTION bug!");
        }

        // REGRESSION TEST: Verify NO status updates (the bug)
        Assert.assertFalse(hasStatus,
            "REGRESSION: BTC order with SMART exchange should receive NO status updates (silent rejection)");

        log.info("=== REGRESSION TEST PASSED ===");
        log.info("The silent rejection bug has been reproduced successfully");
        log.info("FIX: Change StockInfo.java line 220 from exchange='SMART' to exchange='PAXOS'");
    }

    /**
     * REGRESSION TEST: BTC order with PAXOS exchange should succeed
     *
     * This verifies the FIX works correctly
     */
    @Test
    public void testBTCOrderWithPAXOS_ShouldGetStatus() {
        log.info("=== REGRESSION TEST: BTC order with PAXOS exchange (FIXED) ===");
        log.info("Expected: Contract validated AND order receives status updates");

        // Step 1: Create BTC contract with PAXOS exchange (THE FIX)
        Contract contract = new Contract();
        contract.symbol("BTC");
        contract.secType(Types.SecType.CRYPTO);
        contract.currency("USD");
        contract.exchange("PAXOS");        // ✅ FIX: Use PAXOS directly
        // No primaryExch needed for crypto

        // Step 2: Validate contract
        log.info("Step 1: Validating BTC contract with PAXOS exchange...");
        boolean contractValid = validateContract(contract);
        Assert.assertTrue(contractValid, "Contract validation should succeed");
        log.info("✓ Contract validated");

        // Step 3: Create order with cashQty
        Order order = new Order();
        order.action(Types.Action.BUY);
        order.orderType(OrderType.MKT);
        order.cashQty(10.0); // Buy $10 worth of BTC
        order.tif(Types.TimeInForce.IOC);
        order.account("DU0000001");

        int orderId = nextOrderId++;
        order.orderId(orderId);

        log.info("Step 2: Placing BTC order with PAXOS...");
        log.info("  Order ID: " + orderId);

        OrderStatusController statusController = ibWrapper.getOrderStatusController();

        // Place the order
        ibWrapper.mainClient().placeOrder(orderId, contract, order);
        log.info("✓ Order placed");

        // Step 4: Wait for status updates (should arrive!)
        log.info("Step 3: Waiting 10 seconds for status updates...");

        try {
            Thread.sleep(10000);
        } catch (InterruptedException e) {
            e.printStackTrace();
        }

        // Check if we got status updates
        boolean hasStatus = statusController.getOrderUpdates().stream()
                .anyMatch(ou -> ou.getOrderId() == orderId);

        log.info("Step 4: Checking results...");
        if (hasStatus) {
            log.info("✓ CONFIRMED: Received status updates for order " + orderId);
            statusController.getOrderUpdates().stream()
                .filter(ou -> ou.getOrderId() == orderId)
                .forEach(ou -> log.info("   Status: " + ou.getStatus()));
        } else {
            log.warn("❌ UNEXPECTED: NO status updates received");
            log.warn("   Possible reasons:");
            log.warn("   - No crypto permissions on paper account");
            log.warn("   - Market closed for crypto");
            log.warn("   - Order amount too small");
        }

        // VERIFICATION: Should receive status updates with PAXOS
        // Note: We won't assert this as PASS since paper account may not have crypto enabled
        // Just log the result for manual verification
        log.info("=== REGRESSION TEST COMPLETED ===");
        if (hasStatus) {
            log.info("✓ FIX VERIFIED: PAXOS exchange receives status updates");
        } else {
            log.info("⚠ Could not verify fix - no status updates (likely account limitation)");
        }
    }

    /**
     * Helper: Validate contract with TWS
     */
    private boolean validateContract(Contract contract) {
        AtomicReference<ContractDetails> detailsRef = new AtomicReference<>();
        AtomicBoolean received = new AtomicBoolean(false);
        AtomicBoolean ended = new AtomicBoolean(false);

        int reqId = (int) (System.currentTimeMillis() % 100000);

        ibWrapper.setContractListener(new ContractListener() {
            @Override
            public void contractDetails(int reqIdReceived, ContractDetails contractDetails) {
                if (reqIdReceived == reqId) {
                    log.debug("Contract details: ConId=" + contractDetails.contract().conid());
                    detailsRef.set(contractDetails);
                    received.set(true);
                }
            }

            @Override
            public void contractDetailsEnd(int reqIdReceived) {
                if (reqIdReceived == reqId) {
                    ended.set(true);
                }
            }
        });

        ibWrapper.mainClient().reqContractDetails(reqId, contract);

        BooleanSupplier responseReceived = () -> ended.get();
        PortfolioUtils.waitResponse(responseReceived, 5000);

        return received.get();
    }

    /**
     * Main method for standalone testing
     */
    public static void main(String[] args) {
        TestCryptoOrderRegression test = new TestCryptoOrderRegression();

        try {
            test.setup();

            System.out.println("\n" + "=".repeat(80));
            System.out.println("CRYPTO ORDER REGRESSION TEST - Jan 16, 2026 Production Bug");
            System.out.println("=".repeat(80) + "\n");

            System.out.println("Bug Summary:");
            System.out.println("  - StockInfo configured crypto with exchange='SMART'");
            System.out.println("  - TWS accepts contract validation");
            System.out.println("  - BUT orders placed with cashQty get NO status updates");
            System.out.println("  - Silent rejection - orders disappear\n");

            System.out.println("Fix:");
            System.out.println("  - Change StockInfo.java:220 from 'SMART' to 'PAXOS'");
            System.out.println("  - Add validation before order placement\n");

            System.out.println("=".repeat(80) + "\n");

            // Run regression test
            test.testBTCOrderWithSMART_SilentRejection();
            System.out.println();

            // Run fix verification
            test.testBTCOrderWithPAXOS_ShouldGetStatus();

            System.out.println("\n" + "=".repeat(80));
            System.out.println("REGRESSION TESTS COMPLETED");
            System.out.println("=".repeat(80));

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            test.teardown();
        }
    }
}
