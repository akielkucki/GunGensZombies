package com.obsydian.dayz.commands;


import com.obsydian.dayz.DayZ;
import com.obsydian.dayz.libs.RegisterCommand;
import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.util.StringUtil;

import java.util.*;

@RegisterCommand(name = "setzregion")
public class ZombieRegionCommand implements CommandExecutor {
    private final JavaPlugin plugin = DayZ.getInstance();
    private final Map<UUID, Location> firstPos = new HashMap<>();

    @Override
    public boolean onCommand(CommandSender sender, Command cmd, String label, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage("Only players can use this.");
            return true;
        }
        if (!player.isOp()) {
            sender.sendMessage("§cYou do not have permission to use this command.");
            return true;
        }
        UUID id = player.getUniqueId();
        Location loc = player.getLocation();

        if (!firstPos.containsKey(id)) {
            firstPos.put(id, loc);
            player.sendMessage("§aFirst position set.");
        } else {
            Location pos1 = firstPos.remove(id);
            Location pos2 = loc;

            DayZ.getInstance().getConfigManager().saveRegionToConfig(pos1, pos2);

            player.sendMessage("§aZombie region saved to config!");
        }

        return true;
    }


}
