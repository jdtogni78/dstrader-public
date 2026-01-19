package com.dotstar.dstrader.paper;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.ContractListener;
import com.dotstar.dstrader.portfolio.utils.PortfolioUtils;
import com.ib.client.Contract;
import com.ib.client.ContractDetails;
import com.ib.client.Types;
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
 * Test crypto contract validation against TWS
 *
 * To run: Start TWS Paper Trading, then run this test
 */
@Test()
public class TestCryptoContractValidation {
    private static final Logger log = LogManager.getLogger("TestCryptoContractValidation");
    private IBWrapper ibWrapper;

    @BeforeMethod
    public void setup() {
        log.info("=== Setting up connection to TWS Paper ===");
        ibWrapper = new IBWrapper();
        ibWrapper.port = IBWrapper.ib_paper_port; // 4002
        ibWrapper.connect();
        Assert.assertTrue(ibWrapper.mainClient().isConnected(), "Should be connected to TWS");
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
     * Test 1: BTC with SMART exchange - IB accepts this contract
     * Note: While PAXOS is preferred, SMART+primaryExch(PAXOS) also works for validation
     */
    @Test
    public void testBTCWithSMARTExchange_IsValid() {
        log.info("=== TEST 1: BTC with SMART exchange (valid with primaryExch) ===");

        Contract contract = new Contract();
        contract.symbol("BTC");
        contract.secType(Types.SecType.CRYPTO);
        contract.currency("USD");
        contract.exchange("SMART");
        contract.primaryExch("PAXOS");

        boolean valid = validateContractWithTWS(contract, "BTC-SMART");

        log.info("BTC on SMART exchange validation result: " + valid);
        Assert.assertTrue(valid, "BTC contract with SMART+primaryExch(PAXOS) should be VALID");
        log.info("✓ Test passed: SMART exchange with primaryExch works for crypto");
    }

    /**
     * Test 2: BTC with PAXOS exchange - Should SUCCEED
     * This is the correct configuration
     */
    @Test
    public void testBTCWithPAXOSExchange_ShouldSucceed() {
        log.info("=== TEST 2: BTC with PAXOS exchange (CORRECT - should succeed) ===");

        Contract contract = new Contract();
        contract.symbol("BTC");
        contract.secType(Types.SecType.CRYPTO);
        contract.currency("USD");
        contract.exchange("PAXOS");        // ✅ CORRECT for crypto!

        boolean valid = validateContractWithTWS(contract, "BTC-PAXOS");

        log.info("BTC on PAXOS exchange validation result: " + valid);
        Assert.assertTrue(valid, "BTC contract with PAXOS exchange should be VALID");
        log.info("✓ Test passed: PAXOS exchange correctly accepted for crypto");
    }

    /**
     * Test 3: ETH with PAXOS exchange - Should SUCCEED
     */
    @Test
    public void testETHWithPAXOSExchange_ShouldSucceed() {
        log.info("=== TEST 3: ETH with PAXOS exchange (CORRECT - should succeed) ===");

        Contract contract = new Contract();
        contract.symbol("ETH");
        contract.secType(Types.SecType.CRYPTO);
        contract.currency("USD");
        contract.exchange("PAXOS");        // ✅ CORRECT for crypto!

        boolean valid = validateContractWithTWS(contract, "ETH-PAXOS");

        log.info("ETH on PAXOS exchange validation result: " + valid);
        Assert.assertTrue(valid, "ETH contract with PAXOS exchange should be VALID");
        log.info("✓ Test passed: ETH validated successfully");
    }

    /**
     * Test 4: Stock (SPY) with SMART exchange - Should SUCCEED
     * Make sure we don't break stock trading
     */
    @Test
    public void testSPYWithSMARTExchange_ShouldSucceed() {
        log.info("=== TEST 4: SPY with SMART exchange (stock - should succeed) ===");

        Contract contract = new Contract();
        contract.symbol("SPY");
        contract.secType(Types.SecType.STK);
        contract.currency("USD");
        contract.exchange("SMART");        // ✅ CORRECT for stocks!
        contract.primaryExch("ARCA");

        boolean valid = validateContractWithTWS(contract, "SPY-SMART");

        log.info("SPY on SMART exchange validation result: " + valid);
        Assert.assertTrue(valid, "SPY contract with SMART exchange should be VALID");
        log.info("✓ Test passed: SMART exchange works fine for stocks");
    }

    /**
     * Helper method: Validate contract with TWS using reqContractDetails
     */
    private boolean validateContractWithTWS(Contract contract, String testName) {
        log.info("Requesting contract details for: " + testName);
        log.info("  Symbol: " + contract.symbol());
        log.info("  SecType: " + contract.secType());
        log.info("  Exchange: " + contract.exchange());
        log.info("  Currency: " + contract.currency());

        AtomicReference<ContractDetails> detailsRef = new AtomicReference<>();
        AtomicBoolean received = new AtomicBoolean(false);
        AtomicBoolean ended = new AtomicBoolean(false);

        int reqId = (int) (System.currentTimeMillis() % 100000);

        // Set up contract listener - implement ContractListener interface
        ibWrapper.setContractListener(new ContractListener() {
            @Override
            public void contractDetails(int reqIdReceived, ContractDetails contractDetails) {
                if (reqIdReceived == reqId) {
                    log.info("✓ Received contract details:");
                    log.info("  ConId: " + contractDetails.contract().conid());
                    log.info("  Long Name: " + contractDetails.longName());
                    log.info("  Market Name: " + contractDetails.marketName());
                    log.info("  Valid Exchanges: " + contractDetails.validExchanges());
                    detailsRef.set(contractDetails);
                    received.set(true);
                }
            }

            @Override
            public void contractDetailsEnd(int reqIdReceived) {
                if (reqIdReceived == reqId) {
                    log.info("Contract details end for reqId: " + reqId);
                    ended.set(true);
                }
            }
        });

        // Request contract details from TWS
        ibWrapper.mainClient().reqContractDetails(reqId, contract);
        log.info("Sent reqContractDetails with reqId: " + reqId);

        // Wait for response (5 second timeout)
        BooleanSupplier responseReceived = () -> ended.get();
        PortfolioUtils.waitResponse(responseReceived, 5000);

        if (!ended.get()) {
            log.error("❌ TIMEOUT: No response from TWS after 5 seconds");
            return false;
        }

        if (!received.get()) {
            log.warn("❌ Contract details request completed but NO contract details received");
            log.warn("   This likely means the contract is INVALID");
            return false;
        }

        log.info("✓ Contract validation succeeded");
        return true;
    }

    /**
     * Main method for quick standalone testing
     */
    public static void main(String[] args) {
        TestCryptoContractValidation test = new TestCryptoContractValidation();

        try {
            test.setup();

            System.out.println("\n" + "=".repeat(70));
            System.out.println("CRYPTO CONTRACT VALIDATION TEST");
            System.out.println("=".repeat(70) + "\n");

            // Run all tests
            test.testBTCWithSMARTExchange_IsValid();
            System.out.println();

            test.testBTCWithPAXOSExchange_ShouldSucceed();
            System.out.println();

            test.testETHWithPAXOSExchange_ShouldSucceed();
            System.out.println();

            test.testSPYWithSMARTExchange_ShouldSucceed();

            System.out.println("\n" + "=".repeat(70));
            System.out.println("ALL TESTS COMPLETED");
            System.out.println("=".repeat(70));

        } catch (Exception e) {
            e.printStackTrace();
        } finally {
            test.teardown();
        }
    }
}
