package de.pvphelper;

import com.mojang.blaze3d.platform.NativeImage;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

/** Texturen für PvP-Items: links das Item, rechts die Packs mit Vorschau. */
public class PackScreen extends Screen {
    private static final String[] TABS = {"Crystal", "Nahkampf", "Rüstung", "Fernkampf", "Heilung & Items"};
    private static final int ROW = 22, CARD_W = 70, CARD_H = 66;

    // id = Item für das Icon, textures = Regex auf den Pfad unter textures/
    private record Entry(int tab, String id, String textures) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();

    private static void add(int tab, String id, String textures) {
        ENTRIES.add(new Entry(tab, id, textures));
    }

    static {
        add(0, "end_crystal", "item/end_crystal\\.png|entity/end_crystal.*");
        add(0, "obsidian", "block/obsidian\\.png");
        add(0, "respawn_anchor", "block/respawn_anchor.*");
        add(0, "glowstone", "block/glowstone\\.png");
        add(0, "tnt_minecart", "item/tnt_minecart\\.png|block/tnt_.*");
        add(1, "mace", "item/mace\\.png");
        add(1, "wind_charge", "item/wind_charge\\.png|entity/projectiles/wind_charge.*");
        add(1, "breeze_rod", "item/breeze_rod\\.png");
        add(1, "netherite_sword", "item/netherite_sword\\.png");
        add(1, "diamond_sword", "item/diamond_sword\\.png");
        add(1, "netherite_axe", "item/netherite_axe\\.png");
        add(1, "diamond_axe", "item/diamond_axe\\.png");
        for (String material : new String[]{"netherite", "diamond"}) {
            for (String part : new String[]{"helmet", "chestplate", "leggings", "boots"}) {
                // das getragene Modell: Hose hat eine eigene Ebene
                String layer = part.equals("leggings") ? "humanoid_leggings" : "humanoid";
                add(2, material + "_" + part, "item/" + material + "_" + part + "\\.png|entity/equipment/" + layer + "/" + material + "\\.png");
            }
        }
        add(2, "elytra", "item/(broken_)?elytra\\.png|item/elytra_broken\\.png|entity/equipment/wings/elytra\\.png");
        add(2, "shield", "entity/shield.*");
        add(3, "bow", "item/bow(_pulling_\\d)?\\.png");
        add(3, "crossbow", "item/crossbow_.*|item/crossbow\\.png");
        add(3, "arrow", "item/arrow\\.png|entity/projectiles/arrow\\.png");
        add(3, "spectral_arrow", "item/spectral_arrow\\.png|entity/projectiles/spectral_arrow\\.png");
        add(3, "trident", "item/trident\\.png|entity/trident.*");
        add(4, "golden_apple", "item/golden_apple\\.png");
        add(4, "enchanted_golden_apple", "item/enchanted_golden_apple\\.png");
        add(4, "totem_of_undying", "item/totem_of_undying\\.png");
        add(4, "potion", "item/potion\\.png|item/potion_overlay\\.png");
        add(4, "splash_potion", "item/splash_potion\\.png|item/potion_overlay\\.png");
        add(4, "ender_pearl", "item/ender_pearl\\.png");
        add(4, "experience_bottle", "item/experience_bottle\\.png");
        add(4, "golden_carrot", "item/golden_carrot\\.png");
        add(4, "cobweb", "block/cobweb\\.png");
    }

    private record Preview(Identifier id, int width, int height) {
    }

    private record Hit(int x, int y, int w, int h, Runnable action) {
    }

    private static int tab;

    private final Screen parent;
    private final List<Hit> hits = new ArrayList<>();
    private final Map<String, Preview> previews = new HashMap<>();
    private Map<String, List<String>> index;
    private Entry selected;
    private String status = "Item wählen, dann ein Pack anklicken";
    private int scroll, packScroll, nextId;

    public PackScreen(Screen parent) {
        super(Component.literal("Texture Packs"));
        this.parent = parent;
    }

    @Override
    protected void init() {
        if (index == null) index = PackMixer.index(minecraft.getResourcePackDirectory());
    }

