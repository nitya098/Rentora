package com.rentora.demo;

import java.awt.BasicStroke;
import java.awt.Color;
import java.awt.GradientPaint;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import javax.imageio.ImageIO;

/**
 * Simple drawn "photos" for the demo inspection and repair: a wall, a floor and the thing being recorded.
 * Generated rather than bundled, so the demo carries no real photographs of anyone's home. No text is drawn: AWT
 * text needs system fonts, which the slim production image doesn't have (the app shows the item name instead).
 */
final class DemoImages {

    static final int WIDTH = 960;
    static final int HEIGHT = 720;

    enum Subject { WALL, WINDOW, SINK, FAN, DOOR, FLOOR }

    private DemoImages() {}

    static byte[] photo(Subject subject, Color wall) {
        BufferedImage image = new BufferedImage(WIDTH, HEIGHT, BufferedImage.TYPE_INT_RGB);
        Graphics2D g = image.createGraphics();
        g.setRenderingHint(RenderingHints.KEY_ANTIALIASING, RenderingHints.VALUE_ANTIALIAS_ON);
        int floorY = HEIGHT * 3 / 4;
        g.setPaint(new GradientPaint(0, 0, wall.brighter(), 0, floorY, wall));
        g.fillRect(0, 0, WIDTH, floorY);
        g.setPaint(new GradientPaint(0, floorY, new Color(0xB8, 0x9B, 0x76), 0, HEIGHT, new Color(0x8C, 0x70, 0x52)));
        g.fillRect(0, floorY, WIDTH, HEIGHT - floorY);
        g.setColor(new Color(0xE9, 0xE4, 0xD8));
        g.fillRect(0, floorY - 14, WIDTH, 14);
        switch (subject) {
            case WINDOW -> {
                g.setColor(new Color(0xF4, 0xF1, 0xEA));
                g.fillRect(300, 120, 360, 300);
                g.setColor(new Color(0x9C, 0xC3, 0xE0));
                g.fillRect(318, 138, 156, 264);
                g.fillRect(486, 138, 156, 264);
            }
            case SINK -> {
                g.setColor(new Color(0x7A, 0x6A, 0x58));
                g.fillRect(180, 380, 600, 160);
                g.setColor(new Color(0xD8, 0xDD, 0xE2));
                g.fillRoundRect(330, 350, 300, 60, 30, 30);
                g.setColor(new Color(0x9A, 0xA3, 0xAC));
                g.fillRect(470, 280, 20, 80);
                g.setColor(new Color(0x5B, 0x8F, 0xC0, 160));
                g.fillOval(560, 520, 140, 40);
            }
            case FAN -> {
                g.setColor(new Color(0x6B, 0x5B, 0x4A));
                g.fillRect(470, 0, 20, 160);
                g.setStroke(new BasicStroke(26, BasicStroke.CAP_ROUND, BasicStroke.JOIN_ROUND));
                g.drawLine(480, 180, 240, 230);
                g.drawLine(480, 180, 720, 230);
                g.drawLine(480, 180, 480, 330);
                g.fillOval(445, 150, 70, 60);
            }
            case DOOR -> {
                g.setColor(new Color(0x8E, 0x5E, 0x3C));
                g.fillRect(360, 110, 240, floorY - 110);
                g.setColor(new Color(0xD9, 0xB3, 0x4A));
                g.fillOval(560, 330, 22, 22);
            }
            case FLOOR -> {
                g.setColor(new Color(0xF0, 0xEC, 0xE2));
                for (int x = 0; x < WIDTH; x += 120) {
                    g.drawLine(x, floorY, x - 80, HEIGHT);
                }
            }
            case WALL -> {
                g.setColor(wall.darker());
                g.setStroke(new BasicStroke(3));
                g.drawLine(520, 160, 560, 230);
                g.drawLine(560, 230, 545, 300);
            }
        }
        g.dispose();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        try {
            ImageIO.write(image, "jpeg", out);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        return out.toByteArray();
    }
}
