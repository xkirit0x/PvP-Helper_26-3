package de.pvphelper;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** Item-Auswahl: oben suchen, in der Mitte hinzufügen, unten die ausgewählten. */
public class ItemScreen extends Screen {
    private enum Mode { LOCK, SIZE, COUNT, SEARCH }

    private static final int ROW = 22;
    // Items, die man im Survival nicht bekommen kann
    private static final Set<String> NOT_SURVIVAL = Set.of("air", "bedrock", "barrier", "light",
            "command_block", "chain_command_block", "repeating_command_block", "command_block_minecart",
            "structure_block", "structure_void", "jigsaw", "debug_stick", "knowledge_book", "spawner",
            "trial_spawner", "vault", "end_portal_frame", "reinforced_deepslate", "budding_amethyst",
            "petrified_oak_slab", "player_head", "frogspawn", "farmland", "dirt_path", "chorus_plant",
            "suspicious_sand", "suspicious_gravel", "test_block", "test_instance_block");

    private record Hit(int x, int y, int w, int h, Runnable action) {
    }

    private final Screen parent;
    private Mode mode;
    private final List<Hit> hits = new ArrayList<>();
    private final List<Item> results = new ArrayList<>();
    private String query = "";
    private int scroll, chipScroll;

    public ItemScreen(Screen parent, boolean sizeMode) {
        this(parent, sizeMode, false);
    }

    public ItemScreen(Screen parent, boolean sizeMode, boolean countMode) {
        super(Component.literal("Item-Auswahl"));
        this.parent = parent;
        this.mode = sizeMode ? Mode.SIZE : countMode ? Mode.COUNT : Mode.LOCK;
    }

    public static ItemScreen search(Screen parent) {
        ItemScreen screen = new ItemScreen(parent, false);
        screen.mode = Mode.SEARCH;
        return screen;
    }

    private int pw() {
        return Math.min(460, width - 12);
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

    // Höhe des unteren Bereichs mit den ausgewählten Items
    private int bottomHeight() {
        return Math.min(96, ph() / 3);
    }

    private int listTop() {
        return py() + 48;
    }

    private int listRows() {
        return Math.max(1, (ph() - 48 - bottomHeight() - 4) / ROW);
    }

    @Override
    protected void init() {
        EditBox box = new EditBox(font, px() + 10, py() + 26, pw() - 20, 18, Component.literal("Suche"));
        box.setValue(query);
        box.setHint(Component.literal("Item suchen..."));
        box.setResponder(text -> {
            query = text;
            scroll = 0;
            filter();
        });
        addRenderableWidget(box);
        setInitialFocus(box);
        filter();
    }

    private static String id(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).toString();
    }

    private static String name(Item item) {
        return new ItemStack(item).getHoverName().getString();
    }

    private void filter() {
        results.clear();
        String q = query.toLowerCase(Locale.ROOT).trim();
        for (Item item : BuiltInRegistries.ITEM) {
            String path = BuiltInRegistries.ITEM.getKey(item).getPath();
            if (item == Items.AIR || NOT_SURVIVAL.contains(path) || path.endsWith("_spawn_egg")
                    || path.startsWith("infested_")) continue;
            if (path.contains(q) || name(item).toLowerCase(Locale.ROOT).contains(q)) results.add(item);
        }
    }

    private Set<String> chosen() {
        Config c = Config.INSTANCE;
        return switch (mode) {
            case LOCK -> c.locked;
            case SIZE -> c.scales.keySet();
            case COUNT -> c.counted;
            case SEARCH -> c.searched;
        };
    }

    private void toggle(Item item) {
        String id = id(item);
        if (chosen().remove(id)) return;
        if (mode == Mode.SIZE) Config.INSTANCE.scales.put(id, 1f);
        else chosen().add(id);
    }

    private void resize(String id, float step) {
        Config.INSTANCE.scales.put(id, Math.clamp(Config.INSTANCE.scales.getOrDefault(id, 1f) + step, 0.25f, 4f));
    }

    private void button(GuiGraphicsExtractor g, String text, int x, int y, int w, int color, Runnable action) {
        MenuScreen.round(g, x, y, w, 14, 5, color);
        g.centeredText(font, text, x + w / 2, y + 3, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, 14, action));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        hits.clear();
        Config c = Config.INSTANCE;
        int x = px(), y = py(), w = pw(), h = ph(), alpha = (int) (255 * (1 - c.transparency));
        MenuScreen.round(g, x - 1, y - 1, w + 2, h + 2, 11, Theme.accent() & 0x00FFFFFF | 0x90000000);
        MenuScreen.round(g, x, y, w, h, 10, Theme.shade(0.1f, alpha));

