package com.dotstar.dstrader.portfolio.history;

import javax.swing.*;

import com.dotstar.dstrader.portfolio.exceptions.NoPortfolioException;
import com.dotstar.dstrader.portfolio.model.Portfolio;
import com.dotstar.dstrader.portfolio.model.StockInfo;
import org.jfree.chart.ChartFactory;
import org.jfree.chart.ChartPanel;
import org.jfree.chart.JFreeChart;
import org.jfree.chart.axis.*;
import org.jfree.data.time.Day;
import org.jfree.data.time.TimeSeries;
import org.jfree.data.time.TimeSeriesCollection;
import org.jfree.data.xy.XYDataset;

import java.awt.*;
import java.io.Serial;
import java.text.SimpleDateFormat;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public class PortfolioHistoryChart extends DSChart {

    @Serial
    private static final long serialVersionUID = 1L;


    public PortfolioHistoryChart(String name) {
        super(name);
    }
}