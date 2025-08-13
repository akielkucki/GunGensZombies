package com.obsydian.dayz.commands;

import com.obsydian.dayz.libs.Colors;
import com.obsydian.dayz.libs.RegisterCommand;
import com.obsydian.dayz.managers.LootItemsManager;
import com.obsydian.dayz.models.LootItem;
import com.obsydian.dayz.models.Rarity;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.util.StringUtil;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.stream.Stream;

@RegisterCommand(name="zombieloot")
public class CreateLootItem implements CommandExecutor, TabCompleter {
    private static final Logger log = LoggerFactory.getLogger(CreateLootItem.class);

    @Override
    public boolean onCommand(CommandSender commandSender, Command command, String s, String[] args) {
        if (!commandSender.hasPermission( "dayz.createlootitem" ) ) {
            return true;
        }
        if (commandSender instanceof Player player) {
            if (args.length < 1) {
                commandSender.sendMessage(Colors.parse("&cUsage: /zombieloot <add|remove|view> [chance]"));
                return true;
            }
            switch (args[0].toLowerCase()) {
                case "remove"-> {

                }
                case "add" -> {
                    int chance;
                    Rarity rarity;
                    try {
                        chance = Integer.parseInt(args[1]);
                        rarity = Rarity.valueOf(args[2].toUpperCase());
                    } catch (NumberFormatException e) {
                        commandSender.sendMessage(Colors.parse("&cChance must be an integer"));
                        return true;
                    }
                    ItemStack itemStack = player.getInventory().getItemInMainHand();
                    String b64 = LootItemsManager.itemStackToBase64(itemStack);
                    LootItemsManager.addItem(new LootItem(b64, chance, rarity) );
                    commandSender.sendMessage(Colors.parse("&aLoot item added."));
                }
                case "view" -> {
                    LootItemsManager.getLootInventory(player);
                    player.sendMessage(Colors.parse("&aLoot items loaded."));

                }
                default -> commandSender.sendMessage(Colors.parse("&cInvalid subcommand."));
            }


        }
        return true;
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command cmd, String label, String[] args) {
        if (args.length == 1) {
            List<String> options = Arrays.asList("add","remove","view");
            return StringUtil.copyPartialMatches(args[0], options, new ArrayList<>());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("remove")) {
            List<String> options = new ArrayList<>();
            for (ItemStack stack : LootItemsManager.lootItems) {
                if (stack.hasItemMeta() && stack.getItemMeta().hasDisplayName()) {
                    String displayName = stack.getItemMeta().getDisplayName();
                    options.add(displayName);
                } else {
                    options.add(stack.getType().toString());
                }
            }
            return StringUtil.copyPartialMatches(args[1], options, new ArrayList<>());
        } else if (args.length == 2 && args[0].equalsIgnoreCase("add")) {
            return Collections.singletonList("<chance>");
        } else if (args.length > 2) {
            List<String> strings = new ArrayList<>();
            for (Rarity r : Rarity.values()) {
                strings.add(r.toString());
            }
            return StringUtil.copyPartialMatches(args[2], strings, new ArrayList<>());
        }
        return Collections.emptyList();
    }
}