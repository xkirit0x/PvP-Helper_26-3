package de.pvphelper;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.function.Consumer;
import java.util.function.DoubleConsumer;
import java.util.function.Supplier;

/** Hauptmenü: Seitenleiste, Suche, Profile und Kacheln. */
public class MenuScreen extends Screen {
    private static final String[] TABS = {"Items", "Inventar", "Kampf", "HUD-Anzeigen", "Partikel", "Grafik", "Design", "Profile", "Anti-Leak"};
    private static final int SIDE = 112, CARD_H = 56, GAP = 5;
    private static int tab;

    private record Slider(String name, float min, float max, Supplier<Float> get, Consumer<Float> set, String unit) {
    }

    private record Card(int tab, String section, String name, String text, Supplier<Boolean> on, Consumer<Boolean> set,
                        String button, Runnable action) {
    }

    // ein anklickbarer Bereich, wird bei jedem Zeichnen neu aufgebaut
    private record Hit(int x, int y, int w, int h, DoubleConsumer click, boolean drag) {
        boolean contains(double mx, double my) {
            return mx >= x && mx < x + w && my >= y && my < y + h;
        }
    }

    private final List<Hit> hits = new ArrayList<>();
    private String query = "", popupTitle;
    private List<Slider> popup;
    private Runnable popupReset;
    private Hit dragging;
    private int scroll, maxScroll;

    private Screen parent;

    public MenuScreen() {
        super(Component.literal("PvP Helper"));
    }

    /** Öffnet den Reiter "Inventar" und kehrt danach zum vorherigen Fenster zurück. */
    static MenuScreen inventory(Screen parent) {
        tab = 1;
        MenuScreen screen = new MenuScreen();
        screen.parent = parent;
        return screen;
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }

    private int pw() {
        return Math.min(580, width - 12);
    }

    private int ph() {
        return Math.min(340, height - 12);
    }

    private int px() {
        return (width - pw()) / 2;
    }

    private int py() {
        return (height - ph()) / 2;
    }

    @Override
    protected void init() {
        EditBox search = new EditBox(font, px() + SIDE + 8, py() + 8, pw() - SIDE - 16 - 4 * 22, 16,
                Component.literal("Suche"));
        search.setValue(query);
        search.setHint(Component.literal("Einstellung suchen..."));
        search.setResponder(text -> {
            query = text;
            scroll = 0;
        });
        addRenderableWidget(search);
    }

    private void go(Screen screen) {
        minecraft.gui.setScreen(screen);
    }

    private void sliders(String title, Runnable reset, Slider... list) {
        popupTitle = title;
        popupReset = reset;
        popup = List.of(list);
    }

