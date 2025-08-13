package com.obsydian.dayz.tasks;

import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.EntityType;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.scheduler.BukkitRunnable;

public class ZombieTask extends BukkitRunnable {
    private final JavaPlugin plugin;
    private static final int MAX_SPAWN_ATTEMPTS = 10;
    private static final int PLAYER_VISIBILITY_RANGE = 64;

    public ZombieTask(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    @Override
    public void run() {
        ConfigurationSection section = plugin.getConfig().getConfigurationSection("zombie_regions");
        if (section == null) return;

        for (String key : section.getKeys(false)) {
            Location loc1 = deserialize(section.getConfigurationSection(key + ".pos1"));
            Location loc2 = deserialize(section.getConfigurationSection(key + ".pos2"));
            World world = loc1.getWorld();
            if (world == null) continue;

            Location min = getMin(loc1, loc2);
            Location max = getMax(loc1, loc2);

            // Try to find a valid spawn location
            Location spawnLoc = findValidSpawnLocation(world, min, max);
            if (spawnLoc == null) continue;

            // Check if any player is nearby
            boolean visibleToPlayer = isVisibleToPlayer(world, spawnLoc);
            if (!visibleToPlayer) continue;

            // Spawn the zombie
            for (int i=0; i<Math.floor(Math.random()*6)+1;i++) {
                Zombie zombie = (Zombie) world.spawnEntity(spawnLoc, EntityType.ZOMBIE);
                zombie.setPersistent(true);
                zombie.setCanPickupItems(false);
                ItemStack helmet = new ItemStack(Material.GOLDEN_HELMET);
                ItemMeta meta = helmet.getItemMeta();
                meta.setDisplayName(ChatColor.RED + "Helmet of the undead");
                meta.addEnchant(Enchantment.PROTECTION, 10, true);
                helmet.setItemMeta(meta);
                zombie.getEquipment().setHelmet(helmet);
                zombie.getAttribute(Attribute.KNOCKBACK_RESISTANCE).setBaseValue(0.7);
                zombie.setCustomName("§cMutated Zombie");
                zombie.setCustomNameVisible(true);
            }

            world.playSound(spawnLoc, Sound.AMBIENT_CAVE, 0.3f, 0.8f);
        }
    }

    private Location findValidSpawnLocation(World world, Location min, Location max) {
        for (int attempt = 0; attempt < MAX_SPAWN_ATTEMPTS; attempt++) {
            double x = rand(min.getX(), max.getX());
            double y = rand(min.getY(), max.getY());
            double z = rand(min.getZ(), max.getZ());

            Location spawnLoc = new Location(world, x, y, z);

            // Skip if chunk isn't loaded
            if (!spawnLoc.getChunk().isLoaded()) continue;

            // Check for a valid spawn location (solid block below, air above)
            Block block = spawnLoc.getBlock();
            Block blockBelow = world.getBlockAt(spawnLoc.getBlockX(), spawnLoc.getBlockY() - 1, spawnLoc.getBlockZ());
            Block blockAbove = world.getBlockAt(spawnLoc.getBlockX(), spawnLoc.getBlockY() + 1, spawnLoc.getBlockZ());

            if (blockBelow.getType().isSolid() && !block.getType().isSolid() && !blockAbove.getType().isSolid()) {
                // Adjust Y coordinate to stand on top of the solid block
                return new Location(world, x, spawnLoc.getBlockY(), z);
            }
        }

        return null; // Couldn't find a valid location after MAX_SPAWN_ATTEMPTS
    }

    private boolean isVisibleToPlayer(World world, Location spawnLoc) {
        for (Player p : Bukkit.getOnlinePlayers()) {
            if (!p.getWorld().equals(world)) continue;
            if (p.getLocation().distance(spawnLoc) <= PLAYER_VISIBILITY_RANGE) {
                return true;
            }
        }
        return false;
    }

    private double rand(double min, double max) {
        return min + Math.random() * (max - min);
    }

    private Location getMin(Location a, Location b) {
        return new Location(a.getWorld(),
                Math.min(a.getX(), b.getX()),
                Math.min(a.getY(), b.getY()),
                Math.min(a.getZ(), b.getZ()));
    }

    private Location getMax(Location a, Location b) {
        return new Location(a.getWorld(),
                Math.max(a.getX(), b.getX()),
                Math.max(a.getY(), b.getY()),
                Math.max(a.getZ(), b.getZ()));
    }

    private Location deserialize(ConfigurationSection sec) {
        if (sec == null) return null;

        String worldName = sec.getString("world");
        World world = Bukkit.getWorld(worldName);

        if (world == null) {
            plugin.getLogger().warning("Invalid world name in zombie region config: " + worldName);
            return null;
        }

        return new Location(
                world,
                sec.getDouble("x"),
                sec.getDouble("y"),
                sec.getDouble("z")
        );
    }
}