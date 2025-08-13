package com.obsydian.dayz.libs;

import org.bukkit.ChatColor;

public class Colors {
    public static String parse(String text) {
        return ChatColor.translateAlternateColorCodes('&',text);
    }
}