        String title = switch (mode) {
            case LOCK -> "Items sperren";
            case SIZE -> "Item-Größen am Boden";
            case COUNT -> "Items zählen";
            case SEARCH -> "Inventar-Suche";
        };
        g.text(font, title, x + 12, y + 10, Theme.accent());
        button(g, "Fertig", x + w - 58, y + 7, 48, Theme.accent(), this::onClose);
        if (mode == Mode.LOCK) {
            button(g, "Lock: " + (c.lockEnabled ? "AN" : "AUS"), x + w - 128, y + 7, 64, 0xFF3D3459,
                    () -> c.lockEnabled = !c.lockEnabled);
        } else if (mode == Mode.COUNT) {
            button(g, "Position", x + w - 128, y + 7, 64, 0xFF3D3459,
                    () -> minecraft.gui.setScreen(new HudEditScreen(this, HudEditScreen.Part.COUNTER)));
        }

        // Suchergebnisse in zwei Spalten
        int colW = (w - 24) / 2;
        for (int i = 0; i < listRows() * 2 && scroll * 2 + i < results.size(); i++) {
            Item item = results.get(scroll * 2 + i);
            int rx = x + 10 + i % 2 * (colW + 4), ry = listTop() + i / 2 * ROW;
            boolean on = chosen().contains(id(item));
            boolean hover = mouseX >= rx && mouseX < rx + colW && mouseY >= ry && mouseY < ry + ROW - 2;
            if (on) MenuScreen.round(g, rx - 1, ry - 1, colW + 2, ROW, 7, Theme.accent());
            MenuScreen.round(g, rx, ry, colW, ROW - 2, 6, Theme.shade(hover ? 0.5f : 0.3f, 255));
            g.item(new ItemStack(item), rx + 4, ry + 2);
            g.text(font, font.plainSubstrByWidth(name(item), colW - 42), rx + 24, ry + 6, 0xFFFFFFFF);
            g.text(font, on ? "✔" : "+", rx + colW - 12, ry + 6, on ? 0xFF55FF55 : 0xFFB9B3D1);
            hits.add(new Hit(rx, ry, colW, ROW - 2, () -> toggle(item)));
        }
        if (results.isEmpty()) g.text(font, "Nichts gefunden", x + 12, listTop() + 6, 0xFFB9B3D1);

        // Ausgewählte Items
        int by = y + h - bottomHeight();
        List<Item> picked = new ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (chosen().contains(id(item))) picked.add(item);
        }
        g.fill(x + 10, by, x + w - 10, by + 1, Theme.shade(0.6f, 255));
        g.text(font, "AUSGEWÄHLT (" + picked.size() + ")", x + 12, by + 6, Theme.accent());
        if (!picked.isEmpty()) button(g, "Alle entfernen", x + w - 98, by + 3, 88, 0xFF3D3459, () -> chosen().clear());

        int columns = Math.max(1, (w - 20) / (mode == Mode.SIZE ? 140 : 110));
        int chipW = (w - 20 - (columns - 1) * 4) / columns;
        int rows = Math.max(1, (bottomHeight() - 22) / ROW);
        chipScroll = Math.clamp(chipScroll, 0, Math.max(0, (picked.size() + columns - 1) / columns - rows));
        for (int i = 0; i < rows * columns && chipScroll * columns + i < picked.size(); i++) {
            Item item = picked.get(chipScroll * columns + i);
            String id = id(item);
            int cx = x + 10 + i % columns * (chipW + 4), cy = by + 20 + i / columns * ROW;
            MenuScreen.round(g, cx, cy, chipW, ROW - 2, 6, Theme.shade(0.6f, 255));
            g.item(new ItemStack(item), cx + 3, cy + 2);
            g.text(font, "×", cx + chipW - 10, cy + 6, 0xFFFF7777);
            if (mode == Mode.SIZE) {
                g.centeredText(font, c.scales.getOrDefault(id, 1f) + "x", cx + 62, cy + 6, 0xFFFFFFFF);
                button(g, "-", cx + 22, cy + 3, 16, 0xFF3D3459, () -> resize(id, -0.25f));
                button(g, "+", cx + 86, cy + 3, 16, 0xFF3D3459, () -> resize(id, 0.25f));
                hits.add(new Hit(cx + chipW - 16, cy, 16, ROW - 2, () -> toggle(item)));
            } else {
                g.text(font, font.plainSubstrByWidth(name(item), chipW - 34), cx + 22, cy + 6, 0xFFFFFFFF);
                hits.add(new Hit(cx, cy, chipW, ROW - 2, () -> toggle(item)));
            }
        }
        super.extractRenderState(g, mouseX, mouseY, delta);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        for (Hit hit : List.copyOf(hits)) {
            if (event.x() >= hit.x() && event.x() < hit.x() + hit.w()
                    && event.y() >= hit.y() && event.y() < hit.y() + hit.h()) {
                hit.action().run();
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        int step = (int) Math.signum(dy);
        if (y >= py() + ph() - bottomHeight()) chipScroll -= step;
        else scroll = Math.clamp(scroll - step, 0, Math.max(0, (results.size() + 1) / 2 - listRows()));
        return true;
    }

    @Override
    public void removed() {
        Config.save();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
