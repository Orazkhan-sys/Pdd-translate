package com.example.pddtranslator;

import java.util.ArrayList;
import java.util.List;

/**
 * Locates short captions on a two-column, light results grid. The small preview
 * has a fixed width to keep pixel work bounded regardless of display density.
 * There is no text inference here. ML Kit reads the two strips separately.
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

    private static boolean green(int color) {
        int r = color >> 16 & 255, g = color >> 8 & 255, b = color & 255;
        return g > 105 && g - r > 35 && g - b > 30;
    }

    // The filled price, clock and pay-later icons are much denser than
    // character strokes. Mask only their ink on the temporary OCR sheet.
    static int iconCenter(int[] pixels, Band band) {
        if (band.sales) return -1;
        int first = -1, last = -1, dense = 0, ink = 0;
        for (int x = band.left; x < band.right; x++) {
            int count = 0;
            for (int y = band.top; y < band.bottom; y++) {
                int color = pixels[y * WIDTH + x];
                if (red(color) || green(color)) count++;
            }
            if (count >= 8) {
                if (first < 0) first = x;
                last = x;
                dense++;
                ink += count;
            } else if (first >= 0 && x - last > 1) {
                int width = last - first + 1;
                // Require a compact, filled run with room for text to its right.
                if (dense >= 12 && width <= 21 && ink >= 11 * dense &&
                        last + 28 < band.right) {
                    return (first + last + 1) / 2;
                }
                first = -1;
                dense = ink = 0;
            }
        }
        return -1;
    }

    static final class TopButton {
        final int x, y;
        TopButton(int x, int y) { this.x = x; this.y = y; }
    }

    // The floating "顶部" button can hide the decimal point and 万 while
    // leaving a plausible-looking, but wrong, integer. Locate its actual
    // dark chevron on white instead of blacklisting the last row.
    static TopButton topButton(int[] pixels, int height) {
        for (int y = height * 3 / 4; y < height - 36; y++) {
            for (int x = WIDTH - 92; x <= WIDTH - 29; x++) {
                int tip = y * WIDTH + x;
                if (!dark(pixels[tip]) || !light(pixels[tip - 3 * WIDTH])) continue;
                int hits = 0;
                for (int d = 2; d <= 11; d++) {
                    int mid = tip + d * WIDTH;
                    if (light(pixels[mid]) && darkNear(pixels, mid - d) &&
                            darkNear(pixels, mid + d)) hits++;
                }
                if (hits < 8) continue;
                int white = 0;
                for (int d = -18; d <= 18; d++) {
                    if (light(pixels[tip + 15 * WIDTH + d])) white++;
                }
                if (white >= 33) return new TopButton(x, y + 17);
            }
        }
        return null;
    }

    private static boolean dark(int color) {
        return (color >> 16 & 255) < 180 && (color >> 8 & 255) < 180 && (color & 255) < 180;
    }

    private static boolean darkNear(int[] pixels, int i) {
        return dark(pixels[i]) || dark(pixels[i - 1]) || dark(pixels[i + 1]);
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
