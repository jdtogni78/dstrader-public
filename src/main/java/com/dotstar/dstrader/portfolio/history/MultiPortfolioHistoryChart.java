package com.dotstar.dstrader.portfolio.history;

import com.dotstar.dstrader.portfolio.PortfolioManager;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import org.jfree.data.time.TimeSeriesCollection;

import java.awt.*;
import java.io.Serial;
import java.util.List;
import java.util.function.Function;

public class MultiPortfolioHistoryChart extends DSChart {

    @Serial
    private static final long serialVersionUID = 1L;
    private final List<PortfolioManager> portfolioManagers;

    public MultiPortfolioHistoryChart(List<PortfolioManager> portfolioManagers) {
        super("Portfolio History Chart");
        this.portfolioManagers = portfolioManagers;
    }

}