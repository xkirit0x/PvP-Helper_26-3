package de.pvphelper;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;

/** Ziehen bewegt nur das angeklickte Element, das Mausrad ändert die Größe. */
public class HudEditScreen extends Screen {
    public enum Part { ELYTRA, COUNTER, TIMER, ALL }

    private record Box(int x, int y, int w, int h) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final Screen parent;
    private final Part only;
    private Part dragged;
    private double grabX, grabY;

    public HudEditScreen(Screen parent, Part part) {
        super(Component.literal("HUD verschieben"));
        this.parent = parent;
        this.only = part;
    }

    private boolean shown(Part part) {
        return only == Part.ALL || only == part;
    }

    // Ankerpunkt, an dem die Position des Elements gespeichert wird
    private double[] anchor(Part part) {
        Config c = Config.INSTANCE;
        return switch (part) {
            case ELYTRA -> new double[]{width / 2.0 + c.elytraX, height / 2.0 + c.elytraY};
            case COUNTER -> new double[]{c.counterX, c.counterY};
            default -> new double[]{width - c.timerRight, c.timerTop};
        };
    }

    private Box box(Part part) {
        Config c = Config.INSTANCE;
        double[] a = anchor(part);
        int x = (int) a[0], y = (int) a[1];
        if (part == Part.ELYTRA) {
            int half = 7 + Math.max(0, c.elytraStep - 2) * 4;
            return new Box(x - half, y - half, half * 2, half * 2);
        }
        if (part == Part.COUNTER) {
            int rows = Math.max(1, c.counted.size());
            return new Box(x, y, (int) (45 * c.counterSize), (int) (rows * 18 * c.counterSize));
        }
        int good = 0, bad = 0;
        if (minecraft.player != null) {
            for (var effect : minecraft.player.getActiveEffects()) {
                if (!effect.showIcon()) continue;
                if (effect.getEffect().value().isBeneficial()) good++;
                else bad++;
            }
        }
        int w = (int) (25 * Math.max(2, Math.max(good, bad)) * c.timerSize);
        int h = (int) ((bad > 0 ? 66 : 33) * c.timerSize);
        return new Box(x - w, y, w, h);
    }

    private Part partAt(double x, double y) {
        for (Part part : new Part[]{Part.ELYTRA, Part.COUNTER, Part.TIMER}) {
            if (shown(part) && box(part).contains(x, y)) return part;
        }
        return null;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        dragged = partAt(event.x(), event.y());
        if (dragged == null) return super.mouseClicked(event, doubleClick);
        double[] a = anchor(dragged);
        grabX = event.x() - a[0];
        grabY = event.y() - a[1];
        return true;
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragged == null) return super.mouseDragged(event, dx, dy);
        Config c = Config.INSTANCE;
        int x = (int) Math.round(Math.clamp(event.x() - grabX, 0, width));
        int y = (int) Math.round(Math.clamp(event.y() - grabY, 0, height));
        switch (dragged) {
            case ELYTRA -> {
                c.elytraX = x - width / 2;
                c.elytraY = y - height / 2;
            }
            case COUNTER -> {
                c.counterX = x;
                c.counterY = y;
            }
            default -> {
                c.timerRight = width - x;
                c.timerTop = y;
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        Part part = partAt(x, y);
        int step = (int) Math.signum(dy);
        if (part == null || step == 0) return false;
        Config c = Config.INSTANCE;
        switch (part) {
            case ELYTRA -> c.elytraStep = Math.clamp(c.elytraStep + step, 0, 4);
            case COUNTER -> c.counterSize = Math.clamp(c.counterSize + step * 0.25f, 0.5f, 4f);
            default -> c.timerSize = Math.clamp(c.timerSize + step * 0.25f, 0.5f, 4f);
        }
        return true;
    }

    // kein Weichzeichnen, damit man das Spiel dahinter sieht
    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        super.extractRenderState(g, mouseX, mouseY, delta);
        g.centeredText(font, "Ziehen: verschieben   Mausrad: Größe   ESC: fertig", width / 2, 12, 0xFFFFFFFF);
        if (shown(Part.ELYTRA)) {
            g.blitSprite(RenderPipelines.GUI_TEXTURED, Identifier.withDefaultNamespace("hud/crosshair"),
                    (width - 15) / 2, (height - 15) / 2, 15, 15);
            PvpHelper.drawElytra(g, width, height);
        }
        if (minecraft.player != null) {
            if (shown(Part.COUNTER)) PvpHelper.drawCounter(g);
            if (shown(Part.TIMER)) PvpHelper.drawTimers(g);
        }
        Part hovered = dragged != null ? dragged : partAt(mouseX, mouseY);
        for (Part part : new Part[]{Part.ELYTRA, Part.COUNTER, Part.TIMER}) {
            if (!shown(part)) continue;
            Box b = box(part);
            int color = part == hovered ? Theme.accent() : 0x60FFFFFF;
            g.fill(b.x(), b.y() - 1, b.x() + b.w(), b.y(), color);
            g.fill(b.x(), b.y() + b.h(), b.x() + b.w(), b.y() + b.h() + 1, color);
            g.fill(b.x() - 1, b.y(), b.x(), b.y() + b.h(), color);
            g.fill(b.x() + b.w(), b.y(), b.x() + b.w() + 1, b.y() + b.h(), color);
        }
    }

    @Override
    public void onClose() {
        Config.save();
        minecraft.gui.setScreen(parent);
    }
}
