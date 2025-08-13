package com.obsydian.dayz.managers;

import org.bukkit.Location;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.UUID;

public class ConfigManager {
    private final JavaPlugin plugin;
    private File configFile;
    private FileConfiguration config;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
        setup();
        loadConfig();
    }
    private void setup() {
        if (!plugin.getDataFolder().exists()) {
            plugin.getDataFolder().mkdir();
        }

        configFile = new File(plugin.getDataFolder(), "config.yml");

        if (!configFile.exists()) {
            try {
                configFile.createNewFile();

                plugin.saveResource("config.yml", false);
            } catch (IOException e) {
                plugin.getLogger().severe("Could not create config file: " + e.getMessage());
            }
        }

        config = YamlConfiguration.loadConfiguration(configFile);
    }
    public void loadConfig() {
    }

    public void saveDefaultConfig() {
    }
    public void saveRegionToConfig(Location pos1, Location pos2) {
        String key = "region_" + UUID.randomUUID().toString().substring(0, 8);
        ConfigurationSection sec = plugin.getConfig().createSection("zombie_regions." + key);
        saveLocation(sec.createSection("pos1"), pos1);
        saveLocation(sec.createSection("pos2"), pos2);

        saveConfig();
    }
    private void saveLocation(ConfigurationSection sec, Location loc) {
        sec.set("world", loc.getWorld().getName());
        sec.set("x", loc.getX());
        sec.set("y", loc.getY());
        sec.set("z", loc.getZ());
    }
    public void saveConfig() {
        try {
            config.save(configFile);
            plugin.saveConfig();
        } catch (IOException e) {
            plugin.getLogger().severe("Could not save config: " + e.getMessage());
        }
    }


    public void reloadConfig() {
        config = YamlConfiguration.loadConfiguration(configFile);
        loadConfig();
    }
}
