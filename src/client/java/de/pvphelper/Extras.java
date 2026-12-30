package de.pvphelper;

import com.google.gson.Gson;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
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

    public static void register() {
        ScreenEvents.AFTER_INIT.register((client, screen, width, height) -> {
            if (screen instanceof AbstractContainerScreen<?> container && !(screen instanceof CreativeModeInventoryScreen)) {
                ScreenEvents.afterExtract(screen).register((s, g, mouseX, mouseY, tick) -> draw(g, container));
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
        if (content != null) content.allItemsCopyStream().forEach(inner -> count(inner, result));
    }

    public static void highlight(GuiGraphicsExtractor g, Slot slot) {
        var player = Minecraft.getInstance().player;
        if (!Config.INSTANCE.highlight || player == null || slot.container == player.getInventory()) return;
        Map<String, Integer> found = new LinkedHashMap<>();
        count(slot.getItem(), found);
        if (found.keySet().stream().noneMatch(Config.INSTANCE.searched::contains)) return;
        int color = Theme.accent(), x = slot.x, y = slot.y;
        g.fill(x, y, x + 16, y + 1, color);
        g.fill(x, y + 15, x + 16, y + 16, color);
        g.fill(x, y + 1, x + 1, y + 15, color);
        g.fill(x + 15, y + 1, x + 16, y + 15, color);
    }

    private static void draw(GuiGraphicsExtractor g, AbstractContainerScreen<?> screen) {
        var mc = Minecraft.getInstance();
        if (mc.player == null) return;
        Config c = Config.INSTANCE;
        boolean own = screen instanceof InventoryScreen;
        if (own ? !c.kitCheck || c.kit.isEmpty() : !c.summary || c.searched.isEmpty()) return;

        Map<String, Integer> found = new LinkedHashMap<>();
        for (Slot slot : screen.getMenu().slots) {
            if ((slot.container == mc.player.getInventory()) == own) count(slot.getItem(), found);
        }
        // beim eigenen Inventar zählt alles, auch Rüstung und zweite Hand
        if (own) {
            found.clear();
            Inventory inventory = mc.player.getInventory();
            for (int i = 0; i < inventory.getContainerSize(); i++) {
                ItemStack stack = inventory.getItem(i);
                if (!stack.isEmpty()) found.merge(Config.id(stack), stack.getCount(), Integer::sum);
            }
        }

        int row = 0;
        g.text(mc.font, own ? "Es fehlt:" : "Im Inventar:", 5, 30, Theme.accent());
        for (Item item : BuiltInRegistries.ITEM) {
            String id = BuiltInRegistries.ITEM.getKey(item).toString();
            int amount;
            if (own) {
                amount = c.kit.getOrDefault(id, 0) - found.getOrDefault(id, 0);
                if (amount <= 0) continue;
            } else {
                if (!c.searched.contains(id)) continue;
                amount = found.getOrDefault(id, 0);
            }
            int y = 42 + row++ * 18;
            g.item(new ItemStack(item), 5, y);
            g.text(mc.font, "x" + amount, 25, y + 4, 0xFFFFFFFF);
        }
        if (own && row == 0) g.text(mc.font, "Kit vollständig", 5, 42, 0xFF55FF55);
    }
}
