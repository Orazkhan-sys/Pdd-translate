package com.example.pddtranslator;

import java.util.ArrayList;
import java.util.List;

/**
 * Locates short captions on a two-column, light results grid. The small preview
 * has a fixed width to keep pixel work bounded regardless of display density.
 * There is no text inference here. ML Kit must still read a complete known label.
 */
final class SearchCardRows {
    static final int WIDTH = 576;
    private static final int COLUMN = WIDTH / 2;
    private static final int INSET = 6;
    private static final int MAX_ROWS = 16;

    static final class Band {
        final int left, top, right, bottom;
        final boolean sales;

        Band(int left, int top, int right, int bottom, boolean sales) {
            this.left = left;
            this.top = top;
            this.right = right;
            this.bottom = bottom;
            this.sales = sales;
        }
    }

    private static boolean red(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        return r > 140 && g < 190 && r - g > 55 && r - b > 45;
    }

    private static boolean gray(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        int low = Math.min(r, Math.min(g, b)), high = Math.max(r, Math.max(g, b));
        return low > 75 && high < 220 && high - low < 32;
    }

    private static boolean light(int color) {
        return (color >> 16 & 255) > 222 && (color >> 8 & 255) > 222 && (color & 255) > 222;
    }

    // A price line has red ink at the left, grey ink to the right and a
    // predominantly white background. A second red price belongs to another tile.
    private static boolean priceLine(int[] pixels, int offset) {
        int reds = 0, grays = 0, whites = 0;
        for (int x = INSET; x < COLUMN - INSET; x++) {
            int color = pixels[offset + x];
            if (light(color)) whites++;
            else if (red(color)) {
                if (x >= COLUMN * 3 / 5) return false;
                if (x < COLUMN / 3) reds++;
            } else if (x > COLUMN / 2 && gray(color)) grays++;
        }
        return reds >= 3 && grays >= 3 && whites >= COLUMN / 2;
    }

    static List<Band> find(int[] pixels, int height) {
        List<Band> out = new ArrayList<>();
        if (height < WIDTH || height > 3 * WIDTH || pixels.length < WIDTH * height) return out;
        for (int column = 0; column < WIDTH; column += COLUMN) {
            int first = -1, last = -1;
            for (int y = height * 17 / 100; y < height && out.size() < MAX_ROWS; y++) {
                if (y < height * 96 / 100 && priceLine(pixels, y * WIDTH + column)) {
                    if (first < 0) first = y;
                    last = y;
                } else if (first >= 0 && y - last > 3) {
                    if (last - first >= 9 && last - first <= 31) {
                        addCard(pixels, height, column, first, last, out);
                    }
                    first = -1;
                }
            }
        }
        return out;
    }

    private static void addCard(int[] pixels, int height, int column,
                                int first, int last, List<Band> out) {
        int top = first - 5, end = Math.min(height, last + 6);
        int priceEnd = -1, grayColumns = 0, redColumns = 0;
        for (int x = INSET; x < COLUMN - INSET; x++) {
            int redCount = 0, grayCount = 0;
            for (int y = top; y < end; y++) {
                int color = pixels[y * WIDTH + column + x];
                if (red(color)) redCount++;
                if (gray(color)) grayCount++;
            }
            if (redCount >= 2) {
                priceEnd = x + 1;
                redColumns++;
                grayColumns = 0;
            } else if (grayCount >= 2) {
                grayColumns++;
            }
        }
        if (priceEnd < COLUMN / 5 || priceEnd > COLUMN * 3 / 5 ||
                redColumns < 18 || grayColumns < 36) return;

        // Check the line below too. A red promotional line followed
        // by a grey refund label can also look like a price, but has another
        // red price immediately below it.
        int center = (first + last) / 2;
        for (int y = center + 18; y < Math.min(height, center + 42); y++) {
            if (priceLine(pixels, y * WIDTH + column)) return;
        }
        int right = column + COLUMN - INSET;
        int promoTop = Math.max(height * 17 / 100, center - 54);
        int promoBottom = center - 19;
        if (promoBottom - promoTop >= 20) {
            out.add(new Band(column + INSET, promoTop, right, promoBottom, false));
        }
        // Never include the price or the currency sign in the counter crop.
        out.add(new Band(column + priceEnd + 3, center - 15, right,
                Math.min(height, center + 17), true));
    }
}
