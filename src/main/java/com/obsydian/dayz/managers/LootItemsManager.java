package com.obsydian.dayz.managers;

import com.google.gson.Gson;
import com.obsydian.dayz.DayZ;
import com.obsydian.dayz.libs.Colors;
import com.obsydian.dayz.listeners.ZombieListeners;
import com.obsydian.dayz.models.LootInventoryItems;
import com.obsydian.dayz.models.LootItem;
import com.obsydian.dayz.models.Rarity;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.util.io.BukkitObjectInputStream;
import org.bukkit.util.io.BukkitObjectOutputStream;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.StandardOpenOption;
import java.util.*;

public class LootItemsManager {
    /** Source of truth */
    public static final List<LootItem> lootItemObjects = new ArrayList<>();
    /** Decoded items (for convenience, not authoritative) */
    public static final List<ItemStack> lootItems = new ArrayList<>();

    /** Map by Base64 string — stable key */
    private static final Map<String, LootItem> b64ToLootItem = new HashMap<>();

    private static final Gson gson = new Gson();
    private static final File file = new File(DayZ.getInstance().getDataFolder(), "loot_items.json");
    private static final DayZ plugin = DayZ.getInstance();
    private static final Logger log = LoggerFactory.getLogger(LootItemsManager.class);
    public static final NamespacedKey KEY_NAV   = new NamespacedKey(plugin, "loot_nav");   // "next" | "prev"
    public static final NamespacedKey KEY_PAGE  = new NamespacedKey(plugin, "loot_page");  // int
    public static final NamespacedKey KEY_B64   = new NamespacedKey(plugin, "loot_b64");   // String (Base64)
    public static int getPage(UUID id) { return lastPage.getOrDefault(id, 1); }
    public static void setPage(UUID id, int page) { lastPage.put(id, Math.max(1, page)); }
    public static void openLootInventory(Player p, int page) { setPage(p.getUniqueId(), page); getLootInventory(p); }

    private static final Map<UUID, Integer> lastPage = new HashMap<>();

    public static void loadFromJson() {
        plugin.getDataFolder().mkdirs();

        lootItemObjects.clear();
        lootItems.clear();
        b64ToLootItem.clear();

        if (!file.exists()) {
            saveToJson(); // write empty array once
            plugin.getLogger().info("Created empty loot_items.json");
            return;
        }

        try (Reader r = Files.newBufferedReader(file.toPath(), StandardCharsets.UTF_8)) {
            LootItem[] arr = gson.fromJson(r, LootItem[].class);
            if (arr == null) arr = new LootItem[0];

            Collections.addAll(lootItemObjects, arr);
            for (LootItem li : arr) {
                try {
                    ItemStack decoded = itemStackFromBase64(li.getB64item());
                    lootItems.add(decoded);
                    b64ToLootItem.put(li.getB64item(), li);
                } catch (Exception ex) {
                    log.warn("Skipping invalid loot item while decoding Base64: {}", li, ex);
                }
            }
        } catch (IOException e) {
            log.error("Failed to load loot_items.json", e);
        }
    }

    public static void saveToJson() {
        plugin.getDataFolder().mkdirs();
        LootItem[] arr = lootItemObjects.toArray(new LootItem[0]);

        try (Writer w = Files.newBufferedWriter(file.toPath(), StandardCharsets.UTF_8,
                StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)) {
            gson.toJson(arr, w);
            plugin.getLogger().info("Saved loot items to loot_items.json");
        } catch (IOException e) {
            log.error("Failed to save loot_items.json", e);
        }
    }

    public static void addItem(LootItem item) {
        lootItemObjects.add(item);
        b64ToLootItem.put(item.getB64item(), item);
        // decode once for the in-memory convenience list
        lootItems.add(itemStackFromBase64(item.getB64item()));
        saveToJson();
    }

    /** Remove by Base64 (preferred; stable and O(1)) */
    public static boolean removeFromJson(String b64) {
        LootItem li = b64ToLootItem.remove(b64);
        if (li == null) return false;

        // Remove from lists
        lootItemObjects.remove(li);

        // Remove the decoded item that matches this b64 (safe linear scan; list is small)
        lootItems.removeIf(is -> {
            try {
                // Compare against a fresh decode of b64 to avoid meta/lore drift
                ItemStack target = itemStackFromBase64(b64);
                return is.isSimilar(target); // ignores amount; good for GUI clones
            } catch (Exception ignored) {
                return false;
            }
        });

        saveToJson();
        return true;
    }