    private List<Card> cards() {
        Config c = Config.INSTANCE;
        List<Card> l = new ArrayList<>();
        l.add(new Card(0, "Sperren", "Item-Lock", "Gesperrte Items nicht droppen", () -> c.lockEnabled, v -> c.lockEnabled = v,
                "Items", () -> go(new ItemScreen(this, false))));
        l.add(new Card(0, "Am Boden", "Item-Größen", "Größe liegender Items", null, null,
                "Öffnen", () -> go(new ItemScreen(this, true))));

        l.add(new Card(1, "Suche", "Zusammenfassung", "Leiste bei /invsee", () -> c.summary, v -> c.summary = v,
                "Items", () -> go(ItemScreen.search(this))));
        l.add(new Card(1, "Suche", "Umrahmung", "Treffer farbig markieren", () -> c.highlight, v -> c.highlight = v,
                "Items", () -> go(ItemScreen.search(this))));
        l.add(new Card(1, "Suche", "Rahmenfarbe", "Farbe der Umrahmung", null, null,
                "Farbe", () -> sliders("Rahmenfarbe", () -> {
                    c.highlightRed = 139f;
                    c.highlightGreen = 92f;
                    c.highlightBlue = 246f;
                },
                new Slider("Rot", 0f, 255f, () -> c.highlightRed, v -> c.highlightRed = v, ""),
                new Slider("Grün", 0f, 255f, () -> c.highlightGreen, v -> c.highlightGreen = v, ""),
                new Slider("Blau", 0f, 255f, () -> c.highlightBlue, v -> c.highlightBlue = v, ""))));
        l.add(new Card(1, "Kit", "Kit-Check", "Zeigt, was dir fehlt", () -> c.kitCheck, v -> c.kitCheck = v, null, null));
        l.add(new Card(1, "Kit", "Kit speichern", c.kit.isEmpty() ? "Noch kein Kit" : "Kit ist gespeichert", null, null,
                "Speichern", Extras::saveKit));

        l.add(new Card(2, "Totem", "Totem-Counter", "Zählt Totem-Pops", () -> c.totemCounter, v -> c.totemCounter = v,
                "Reset", PvpHelper.POPS::clear));
        l.add(new Card(2, "Totem", "Pop-Animation", "Animation auf dem Bildschirm", () -> c.totemPop, v -> c.totemPop = v,
                "Größe", () -> sliders("Totem-Animation", null,
                new Slider("Größe", 0.25f, 2f, () -> c.popSize, v -> c.popSize = v, "%"))));
        l.add(new Card(2, "Schild", "Schild-Größe", "Schild in deiner Hand", null, null,
                "Größe", () -> sliders("Schild", null,
                new Slider("Größe", 0.25f, 2f, () -> c.shieldSize, v -> c.shieldSize = v, "%"))));

        l.add(new Card(3, "Anzeigen", "Item-Counter", "Anzahl gewählter Items", () -> c.itemCounter, v -> c.itemCounter = v,
                "Items", () -> go(new ItemScreen(this, false, true))));
        l.add(new Card(3, "Anzeigen", "Effekt-Timer", "Restzeit deiner Effekte", () -> c.effectTimer, v -> c.effectTimer = v,
                "Position", () -> go(new HudEditScreen(this, HudEditScreen.Part.TIMER))));
        l.add(new Card(3, "Anzeigen", "Elytra", "Symbol am Crosshair", () -> c.elytra, v -> c.elytra = v,
                "Position", () -> go(new HudEditScreen(this, HudEditScreen.Part.ELYTRA))));

        l.add(new Card(4, "Totem", "Totem-Partikel", "Partikel beim Pop", () -> !c.hideTotem, v -> c.hideTotem = !v, null, null));
        l.add(new Card(4, "Mace", "Mace-Partikel", "Staub und Wind Burst", () -> !c.hideMace, v -> c.hideMace = !v, null, null));
        l.add(new Card(4, "Raketen", "Raketen-Partikel", "Feuerwerk", () -> !c.hideRocket, v -> c.hideRocket = !v, null, null));
        l.add(new Card(4, "Effekte", "Eigene Effekte", "Partikel an dir", () -> !c.hideOwnEffects, v -> c.hideOwnEffects = !v, null, null));
        l.add(new Card(4, "Effekte", "Effekte anderer", "Partikel an anderen", () -> !c.hideOtherEffects, v -> c.hideOtherEffects = !v, null, null));

        l.add(new Card(5, "Farben", "Farbfilter", "Farben der Spielwelt", () -> c.colors, v -> c.colors = v,
                "Regler", () -> sliders("Farbfilter", () -> {
                    c.saturation = c.contrast = c.brightness = 1f;
                    c.hue = 0f;
                },
                new Slider("Sättigung", 0f, 2f, () -> c.saturation, v -> c.saturation = v, "%"),
                new Slider("Kontrast", 0.5f, 1.5f, () -> c.contrast, v -> c.contrast = v, "%"),
                new Slider("Helligkeit", 0.5f, 1.5f, () -> c.brightness, v -> c.brightness = v, "%"),
                new Slider("Farbton", -180f, 180f, () -> c.hue, v -> c.hue = v, "°"))));
        l.add(new Card(5, "Packs", "Texture Packs", "Texturen einzeln wählen", null, null,
                "Öffnen", () -> go(new PackScreen(this))));

        boolean all = c.hideCoords && c.hideChatCoords && c.noRotation && c.noOffset && c.hideOres;
        l.add(new Card(8, "Alles auf einmal", "Anti-Leak", "Schaltet alles darunter an oder aus", () -> all, v -> {
            boolean packChanges = c.hideOres != v;
            c.hideCoords = c.hideChatCoords = c.noRotation = c.noOffset = c.hideOres = v;
            minecraft.options.reducedDebugInfo().set(v);
            // lädt die Ressourcen neu, dadurch werden auch die Blöcke neu gezeichnet
            if (packChanges) PackMixer.antiLeak(minecraft, v);
        }, null, null));
        l.add(new Card(8, "Erze und Bedrock", "Erze tarnen", "Erze und Bedrock sehen aus wie Gestein",
                () -> c.hideOres, v -> {
                    c.hideOres = v;
                    PackMixer.antiLeak(minecraft, v);
                }, null, null));
        l.add(new Card(8, "Koordinaten", "F3 verbergen", "Keine Koordinaten im F3-Menü", () -> c.hideCoords, v -> {
            c.hideCoords = v;
            minecraft.options.reducedDebugInfo().set(v);
        }, null, null));
        l.add(new Card(8, "Koordinaten", "Chat filtern", "Nachrichten mit Koordinaten ausblenden",
                () -> c.hideChatCoords, v -> c.hideChatCoords = v, null, null));
        l.add(new Card(8, "Blöcke (danach F3+A)", "Keine Rotation", "Blöcke sehen alle gleich gedreht aus",
                () -> c.noRotation, v -> c.noRotation = v, null, null));
        l.add(new Card(8, "Blöcke (danach F3+A)", "Kein Versatz", "Gras und Blumen stehen mittig",
                () -> c.noOffset, v -> c.noOffset = v, null, null));

        for (int i = 0; i < Theme.NAMES.length; i++) {
            int n = i;
            l.add(new Card(6, "Menüfarbe", Theme.NAMES[i], "", null, null,
                    c.theme == i ? "Aktiv" : "Wählen", () -> c.theme = n));
        }
        for (int i = 1; i <= 4; i++) {
            int n = i;
            l.add(new Card(7, "Profile", "Profil " + i, "Eigene Einstellungen und Kit", null, null,
                    c.profile == i ? "Aktiv" : "Wählen", () -> Extras.switchProfile(n)));
        }
        return l;
    }