    private int pw() {
        return Math.min(500, width - 12);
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

    private List<Entry> shown() {
        return ENTRIES.stream().filter(e -> e.tab() == tab).toList();
    }

    private List<String> textures(Entry entry) {
        Pattern pattern = Pattern.compile(entry.textures());
        return index.keySet().stream().filter(t -> pattern.matcher(t).matches()).toList();
    }

    private List<String> packsFor(Entry entry) {
        return textures(entry).stream().flatMap(t -> index.get(t).stream()).distinct().sorted().toList();
    }

    /** Das gewählte Pack eines Items oder null für Standard. */
    private String chosen(Entry entry) {
        for (String texture : textures(entry)) {
            String pack = Config.INSTANCE.textures.get(texture);
            if (pack != null) return pack;
        }
        return null;
    }

    private void choose(Entry entry, String pack) {
        for (String texture : textures(entry)) {
            if (pack != null && index.get(texture).contains(pack)) Config.INSTANCE.textures.put(texture, pack);
            else Config.INSTANCE.textures.remove(texture);
        }
    }

    private Preview preview(String pack, String texture) {
        String key = pack + "|" + texture;
        if (!previews.containsKey(key)) {
            Preview result = null;
            byte[] data = PackMixer.read(minecraft.getResourcePackDirectory(), pack, texture);
            if (data != null) {
                try {
                    NativeImage image = NativeImage.read(data);
                    Identifier id = Identifier.fromNamespaceAndPath("pvphelper", "preview/" + nextId++);
                    minecraft.getTextureManager().register(id, new DynamicTexture(() -> key, image));
                    result = new Preview(id, image.getWidth(), image.getHeight());
                } catch (Exception e) {
                    e.printStackTrace();
                }
            }
            previews.put(key, result);
        }
        return previews.get(key);
    }

    private void drawPreview(GuiGraphicsExtractor g, Entry entry, String pack, int x, int y, int size) {
        // am liebsten das Item-Bild, sonst Block oder Modell
        String best = null;
        for (String texture : textures(entry)) {
            if (!index.get(texture).contains(pack)) continue;
            if (best == null || texture.startsWith("item/") && !best.startsWith("item/")) best = texture;
        }
        if (best == null) return;
        Preview p = preview(pack, best);
        if (p == null) return;
        boolean animated = !best.startsWith("entity/") && p.height() > p.width();
        int srcH = animated ? p.width() : p.height();
        int w = size, h = size;
        if (p.width() > srcH) h = Math.max(1, size * srcH / p.width());
        else w = Math.max(1, size * p.width() / srcH);
        g.blit(RenderPipelines.GUI_TEXTURED, p.id(), x + (size - w) / 2, y + (size - h) / 2, 0f, 0f, w, h,
                p.width(), srcH, p.width(), p.height());
    }

    private static ItemStack stack(Entry entry) {
        Item item = BuiltInRegistries.ITEM.getValue(Identifier.withDefaultNamespace(entry.id()));
        return new ItemStack(item);
    }

    private void button(GuiGraphicsExtractor g, String text, int x, int y, int w, int color, Runnable action) {
        MenuScreen.round(g, x, y, w, 16, 6, color);
        g.centeredText(font, font.plainSubstrByWidth(text, w - 6), x + w / 2, y + 4, 0xFFFFFFFF);
        hits.add(new Hit(x, y, w, 16, action));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float delta) {
        hits.clear();
        int x = px(), y = py(), w = pw(), h = ph();
        int alpha = (int) (255 * (1 - Config.INSTANCE.transparency));
        MenuScreen.round(g, x - 1, y - 1, w + 2, h + 2, 11, Theme.accent() & 0x00FFFFFF | 0x90000000);
        MenuScreen.round(g, x, y, w, h, 10, Theme.shade(0.1f, alpha));
        g.text(font, "Texture Packs", x + 12, y + 9, Theme.accent());

        int tabW = (w - 20) / TABS.length;
        for (int i = 0; i < TABS.length; i++) {
            int n = i;
            button(g, TABS[i], x + 10 + i * tabW, y + 24, tabW - 3, i == tab ? Theme.accent() : 0xFF3D3459, () -> {
                tab = n;
                selected = null;
                scroll = 0;
            });
        }

        // Items links
        List<Entry> list = shown();
        if (selected == null) selected = list.get(0);
        int top = y + 48, listW = Math.min(150, w / 3), rows = Math.max(1, (h - 48 - 40) / ROW);
        scroll = Math.clamp(scroll, 0, Math.max(0, list.size() - rows));
        for (int i = 0; i < rows && scroll + i < list.size(); i++) {
            Entry entry = list.get(scroll + i);
            int ry = top + i * ROW;
            if (entry.equals(selected)) MenuScreen.round(g, x + 9, ry - 1, listW + 2, ROW, 7, Theme.accent());
            MenuScreen.round(g, x + 10, ry, listW, ROW - 2, 6, Theme.shade(0.3f, 255));
            ItemStack stack = stack(entry);
            g.item(stack, x + 14, ry + 2);
            g.text(font, font.plainSubstrByWidth(stack.getHoverName().getString(), listW - 28), x + 34, ry + 6,
                    chosen(entry) == null ? 0xFFFFFFFF : 0xFF55FF55);
            hits.add(new Hit(x + 10, ry, listW, ROW - 2, () -> {
                selected = entry;
                packScroll = 0;
            }));
        }

        // Packs rechts
        int cx = x + listW + 18, cw = w - listW - 28;
        List<String> packs = packsFor(selected);
        String active = chosen(selected);
        int columns = Math.max(1, cw / (CARD_W + 4)), cardRows = Math.max(1, (h - 48 - 52) / (CARD_H + 4));
        packScroll = Math.clamp(packScroll, 0, Math.max(0, (packs.size() + columns) / columns - cardRows));
        for (int i = 0; i < cardRows * columns && packScroll * columns + i <= packs.size(); i++) {
            int n = packScroll * columns + i;
            String pack = n == 0 ? null : packs.get(n - 1);
            int bx = cx + i % columns * (CARD_W + 4), by = top + i / columns * (CARD_H + 4);
            boolean on = pack == null ? active == null : pack.equals(active);
            if (on) MenuScreen.round(g, bx - 1, by - 1, CARD_W + 2, CARD_H + 2, 8, Theme.accent());
            MenuScreen.round(g, bx, by, CARD_W, CARD_H, 7, Theme.shade(0.3f, 255));
            if (pack == null) {
                g.item(stack(selected), bx + 27, by + 16);
                g.centeredText(font, "Standard", bx + CARD_W / 2, by + 52, 0xFFFFFFFF);
            } else {
                drawPreview(g, selected, pack, bx + 14, by + 6, 42);
                g.text(font, font.plainSubstrByWidth(pack.replace(".zip", ""), CARD_W - 8), bx + 4, by + 53, 0xFFFFFFFF);
            }
            Entry entry = selected;
            hits.add(new Hit(bx, by, CARD_W, CARD_H, () -> choose(entry, pack)));
        }
        if (packs.isEmpty()) g.text(font, "Kein Pack ändert dieses Item", cx, top + CARD_H + 10, 0xFFB9B3D1);

        // Knöpfe unten
        g.text(font, font.plainSubstrByWidth(status, w - 24), x + 12, y + h - 34, 0xFFFFFF55);
        int bw = (w - 29) / 4, by = y + h - 22;
        button(g, "Für ganze Gruppe", x + 10, by, bw, 0xFF3D3459, () -> {
            String pack = chosen(selected);
            if (pack == null) status = "Erst ein Pack wählen";
            else shown().forEach(e -> {
                if (packsFor(e).contains(pack)) choose(e, pack);
            });
        });
        button(g, "Zurücksetzen", x + 13 + bw, by, bw, 0xFF3D3459, () -> shown().forEach(e -> choose(e, null)));
        button(g, "Anwenden", x + 16 + bw * 2, by, bw, Theme.accent(), () -> {
            Config.save();
            status = PackMixer.apply(minecraft);
        });
        button(g, "Zurück", x + 19 + bw * 3, by, bw, 0xFF3D3459, this::onClose);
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
        if (x < px() + Math.min(150, pw() / 3) + 14) scroll -= step;
        else packScroll -= step;
        return true;
    }

    @Override
    public void removed() {
        previews.values().forEach(p -> {
            if (p != null) minecraft.getTextureManager().release(p.id());
        });
        previews.clear();
        Config.save();
    }

    @Override
    public void onClose() {
        minecraft.gui.setScreen(parent);
    }
}