    /** Convenience: remove by GUI item (clone with lore). Robust to lore differences. */
    public static boolean removeFromJson(ItemStack guiItem) {
        if (guiItem == null) return false;

        // Try to match by similarity against decoded originals
        // (we purposely ignore lore so GUI decorations don't block removal)
        for (LootItem li : new ArrayList<>(lootItemObjects)) {
            try {
                ItemStack original = itemStackFromBase64(li.getB64item());
                if (guiItem.isSimilar(original)) {
                    return removeFromJson(li.getB64item());
                }
            } catch (Exception ignored) {}
        }
        return false;
    }

    public static String itemStackToBase64(ItemStack item) {
        try {
            ByteArrayOutputStream outputStream = new ByteArrayOutputStream();
            try (BukkitObjectOutputStream dataOutput = new BukkitObjectOutputStream(outputStream)) {
                dataOutput.writeObject(item);
            }
            return Base64.getEncoder().encodeToString(outputStream.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("Unable to encode ItemStack to Base64", e);
        }
    }

    public static ItemStack itemStackFromBase64(String base64) {
        try {
            ByteArrayInputStream inputStream = new ByteArrayInputStream(Base64.getDecoder().decode(base64));
            try (BukkitObjectInputStream dataInput = new BukkitObjectInputStream(inputStream)) {
                return (ItemStack) dataInput.readObject();
            }
        } catch (Exception e) {
            throw new IllegalStateException("Unable to decode ItemStack from Base64", e);
        }
    }

    private static List<ItemStack> paginate(List<ItemStack> list, int page, int size) {
        int from = Math.max(0, (page - 1) * size);
        int to = Math.min(from + size, list.size());
        if (from >= to) return List.of();

        if (list instanceof RandomAccess) {
            return list.subList(from, to);
        } else {
            List<ItemStack> out = new ArrayList<>(size);
            int i = 0;
            for (ItemStack e : list) {
                if (i >= from && i < to) out.add(e);
                if (++i >= to) break;
            }
            return out;
        }
    }

    /** Opens the inventory and ensures EACH item shows lore (chance + remove hint). */
    public static void getLootInventory(Player p) {
        p.sendMessage("Loading loot items...");
        int page = lastPage.getOrDefault(p.getUniqueId(), 1);
        lastPage.put(p.getUniqueId(), page);

        Inventory inv = plugin.getServer().createInventory(null, 27, "Loot Items");

        // Page body: 17 items; render CLONES with lore so we never mutate stored items
        List<ItemStack> pageItems = paginate(lootItems, page, 17);
        for (ItemStack base : pageItems) {
            if (base == null) continue;

            ItemStack display = base.clone();
            ItemMeta meta = display.getItemMeta();
            if (meta == null) continue;

            // Find matching LootItem (prefer a map if you have one)
            LootItem matched = null;
            Rarity rarity = Rarity.UNCOMMON;
            for (LootItem li : lootItemObjects) {
                try {
                    ItemStack original = itemStackFromBase64(li.getB64item());
                    rarity = li.getRarity();
                    if (base.isSimilar(original)) { matched = li; break; }
                } catch (Exception ignored) {}
            }

            // Tag the CLONE with b64 so clicks can remove O(1)
            if (matched != null) {
                meta.getPersistentDataContainer().set(KEY_B64, PersistentDataType.STRING, matched.getB64item());
            }

            // Always show lore
            int chance = (matched != null) ? matched.getChance() : 0;
            meta.setLore(List.of(
                    Colors.parse("&9Has a " + chance + "% chance of dropping"),
                    Colors.parse("&7Click to remove this item."),
                    Colors.parse((ZombieListeners.instance.getLootTableColor(rarity.name()) + "&l" + rarity.name() + " RARITY").toUpperCase())
            ));
            display.setItemMeta(meta);

            inv.addItem(display);
        }

        // Nav buttons
        int next = page + 1, prev = Math.max(1, page - 1);
        inv.setItem(18, page > 1
                ? LootInventoryItems.PREV_PAGE.tagPrev(prev)
                : LootInventoryItems.PREV_PAGE_NONE.get());

        boolean hasNext = !paginate(lootItems, page + 1, 17).isEmpty();
        inv.setItem(inv.getSize() - 1, hasNext
                ? LootInventoryItems.NEXT_PAGE.tagNext(next)
                : LootInventoryItems.NEXT_PAGE_NONE.get());

        p.openInventory(inv);
    }


    /** Legacy: remove runtime item only (not JSON). Prefer removeFromJson. */
    public static boolean removeItem(ItemStack item) {
        if (lootItems.removeIf(i -> i.isSimilar(item))) {
            // Also remove from objects if we can resolve it
            removeFromJson(item);
            return true;
        } else {
            return false;
        }
    }

    // Optionally expose helpers used by your command/tab-complete:
    public static int size() { return lootItemObjects.size(); }

    public static void openLootInventory(Player p) { getLootInventory(p); }
}
