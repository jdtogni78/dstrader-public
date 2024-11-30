package com.dotstar.dstrader.standalone.portfolio.orders;

import com.dotstar.dstrader.IBWrapper;
import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.exceptions.*;
import com.dotstar.dstrader.portfolio.model.StockOrder;
import com.dotstar.dstrader.portfolio.orders.IBOrderExecutor;
import com.dotstar.dstrader.standalone.TestUtils;
import com.ib.client.Contract;
import com.ib.client.EClientSocket;
import com.ib.client.Order;
import org.jetbrains.annotations.NotNull;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;
import org.testng.annotations.BeforeMethod;
import org.testng.annotations.Test;

import static org.mockito.Mockito.*;
import static org.testng.AssertJUnit.assertEquals;

@Test
public class TestIBOrderExecutor {

    @Mock private IBWrapper ibWrapper;
    
    @Mock private EClientSocket eClientSocket;
    
    private IBOrderExecutor orderExecutor;
    private PortfolioManager portfolioManager;

    @BeforeMethod
    void setUp() {
        MockitoAnnotations.openMocks(this);
        ibWrapper = mock(IBWrapper.class);
        eClientSocket = mock(EClientSocket.class);
        when(ibWrapper.mainClient()).thenReturn(eClientSocket);

        portfolioManager = new PortfolioManager(ibWrapper);
        orderExecutor = new IBOrderExecutor(ibWrapper);
    }

    public void testShouldNotPlaceOrder() throws Exception {
        // Arrange
        IBOrderExecutor.nextValidId(0); // Reset static nextOrderId
        
        // Simulate async update of nextOrderId
        doAnswer(invocation -> {
            IBOrderExecutor.nextValidId(100);
            return null;
        }).when(eClientSocket).reqIds(-1);

        // Act
        int orderId = orderExecutor.getNextOrderId();

        // Assert
        assertEquals(100, orderId);
        verify(ibWrapper).validateConnection();
        verify(eClientSocket).reqIds(-1);
    }

    public void testShouldIncrement() throws Exception {
        // Arrange
        IBOrderExecutor.nextValidId(42);

        // Act
        int orderId = orderExecutor.getNextOrderId();

        // Assert
        assertEquals(43, orderId);
        verify(ibWrapper, never()).validateConnection();
        verify(eClientSocket, never()).reqIds(-1);
    }

//    public void testPlaceOrder_WhenDryRunEnabled_ShouldNotPlaceOrder() throws Exception {
//        // Arrange
//        orderExecutor.setDryRun(true);
//        StockOrder stockOrder = createTestOrder();
//        IBOrderExecutor.nextValidId(1);
//
//        // Act
//        orderExecutor.placeOrder(stockOrder, 10000.0);
//
//        // Assert
//        verify(eClientSocket, never()).placeOrder(anyInt(), any(Contract.class), any(Order.class));
//    }

//    public void testPlaceOrder_WhenDryRunDisabled_ShouldPlaceOrder() throws Exception {
//        // Arrange
//        orderExecutor.setDryRun(false);
//        StockOrder stockOrder = createTestOrder();
//        IBOrderExecutor.nextValidId(1);
//
//        // Act
//        orderExecutor.placeOrder(stockOrder, 10000.0);
//
//        // Assert
//        verify(eClientSocket).placeOrder(eq(1), any(Contract.class), any(Order.class));
//    }

    public void testCancelOrder_WhenDryRunEnabled_ShouldNotCancelOrder() {
        // Arrange
        orderExecutor.setDryRun(true);
        Order order = new Order();
        order.orderId(123);

        // Act
        orderExecutor.cancelOrder(order);

        // Assert
        verify(eClientSocket, never()).cancelOrder(anyInt(), anyString());
    }

    public void testCancelOrder_WhenDryRunDisabled_ShouldCancelOrder() {
        // Arrange
        orderExecutor.setDryRun(false);
        Order order = new Order();
        order.orderId(123);

        // Act
        orderExecutor.cancelOrder(order);

        // Assert
        verify(eClientSocket).cancelOrder(123, null);
    }

    private @NotNull StockOrder createTestOrder() throws RunnableException, MissingSymbolException, ConfigurationException, NoPriceException {
        return TestUtils.createStockMarketOrder(portfolioManager, "AAPL", 100);
    }

}