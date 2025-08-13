package com.obsydian.dayz.models;

import com.obsydian.dayz.managers.LootItemsManager;
import org.bukkit.ChatColor;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

import java.util.stream.Stream;

public enum LootInventoryItems {
    NEXT_PAGE(createItem(Material.LIME_WOOL, "&aNext Page", "&aGo forward")),
    PREV_PAGE(createItem(Material.BLUE_WOOL, "&cPrevious Page", "&bGo back")),
    NEXT_PAGE_NONE(createItem(Material.BARRIER, "&cNext Page", "&7No items on the next page")),
    PREV_PAGE_NONE(createItem(Material.BARRIER, "&cPrevious Page", "&7You are on the first page"));

    private final ItemStack item;

    LootInventoryItems(ItemStack item) { this.item = item; }
    public ItemStack get() { return item.clone(); }

    /** Clone + tag as NEXT with target page */
    public ItemStack tagNext(int targetPage) {
        ItemStack clone = get();
        ItemMeta meta = clone.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(LootItemsManager.KEY_NAV,  PersistentDataType.STRING, "next");
        pdc.set(LootItemsManager.KEY_PAGE, PersistentDataType.INTEGER, targetPage);
        clone.setItemMeta(meta);
        return clone;
    }

    /** Clone + tag as PREV with target page */
    public ItemStack tagPrev(int targetPage) {
        ItemStack clone = get();
        ItemMeta meta = clone.getItemMeta();
        PersistentDataContainer pdc = meta.getPersistentDataContainer();
        pdc.set(LootItemsManager.KEY_NAV,  PersistentDataType.STRING, "prev");
        pdc.set(LootItemsManager.KEY_PAGE, PersistentDataType.INTEGER, targetPage);
        clone.setItemMeta(meta);
        return clone;
    }

    private static ItemStack createItem(Material mat, String name, String... lore) {
        ItemStack it = new ItemStack(mat);
        ItemMeta meta = it.getItemMeta();
        meta.setDisplayName(ChatColor.translateAlternateColorCodes('&', name));
        meta.setLore(Stream.of(lore).map(s -> ChatColor.translateAlternateColorCodes('&', s)).toList());
        it.setItemMeta(meta);
        return it;
    }
}
