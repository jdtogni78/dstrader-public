package com.dotstar.dstrader.standalone;

import com.dotstar.dstrader.portfolio.exceptions.*;
import com.ib.client.Order;
import com.ib.client.OrderType;
import org.testng.Assert;
import org.testng.annotations.Test;

/**
 * Tests for all exception classes to ensure coverage.
 * Tests constructors and message propagation.
 */
@Test
public class TestExceptions {

    // ========== Simple String constructor exceptions ==========

    public void testNoPriceException() {
        String msg = "No price for AAPL";
        NoPriceException ex = new NoPriceException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
        Assert.assertTrue(ex instanceof Exception);
    }

    public void testNoAccountException() {
        String msg = "Account not found";
        NoAccountException ex = new NoAccountException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    public void testMissingSymbolException() {
        String symbol = "INVALID";
        MissingSymbolException ex = new MissingSymbolException(symbol);
        Assert.assertEquals(ex.getMessage(), symbol);
    }

    public void testAPIException() {
        String msg = "API call failed";
        APIException ex = new APIException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    public void testInsufficientCashException() {
        String msg = "Not enough cash";
        InsufficientCashException ex = new InsufficientCashException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    public void testOrderIdException() {
        String msg = "Invalid order ID";
        OrderIdException ex = new OrderIdException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    public void testOrderException() {
        String msg = "Order failed";
        OrderException ex = new OrderException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    public void testNoPortfolioException() {
        String msg = "Portfolio not found";
        NoPortfolioException ex = new NoPortfolioException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    // ========== RunnableException and subclasses ==========

    public void testRunnableException_StringConstructor() {
        String msg = "Runnable error";
        RunnableException ex = new RunnableException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
        Assert.assertNull(ex.getCause());
    }

    public void testRunnableException_StringAndCauseConstructor() {
        String msg = "Runnable error with cause";
        Exception cause = new RuntimeException("root cause");
        RunnableException ex = new RunnableException(msg, cause);
        Assert.assertEquals(ex.getMessage(), msg);
        Assert.assertEquals(ex.getCause(), cause);
    }

    public void testIncompleteAccountException() {
        String msg = "Account incomplete";
        IncompleteAccountException ex = new IncompleteAccountException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
        Assert.assertTrue(ex instanceof RunnableException);
    }

    public void testCannotCreateStockInfo_StringConstructor() {
        String msg = "Cannot create stock";
        CannotCreateStockInfo ex = new CannotCreateStockInfo(msg);
        Assert.assertEquals(ex.getMessage(), msg);
        Assert.assertTrue(ex instanceof RunnableException);
    }

    public void testCannotCreateStockInfo_StringAndCauseConstructor() {
        String msg = "Cannot create stock with cause";
        Exception cause = new IllegalArgumentException("bad symbol");
        CannotCreateStockInfo ex = new CannotCreateStockInfo(msg, cause);
        Assert.assertEquals(ex.getMessage(), msg);
        Assert.assertEquals(ex.getCause(), cause);
    }

    // ========== InvalidOrderTypeException (has Order constructor) ==========

    public void testInvalidOrderTypeException_StringConstructor() {
        String msg = "Invalid order type";
        InvalidOrderTypeException ex = new InvalidOrderTypeException(msg);
        Assert.assertEquals(ex.getMessage(), msg);
    }

    public void testInvalidOrderTypeException_OrderConstructor() {
        Order order = new Order();
        order.orderId(12345);
        order.orderType(OrderType.None);

        InvalidOrderTypeException ex = new InvalidOrderTypeException(order);
        Assert.assertTrue(ex.getMessage().contains("12345"));
        Assert.assertTrue(ex.getMessage().contains("Invalid Order type"));
    }

    // ========== Test throw and catch behavior ==========

    @Test(expectedExceptions = NoPriceException.class)
    public void testNoPriceException_ThrowCatch() throws NoPriceException {
        throw new NoPriceException("test throw");
    }

    @Test(expectedExceptions = MissingSymbolException.class)
    public void testMissingSymbolException_ThrowCatch() throws MissingSymbolException {
        throw new MissingSymbolException("UNKNOWN");
    }

    @Test(expectedExceptions = RunnableException.class)
    public void testRunnableException_ThrowCatch() throws RunnableException {
        throw new RunnableException("test runnable");
    }
}