    // abgerundetes Rechteck aus Streifen
    static void round(GuiGraphicsExtractor g, int x, int y, int w, int h, int r, int color) {
        r = Math.min(r, Math.min(w, h) / 2);
        for (int i = 0; i < r; i++) {
            double d = r - i - 0.5;
            int inset = r - (int) Math.round(Math.sqrt(r * r - d * d));
            g.fill(x + inset, y + i, x + w - inset, y + i + 1, color);
            g.fill(x + inset, y + h - i - 1, x + w - inset, y + h - i, color);
        }
        g.fill(x, y + r, x + w, y + h - r, color);
    }

    private int alpha() {
        return (int) (255 * (1 - Config.INSTANCE.transparency));
    }

    private void icon(GuiGraphicsExtractor g, Item item, int x, int y) {
        g.item(new ItemStack(item), x, y);
    }

    private void slider(GuiGraphicsExtractor g, Slider s, int x, int y, int w) {
        float value = s.get().get();
        int shown = Math.round(s.unit().equals("%") ? value * 100 : value);
        g.text(font, s.name(), x, y, 0xFFFFFFFF);
        String label = shown + s.unit();
        g.text(font, label, x + w - font.width(label), y, 0xFFCCCCCC);
        float part = (value - s.min()) / (s.max() - s.min());
        round(g, x, y + 13, w, 4, 2, 0xFF45454D);
        round(g, x, y + 13, Math.max(4, (int) (w * part)), 4, 2, Theme.accent());
        round(g, x + (int) ((w - 8) * part), y + 11, 8, 8, 4, 0xFFFFFFFF);
        hits.add(new Hit(x - 4, y + 8, w + 8, 14, mx -> {
            double p = Math.clamp((mx - x) / w, 0, 1);
            s.set().accept(Math.round((s.min() + (s.max() - s.min()) * (float) p) * 100) / 100f);
        }, true));
    }

