package com.obsydian.dayz.listeners;

import com.obsydian.dayz.managers.LootItemsManager;
import com.obsydian.dayz.libs.Colors;
import com.obsydian.dayz.libs.Register;
import org.bukkit.NamespacedKey;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;

@Register
public class LootInventoryListeners implements Listener {

    // Must match keys used in LootItemsManager

    @EventHandler
    public void onInventoryClick(InventoryClickEvent event) {
        if (!(event.getWhoClicked() instanceof Player p)) return;
        if (!event.getView().getTitle().contains("Loot Items")) return;

        event.setCancelled(true); // lock the GUI

        ItemStack clicked = event.getCurrentItem();
        if (clicked == null || clicked.getType().isAir()) return;

        ItemMeta meta = clicked.getItemMeta();
        if (meta == null) return;

        PersistentDataContainer pdc = meta.getPersistentDataContainer();

        // 1) Pagination buttons
        String nav = pdc.get(LootItemsManager.KEY_NAV, PersistentDataType.STRING);
        Integer targetPage = pdc.get(LootItemsManager.KEY_PAGE, PersistentDataType.INTEGER);
        if (nav != null && targetPage != null) {
            LootItemsManager.openLootInventory(p, Math.max(1, targetPage));
            return;
        }

        // 2) Removal clicks (regular item in the grid)
        String b64 = pdc.get(LootItemsManager.KEY_B64, PersistentDataType.STRING);
        boolean removed;
        if (b64 != null) {
            removed = LootItemsManager.removeFromJson(b64);
        } else {
            // Fallback: try similarity-based removal if no tag present
            removed = LootItemsManager.removeFromJson(clicked);
        }

        if (removed) {
            p.sendMessage(Colors.parse("&aRemoved loot item."));
            // Stay on same page if possible; if page now empty, step back
            int current = LootItemsManager.getPage(p.getUniqueId());
            int pageToOpen = current;
            if (LootItemsManager.size() > 0) {
                // If the current page exceeds last available after removal, go back one
                int maxFirstIndex = Math.max(0, LootItemsManager.size() - 1);
                int lastPage = (maxFirstIndex / 17) + 1;
                if (current > lastPage) pageToOpen = lastPage;
            } else {
                pageToOpen = 1;
            }
            LootItemsManager.openLootInventory(p, pageToOpen);
        } else {
            p.sendMessage(Colors.parse("&cCouldn't remove that item."));
        }
    }
}
