package com.dotstar.dstrader.portfolio.utils;

import com.dotstar.dstrader.portfolio.history.MultiPortfolioHistoryChart;
import lombok.extern.log4j.Log4j2;

import javax.imageio.ImageIO;
import javax.swing.*;
import java.awt.*;
import java.awt.image.BufferedImage;
import java.io.File;
import java.io.IOException;

@Log4j2
public class ChartUtils {
    public static void saveImage(String filename, String tag, JFrame myChart) throws IOException {
        Component c = myChart.getContentPane();
        JFrame frame = new JFrame();
        frame.setBackground(Color.WHITE);
        frame.setUndecorated(true);
        frame.getContentPane().add(c);
        frame.pack();
        BufferedImage bi = new BufferedImage(c.getWidth(), c.getHeight(), BufferedImage.TYPE_INT_ARGB);
        Graphics2D graphics = bi.createGraphics();
        c.print(graphics);
        graphics.dispose();
        frame.dispose();
        myChart.dispose();

        File outputfile = new File(PortfolioUtils.outPath(filename) + "_" + tag + ".png");
        ImageIO.write(bi, "png", outputfile);
        log.info("Saved image to " + outputfile.getAbsolutePath());
    }
}
