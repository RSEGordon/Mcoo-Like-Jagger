package dev.mcoo.aerobatics.ui;

import com.mojang.blaze3d.platform.Window;

/** Design units, before the HiOre CONTAIN transform. All five panels fit even at 16:10. */
record VisionLayout(int width, int height, int scale) {
    static final int RAIL = 160, MAIN = 358, AUX = 272, BAR = 42;
    static final int SIDE_H = 444, AUX_H = 342;
    private static final int MIN_W = 1000, MIN_H = 500;

    static VisionLayout fit(Window window) {
        int scale = Math.max(2, Math.round(window.getHeight() / 480f));
        float w = Math.round(window.getGuiScaledWidth() * window.getGuiScale() / (float)scale) - 8;
        float h = Math.round(window.getGuiScaledHeight() * window.getGuiScale() / (float)scale) - 8;
        float fit = Math.clamp(Math.min(w / MIN_W, h / MIN_H), .1f, 1f);
        return new VisionLayout(Math.clamp((int)(w / fit), MIN_W, 1120),
                Math.clamp((int)(h / fit), MIN_H, 606), scale);
    }

    int edge() { return Math.min(35, 22 + (width - MIN_W) / 8); }
    int sideY() { return (height - SIDE_H) / 2; }
    int mainX() { return width - edge() - MAIN; }
    int centerX() { return (edge() + RAIL + mainX()) / 2; }
    int barWidth() { return Math.min(416, mainX() - edge() - RAIL - 68); }
}
