package de.pvphelper;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.serialization.JsonOps;
import net.minecraft.world.item.component.ItemContainerContents;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenMouseEvents;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.CreativeModeInventoryScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;

/** Profile, Kit-Check und Inventar-Suche. */
public final class Extras {
    private static final Path PROFILES = FabricLoader.getInstance().getConfigDir().resolve("pvphelper-profiles.json");

    // Inhalt je Shulkerbox nur einmal auslesen
    private static final Map<ItemContainerContents, Map<String, Integer>> CONTENTS = new java.util.WeakHashMap<>();

    /** Liest den Inhalt so, wie Minecraft ihn speichert: eine Liste aus Slot und Item. */
    private static Map<String, Integer> read(ItemContainerContents content) {
        Map<String, Integer> items = new LinkedHashMap<>();
        var player = Minecraft.getInstance().player;
        if (player == null) return items;
        var ops = player.registryAccess().createSerializationContext(JsonOps.INSTANCE);
        ItemContainerContents.CODEC.encodeStart(ops, content).result().ifPresent(json -> {
            for (JsonElement entry : json.getAsJsonArray()) {
                JsonObject item = entry.getAsJsonObject().getAsJsonObject("item");
                if (item == null) continue;
                int amount = item.has("count") ? item.get("count").getAsInt() : 1;
                items.merge(item.get("id").getAsString(), amount, Integer::sum);
            }
        });
        return items;
    }

    // drei Zahlen hintereinander, z. B. "120 64 -3500" oder "X: 120, Y: 64, Z: -3500"
    private static final java.util.regex.Pattern COORDS = java.util.regex.Pattern.compile(
            "(?<![\\d.])-?\\d{1,8}(\\.\\d+)?\\s*[,/ ]\\s*(y\\s*[:=]?\\s*)?-?\\d{1,4}(\\.\\d+)?\\s*[,/ ]\\s*(z\\s*[:=]?\\s*)?-?\\d{1,8}",
            java.util.regex.Pattern.CASE_INSENSITIVE);

    private static boolean allowed(net.minecraft.network.chat.Component message) {
        return !Config.INSTANCE.hideChatCoords || !COORDS.matcher(message.getString()).find();
    }

    // Nur das Inventar, das direkt nach /invsee aufgeht, bekommt die Zusammenfassung
    private static long invseeTime;
    private static net.minecraft.world.inventory.AbstractContainerMenu foreign;
    // Klickflächen der Leiste: x, y, Breite, Höhe
    private static int[] toggleArea, settingsArea, panelArea;

    private static void command(String command) {
        String[] parts = command.trim().split("\\s+");
        boolean invsee = parts.length > 1 && parts[0].toLowerCase(java.util.Locale.ROOT).endsWith("invsee");
        invseeTime = invsee ? System.currentTimeMillis() : 0;
    }

    private static boolean inside(int[] a, double x, double y) {
        return a != null && x >= a[0] && x < a[0] + a[2] && y >= a[1] && y < a[1] + a[3];
    }

