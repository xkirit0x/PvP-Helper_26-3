package de.pvphelper;

import net.minecraft.client.gui.GuiGraphicsExtractor;

/** Wählbare Menüfarben. */
public final class Theme {
    public static final String[] NAMES = {"Lila", "Blau", "Türkis", "Grün", "Rot", "Pink", "Orange", "Grau", "Schwarz"};
    private static final int[] COLORS = {0x8B5CF6, 0x3B82F6, 0x14B8A6, 0x22C55E, 0xEF4444, 0xEC4899, 0xF97316,
            0x9CA3AF, 0x374151};

    public static int color(int index) {
        return 0xFF000000 | COLORS[Math.floorMod(index, COLORS.length)];
    }

    public static int accent() {
        return color(Config.INSTANCE.theme);
    }

    /** Dunkle Fläche mit etwas Akzentfarbe. */
    public static int shade(float strength, int alpha) {
        int c = accent();
        int r = (int) (16 + ((c >> 16 & 255) - 16) * strength);
        int g = (int) (16 + ((c >> 8 & 255) - 16) * strength);
        int b = (int) (20 + ((c & 255) - 20) * strength);
        return alpha << 24 | r << 16 | g << 8 | b;
    }

    public static void tint(GuiGraphicsExtractor g, int width, int height) {
        g.fill(0, 0, width, height, shade(0.25f, 0xB0));
    }
}