    private void button(GuiGraphicsExtractor g, String text, int x, int y, int w, int color, Runnable action) {
        round(g, x, y, w, 14, 5, color);
        g.centeredText(font, text, x + w / 2, y + 3, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, 14, mx -> action.run(), false));
    }

    private void card(GuiGraphicsExtractor g, Card card, int x, int y, int w) {
        round(g, x, y, w, CARD_H, 7, Theme.shade(0.3f, alpha()));
        int tx = x + 6;
        if (card.tab() == 6) {
            round(g, tx, y + 6, 10, 10, 3, Theme.color(java.util.Arrays.asList(Theme.NAMES).indexOf(card.name())));
            tx += 14;
        }
        g.text(font, font.plainSubstrByWidth(card.name(), x + w - tx - 4), tx, y + 7, 0xFFFFFFFF);
        // Beschreibung auf höchstens zwei Zeilen
        String text = card.text(), first = font.plainSubstrByWidth(text, w - 12);
        if (first.length() < text.length() && first.lastIndexOf(' ') > 0) first = first.substring(0, first.lastIndexOf(' '));
        g.text(font, first, x + 6, y + 18, 0xFFB9B3D1);
        g.text(font, font.plainSubstrByWidth(text.substring(first.length()).trim(), w - 12), x + 6, y + 27, 0xFFB9B3D1);

        if (card.on() != null) {
            boolean on = card.on().get();
            button(g, on ? "AN" : "AUS", x + 6, y + CARD_H - 18, 30, on ? Theme.accent() : 0xFF55506A,
                    () -> card.set().accept(!on));
        }
        if (card.button() != null) {
            int bw = font.width(card.button()) + 12;
            button(g, card.button(), x + w - bw - 6, y + CARD_H - 18, bw,
                    card.button().equals("Aktiv") ? Theme.accent() : 0xFF3D3459, card.action());
        }
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        // kein Weichzeichnen, damit die Transparenz sichtbar ist
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        hits.clear();
        int x = px(), y = py(), w = pw(), h = ph();
        round(g, x - 1, y - 1, w + 2, h + 2, 11, Theme.accent() & 0x00FFFFFF | 0x90000000);
        round(g, x, y, w, h, 10, Theme.shade(0.1f, alpha()));
        round(g, x + 3, y + 3, SIDE - 3, h - 6, 8, Theme.shade(0.28f, alpha()));

        g.text(font, "PvP Helper", x + 12, y + 11, Theme.accent());
        Item[] icons = {Items.TRIPWIRE_HOOK, Items.CHEST, Items.DIAMOND_SWORD, Items.COMPASS,
                Items.BLAZE_POWDER, Items.PAINTING, Items.BRUSH, Items.PLAYER_HEAD, Items.SPYGLASS};
        int step = Math.min(24, (h - 54) / TABS.length);
        for (int i = 0; i < TABS.length; i++) {
            int ty = y + 26 + i * step, n = i;
            if (i == tab && query.isEmpty()) round(g, x + 7, ty, SIDE - 11, step - 1, 6, Theme.shade(0.6f, 255));
            icon(g, icons[i], x + 10, ty + (step - 17) / 2);
            g.text(font, TABS[i], x + 30, ty + (step - 9) / 2, 0xFFFFFFFF);
            hits.add(new Hit(x + 7, ty, SIDE - 11, step - 1, mx -> {
                tab = n;
                scroll = 0;
                query = "";
                rebuildWidgets();
            }, false));
        }
        button(g, "HUD bearbeiten", x + 8, y + h - 22, SIDE - 13, Theme.accent(),
                () -> go(new HudEditScreen(this, HudEditScreen.Part.ALL)));

        // Profile oben rechts
        for (int i = 1; i <= 4; i++) {
            int n = i;
            button(g, "P" + i, x + w - 8 - (5 - i) * 22 + 2, y + 9, 20,
                    Config.INSTANCE.profile == i ? Theme.accent() : 0xFF3D3459, () -> Extras.switchProfile(n));
        }

        int cx = x + SIDE + 8, cw = w - SIDE - 16, top = y + 30, bottom = y + h - 6;
        if (popup != null) {
            hits.clear();
            g.text(font, popupTitle, cx + 4, top + 4, Theme.accent());
            // Vorschau der gewählten Rahmenfarbe
            if (popupTitle.equals("Rahmenfarbe")) {
                Config c = Config.INSTANCE;
                round(g, cx + cw - 24, top + 2, 16, 12, 3, 0xFF000000
                        | (int) c.highlightRed << 16 | (int) c.highlightGreen << 8 | (int) c.highlightBlue);
            }
            int sy = top + 22;
            for (Slider s : popup) {
                slider(g, s, cx + 8, sy, cw - 16);
                sy += 30;
            }
            // fertige Farben zum Anklicken
            if (popupTitle.equals("Rahmenfarbe")) {
                Config c = Config.INSTANCE;
                int[] colors = {0x8B5CF6, 0x3B82F6, 0x14B8A6, 0x22C55E, 0xFACC15, 0xF97316, 0xEF4444, 0xEC4899,
                        0xFFFFFF, 0x9CA3AF, 0x000000};
                int size = Math.min(16, (cw - 16) / colors.length - 3);
                int current = (int) c.highlightRed << 16 | (int) c.highlightGreen << 8 | (int) c.highlightBlue;
                for (int i = 0; i < colors.length; i++) {
                    int color = colors[i], sx = cx + 8 + i * (size + 3), row = sy;
                    if (color == current) round(g, sx - 1, row - 1, size + 2, size + 2, 4, 0xFFFFFFFF);
                    round(g, sx, row, size, size, 3, 0xFF000000 | color);
                    hits.add(new Hit(sx, row, size, size, mx -> {
                        c.highlightRed = color >> 16 & 255;
                        c.highlightGreen = color >> 8 & 255;
                        c.highlightBlue = color & 255;
                    }, false));
                }
                sy += size + 8;
            }
            if (popupReset != null) button(g, "Zurücksetzen", cx + 8, sy, 90, 0xFF3D3459, popupReset);
            button(g, "Fertig", cx + cw - 68, sy, 60, Theme.accent(), () -> popup = null);
        } else {
            String q = query.toLowerCase(Locale.ROOT).trim();
            int columns = Math.max(2, cw / 135), cardW = (cw - (columns - 1) * GAP) / columns;
            int cy = top - scroll, column = 0;
            String section = null;
            int fixed = hits.size();
            g.enableScissor(cx, top, cx + cw, bottom);
            for (Card card : cards()) {
                if (q.isEmpty() ? card.tab() != tab
                        : !(card.name() + " " + card.text() + " " + card.section()).toLowerCase(Locale.ROOT).contains(q)) continue;
                String name = q.isEmpty() ? card.section() : TABS[card.tab()] + " - " + card.section();
                if (!name.equals(section)) {
                    if (column > 0) cy += CARD_H + GAP;
                    column = 0;
                    section = name;
                    g.text(font, name.toUpperCase(Locale.ROOT), cx + 2, cy + 3, Theme.accent());
                    g.fill(cx, cy + 14, cx + cw, cy + 15, Theme.shade(0.6f, 255));
                    cy += 19;
                }
                card(g, card, cx + column * (cardW + GAP), cy, cardW);
                if (++column == columns) {
                    column = 0;
                    cy += CARD_H + GAP;
                }
            }
            if (column > 0) cy += CARD_H + GAP;
            if (q.isEmpty() && tab == 6) {
                Config c = Config.INSTANCE;
                g.text(font, "TRANSPARENZ", cx + 2, cy + 3, Theme.accent());
                g.fill(cx, cy + 14, cx + cw, cy + 15, Theme.shade(0.6f, 255));
                round(g, cx, cy + 19, cw, 30, 7, Theme.shade(0.3f, alpha()));
                slider(g, new Slider("Durchsichtigkeit", 0f, 0.5f, () -> c.transparency, v -> c.transparency = v, "%"),
                        cx + 8, cy + 23, cw - 16);
                cy += 52;
            }
            g.disableScissor();
            maxScroll = Math.max(0, cy + scroll - bottom);
            // weggescrollte Kacheln dürfen nicht anklickbar sein
            for (int i = hits.size() - 1; i >= fixed; i--) {
                Hit hit = hits.get(i);
                if (hit.y() + hit.h() / 2 < top || hit.y() + hit.h() / 2 >= bottom) hits.remove(i);
            }
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Hit hit : List.copyOf(hits)) {
            if (hit.contains(event.x(), event.y())) {
                dragging = hit.drag() ? hit : null;
                hit.click().accept(event.x());
                return true;
            }
        }
        dragging = null;
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (dragging == null) return super.mouseDragged(event, dx, dy);
        dragging.click().accept(event.x());
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        scroll = Math.clamp(scroll - (int) (dy * 20), 0, maxScroll);
        return true;
    }

    @Override
    public void removed() {
        Config.save();
    }
}