    public static void register() {
        ClientSendMessageEvents.COMMAND.register(Extras::command);
        ClientReceiveMessageEvents.ALLOW_GAME.register((message, overlay) -> allowed(message));
        ClientReceiveMessageEvents.ALLOW_CHAT.register((message, signed, sender, params, time) -> allowed(message));
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractContainerScreen<?> container && !(screen instanceof CreativeModeInventoryScreen)) {
                if (!(screen instanceof InventoryScreen) && System.currentTimeMillis() - invseeTime < 5000) {
                    foreign = container.getMenu();
                    invseeTime = 0;
                }
                toggleArea = settingsArea = panelArea = null;
                ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, tick) -> draw(g, container));
                // Klicks auf die Leiste abfangen, sonst wirft Minecraft das gehaltene Item weg
                ScreenMouseEvents.allowMouseClick(screen).register((s, event) -> {
                    if (!inside(panelArea, event.x(), event.y())) return true;
                    if (inside(toggleArea, event.x(), event.y())) {
                        Config.INSTANCE.summaryOpen = !Config.INSTANCE.summaryOpen;
                        Config.save();
                    } else if (inside(settingsArea, event.x(), event.y())) {
                        client.gui.setScreen(MenuScreen.inventory(s));
                    }
                    return false;
                });
                ScreenMouseEvents.allowMouseRelease(screen).register((s, event) -> !inside(panelArea, event.x(), event.y()));
            }
        });
    }

    /** Speichert das aktuelle Profil und lädt das gewählte. Ein neues Profil startet als Kopie. */
    public static void switchProfile(int number) {
        Config current = Config.INSTANCE;
        if (number == current.profile) return;
        try {
            Gson gson = new Gson();
            JsonObject all = Files.exists(PROFILES)
                    ? JsonParser.parseString(Files.readString(PROFILES)).getAsJsonObject() : new JsonObject();
            all.add(String.valueOf(current.profile), gson.toJsonTree(current));
            JsonElement stored = all.get(String.valueOf(number));
            Config next = gson.fromJson(stored != null ? stored : gson.toJsonTree(current), Config.class);
            next.profile = number;
            Files.writeString(PROFILES, gson.toJson(all));
            Config.INSTANCE = next;
            Config.save();
        } catch (Exception e) {
            e.printStackTrace();
        }
    }

    public static void saveKit() {
        var player = Minecraft.getInstance().player;
        if (player == null) return;
        Map<String, Integer> kit = new LinkedHashMap<>();
        Inventory inventory = player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) kit.merge(Config.id(stack), stack.getCount(), Integer::sum);
        }
        Config.INSTANCE.kit = kit;
        Config.save();
    }

    // zählt den Stapel selbst und den Inhalt von Shulkerboxen
    private static void count(ItemStack stack, Map<String, Integer> result) {
        if (stack.isEmpty()) return;
        result.merge(Config.id(stack), stack.getCount(), Integer::sum);
        var content = stack.get(DataComponents.CONTAINER);
        if (content != null) CONTENTS.computeIfAbsent(content, Extras::read).forEach((id, n) -> result.merge(id, n, Integer::sum));
    }

    public static void highlight(GuiGraphicsExtractor g, Slot slot) {
        var player = Minecraft.getInstance().player;
        if (!Config.INSTANCE.highlight || player == null || slot.container == player.getInventory()) return;
        Map<String, Integer> found = new LinkedHashMap<>();
        count(slot.getItem(), found);
        if (found.keySet().stream().noneMatch(Config.INSTANCE.searched::contains)) return;
        Config c = Config.INSTANCE;
        int color = 0xFF000000 | (int) c.highlightRed << 16 | (int) c.highlightGreen << 8 | (int) c.highlightBlue;
        int x = slot.x, y = slot.y;
        g.fill(x, y, x + 16, y + 1, color);
        g.fill(x, y + 15, x + 16, y + 16, color);
        g.fill(x, y + 1, x + 1, y + 15, color);
        g.fill(x + 15, y + 1, x + 16, y + 15, color);
    }

    private static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        if (screen instanceof InventoryScreen) kitCheck(g, mc);
        else if (screen.getMenu() == foreign) summary(g, mc, screen);
    }

    private static void kitCheck(GuiGraphicsExtractor g, Minecraft mc) {
        Config c = Config.INSTANCE;
        if (!c.kitCheck || c.kit.isEmpty()) return;
        // beim eigenen Inventar zählt alles, auch Rüstung und zweite Hand
        Map<String, Integer> found = new LinkedHashMap<>();
        Inventory inventory = mc.player.getInventory();
        for (int i = 0; i < inventory.getContainerSize(); i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.isEmpty()) found.merge(Config.id(stack), stack.getCount(), Integer::sum);
        }

        int row = 0;
        g.text(mc.font, "Es fehlt:", 5, 30, Theme.accent());
        for (Item item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            int amount = c.kit.getOrDefault(id, 0) - found.getOrDefault(id, 0);
            if (amount <= 0) continue;
            int y = 42 + row++ * 18;
            g.item(new ItemStack(item), 5, y);
            g.text(mc.font, "x" + amount, 25, y + 4, 0xFFFFFFFF);
        }
        if (row == 0) g.text(mc.font, "Kit vollständig", 5, 42, 0xFF55FF55);
    }

    /** Leiste rechts neben dem fremden Inventar. */
    private static void summary(GuiGraphicsExtractor g, Minecraft mc, AbstractContainerScreen<?> screen) {
        Config c = Config.INSTANCE;
        toggleArea = settingsArea = panelArea = null;
        if (!c.summary) return;

        // Kisten-Fenster sind 176 breit und 114 + 18 je Reihe hoch
        int rows = Math.max(1, (screen.getMenu().slots.size() - 36) / 9);
        int x = (screen.width + 176) / 2 + 4;
        int y = Math.max(4, (screen.height - (114 + rows * 18)) / 2);

        if (!c.summaryOpen) {
            panelArea = toggleArea = new int[]{x, y, 16, 16};
            MenuScreen.round(g, x, y, 16, 16, 5, Theme.accent());
            g.centeredText(mc.font, ">", x + 8, y + 4, 0xFFFFFFFF);
            return;
        }

        Map<String, Integer> found = new LinkedHashMap<>();
        for (Slot slot : screen.getMenu().slots) {
            if (slot.container != mc.player.getInventory()) count(slot.getItem(), found);
        }
        java.util.List<Item> picked = new java.util.ArrayList<>();
        for (Item item : BuiltInRegistries.ITEM) {
            if (c.searched.contains(BuiltInRegistries.ITEM.getKey(item).toString())) picked.add(item);
        }

        // bei vielen Items mehrere Spalten
        int maxRows = Math.max(1, (screen.height - y - 44) / 18);
        int columns = Math.max(1, (picked.size() + maxRows - 1) / maxRows);
        int lines = Math.max(1, Math.min(maxRows, picked.size()));
        int w = Math.max(84, columns * 46 + 8), h = 22 + lines * 18 + 20;

        panelArea = new int[]{x, y, w, h};
        toggleArea = new int[]{x + w - 18, y + 3, 14, 14};
        settingsArea = new int[]{x + 4, y + h - 18, w - 8, 14};

        MenuScreen.round(g, x, y, w, h, 7, Theme.shade(0.15f, (int) (255 * (1 - c.transparency))));
        g.text(mc.font, "Inhalt", x + 6, y + 6, Theme.accent());
        MenuScreen.round(g, toggleArea[0], toggleArea[1], 14, 14, 5, Theme.shade(0.6f, 255));
        g.centeredText(mc.font, "<", toggleArea[0] + 7, toggleArea[1] + 3, 0xFFFFFFFF);

        for (int i = 0; i < picked.size(); i++) {
            Item item = picked.get(i);
            int ix = x + 6 + i / maxRows * 46, iy = y + 20 + i % maxRows * 18;
            g.item(new ItemStack(item), ix, iy);
            int amount = found.getOrDefault(BuiltInRegistries.ITEM.getKey(item).toString(), 0);
            g.text(mc.font, "x" + amount, ix + 19, iy + 4, 0xFFFFFFFF);
        }
        if (picked.isEmpty()) g.text(mc.font, "Keine Items", x + 6, y + 24, 0xFFB9B3D1);

        MenuScreen.round(g, settingsArea[0], settingsArea[1], settingsArea[2], 14, 5, Theme.accent());
        g.centeredText(mc.font, "Optionen", x + w / 2, settingsArea[1] + 3, 0xFFFFFFFF);
    }
}
