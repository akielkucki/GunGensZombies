package com.obsydian.dayz;

import com.obsydian.dayz.libs.SetupAnnotations;
import com.obsydian.dayz.managers.ConfigManager;
import com.obsydian.dayz.managers.LootItemsManager;
import com.obsydian.dayz.tasks.ZombieTask;
import org.bukkit.command.PluginCommand;
import org.bukkit.plugin.java.JavaPlugin;

public final class DayZ extends JavaPlugin {
    private static DayZ instance;
    public static DayZ getInstance() {
        return instance;
    }
    private ConfigManager configManager;
    public ConfigManager getConfigManager() {
        return configManager;
    }

    @Override
    public void onEnable() {
        instance = this;
        new SetupAnnotations(this,
                "com.obsydian.dayz.commands",
                "com.obsydian.dayz.listeners"
        );
        LootItemsManager.loadFromJson();
        configManager = new ConfigManager(this);
        configManager.saveDefaultConfig();
        PluginCommand createLootItem = getCommand("zombieloot");
        if (createLootItem != null) {
            createLootItem.setTabCompleter(new com.obsydian.dayz.commands.CreateLootItem());
        }
        new ZombieTask(this).runTaskTimer(this, 0, 80);

    }

    @Override
    public void onDisable() {
        // Plugin shutdown logic
    }
}
