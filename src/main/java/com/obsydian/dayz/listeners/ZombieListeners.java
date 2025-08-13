package com.obsydian.dayz.listeners;

import com.obsydian.dayz.DayZ;
import com.obsydian.dayz.libs.Register;
import com.obsydian.dayz.managers.LootItemsManager;
import net.md_5.bungee.api.ChatMessageType;
import net.md_5.bungee.api.chat.TextComponent;
import org.bukkit.*;
import org.bukkit.attribute.Attribute;
import org.bukkit.block.Block;
import org.bukkit.block.BlockFace;
import org.bukkit.block.Chest;
import org.bukkit.block.data.Ageable;
import org.bukkit.enchantments.Enchantment;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Zombie;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntitySpawnEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemFlag;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.bukkit.persistence.PersistentDataContainer;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.*;
import java.util.concurrent.ConcurrentHashMap;

@Register
public class ZombieListeners implements Listener {
    private static final DayZ dayZ = DayZ.getInstance();
    private static final Logger log = LoggerFactory.getLogger(ZombieListeners.class);
    private final Random random = new Random();
    private final Map<UUID, Integer> killCount = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> zombieHunterLevel = new ConcurrentHashMap<>();
    private final Map<UUID, Integer> zombieHunterExp = new ConcurrentHashMap<>();

    // Zombie level system constants
    private static final int MAX_ZOMBIE_LEVEL = 10;
    private static final double BASE_DAMAGE_MULTIPLIER = 1.0;
    private static final double DAMAGE_INCREASE_PER_LEVEL = 0.15; // 15% more damage per level
    private static final int BASE_ITEM_YIELD = 1;
    private static final double YIELD_INCREASE_PER_LEVEL = 0.2; // 20% more items per level
    private static final NamespacedKey ZOMBIE_LEVEL_KEY = new NamespacedKey(dayZ, "zombie_level");
    private static final NamespacedKey ZOMBIE_ENRAGED_KEY = new NamespacedKey(dayZ, "zombie_enraged");

    // Enraged zombie constants
    private static final int ENRAGED_CHANCE = 10; // 10% chance for a zombie to spawn enraged
    private static final double ENRAGED_DAMAGE_BONUS = 0.3; // 30% extra damage when enraged
    private static final double KNOCKBACK_RADIUS = 5.0; // Radius for knockback effect
    private static final double KNOCKBACK_STRENGTH = 1.5; // Strength of the knockback
    private static final double KNOCKBACK_UPWARD = 0.5; // Upward velocity component

    // List of special attacks that mutated zombies can perform
    private final List<ZombieSpecialAttack> specialAttacks = new ArrayList<>();

    // List of possible loot tiers for treasure chests
    private final List<LootTable> lootTables = new ArrayList<>();

    // Materials to avoid placing chests on or near
    private final Set<Material> protectedMaterials = new HashSet<>(Arrays.asList(
            Material.WHEAT, Material.CARROTS, Material.POTATOES, Material.BEETROOTS,
            Material.MELON_STEM, Material.PUMPKIN_STEM, Material.SWEET_BERRY_BUSH,
            Material.SUGAR_CANE, Material.BAMBOO, Material.NETHER_WART
    ));
    public static ZombieListeners instance;
    public ZombieListeners() {
        instance = this;
        initializeSpecialAttacks();
        initializeLootTables();
    }

    private void initializeSpecialAttacks() {
        // Ground slam attack
        specialAttacks.add(new ZombieSpecialAttack(
                "Ground Slam",
                (zombie, player) -> {
                    World world = player.getWorld();

                    // Visual and sound effects
                    world.spawnParticle(Particle.EXPLOSION, zombie.getLocation(), 1, 0, 0, 0, 0);
                    world.playSound(zombie.getLocation(), Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.5f);

                    // Knockback and damage effect
                    Vector knockbackDir = player.getLocation().subtract(zombie.getLocation()).toVector().normalize();
                    player.setVelocity(knockbackDir.multiply(2.0).setY(0.5));
                    player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 60, 1));

                    return 15.0; // Extra damage
                },
                ChatColor.RED + "⚠ %s used Ground Slam! ⚠",
                15 // Cooldown in seconds
        ));

        // Frenzy attack
        specialAttacks.add(new ZombieSpecialAttack(
                "Frenzy",
                (zombie, player) -> {
                    World world = player.getWorld();

                    // Visual and sound effects
                    world.spawnParticle(Particle.CRIMSON_SPORE, zombie.getLocation(), 30, 0.5, 1, 0.5, 0.1);
                    world.playSound(zombie.getLocation(), Sound.ENTITY_ZOMBIE_AMBIENT, 1.0f, 2.0f);

                    // Apply effects to zombie
                    zombie.addPotionEffect(new PotionEffect(PotionEffectType.SPEED, 100, 3));
                    zombie.addPotionEffect(new PotionEffect(PotionEffectType.STRENGTH, 100, 2));
                    zombie.getWorld().strikeLightningEffect(zombie.getLocation());
                    player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 40, 0));

                    return 5.0; // Extra damage
                },
                ChatColor.RED + "⚠ %s entered a Frenzy! ⚠",
                25 // Cooldown in seconds
        ));

        // Soul drain attack
        specialAttacks.add(new ZombieSpecialAttack(
                "Soul Drain",
                (zombie, player) -> {
                    World world = player.getWorld();

                    // Visual and sound effects
                    world.spawnParticle(Particle.SOUL, player.getLocation(), 20, 0.5, 1, 0.5, 0.05);
                    world.playSound(player.getLocation(), Sound.ENTITY_WITHER_AMBIENT, 1.0f, 1.5f);

                    // Heal the zombie
                    double maxHealth = zombie.getAttribute(Attribute.MAX_HEALTH).getValue();
                    double newHealth = Math.min(maxHealth, zombie.getHealth() + 10);
                    zombie.setHealth(newHealth);

                    // Apply effects to player
                    player.addPotionEffect(new PotionEffect(PotionEffectType.WEAKNESS, 80, 0));
                    player.addPotionEffect(new PotionEffect(PotionEffectType.HUNGER, 100, 1));

                    return 8.0; // Extra damage
                },
                ChatColor.DARK_PURPLE + "⚠ %s used Soul Drain! ⚠",
                30 // Cooldown in seconds
        ));
    }
    Map<String, ItemStack> lootItems = new HashMap<>();

    //this didn't work as intended, but im still going to expose it as public because I don't feel like refactoring
    public String getLootTableColor(String name) {
        return switch (name.toLowerCase()) {
            case "common" -> "&f";
            case "uncommon" -> "&a";
            case "rare" -> "&b";
            case "epic" -> "&5";
            default -> "&7";
        };
    }
    private void initializeLootTables() {
        LootItemsManager.loadFromJson();
        LootTable commonLoot = new LootTable("Common", ChatColor.WHITE, 100);
        LootTable uncommonLoot = new LootTable("Uncommon", ChatColor.GREEN, 15);
        LootTable rareLoot = new LootTable("Rare", ChatColor.BLUE, 5);
        LootTable epicLoot = new LootTable("Epic", ChatColor.LIGHT_PURPLE, 1);
        // 1) Clear previous state
        lootTables.clear();


        // 2) Ensure data is loaded
        if (LootItemsManager.lootItemObjects.isEmpty()) {
            // If you rely on JSON, this must be called earlier (e.g., onEnable)
            // LootItemsManager.loadFromJson();
            return;
        }

        // 3) Populate items by rarity (decode once per item)
        for (var li : LootItemsManager.lootItemObjects) {
            ItemStack item = LootItemsManager.itemStackFromBase64(li.getB64item());
            int weightOrChance = li.getChance(); // If your LootTable expects weights, treat this as weight.
            log.info("Item: " + item.getType().name() + " (" + item.getType().name().toLowerCase() + ") Weight: " + weightOrChance);
            switch (li.getRarity()) {
                case COMMON   -> commonLoot.addItem(item,   weightOrChance);
                case UNCOMMON -> uncommonLoot.addItem(item, weightOrChance);
                case RARE     -> rareLoot.addItem(item,     weightOrChance);
                case EPIC     -> epicLoot.addItem(item,     weightOrChance);
                default       -> {/* ignore or route to common */}
            }
        }

        // 4) Register each table ONCE (only if it actually has entries)
        lootTables.add(commonLoot);
        lootTables.add(uncommonLoot);
        lootTables.add(rareLoot);
        lootTables.add(epicLoot);
    }


    private ItemStack createNamedItem(Material material, String name, List<String> lore) {
        ItemStack item = new ItemStack(material);
        ItemMeta meta = item.getItemMeta();
        meta.setDisplayName(ChatColor.RESET + name);
        meta.setLore(lore);
        item.setItemMeta(meta);
        return item;
    }

    private ItemStack createEnchantedBook(String name, List<String> lore) {
        ItemStack book = new ItemStack(Material.ENCHANTED_BOOK);
        ItemMeta meta = book.getItemMeta();
        meta.setDisplayName(ChatColor.RESET + name);
        meta.setLore(lore);
        book.setItemMeta(meta);
        return book;
    }

    @EventHandler
    public void onZombieSpawn(EntitySpawnEvent event) {
        // Apply level to spawning mutated zombies
        if (event.getEntity() instanceof Zombie zombie) {
            String customName = zombie.getCustomName();
            if (customName != null && ChatColor.stripColor(customName).equalsIgnoreCase("mutated zombie")) {
                // Determine zombie level - higher chance of higher level zombies in certain circumstances
                int level = determineZombieLevel();

                // Determine if zombie spawns enraged
                boolean isEnraged = random.nextInt(100) < ENRAGED_CHANCE;

                // Store the level and enraged state in persistent data
                PersistentDataContainer container = zombie.getPersistentDataContainer();
                container.set(ZOMBIE_LEVEL_KEY, PersistentDataType.INTEGER, level);
                container.set(ZOMBIE_ENRAGED_KEY, PersistentDataType.BOOLEAN, isEnraged);

                // Update zombie attributes based on level
                applyZombieLevel(zombie, level, isEnraged);

                // Update name to show level and enraged status
                String namePrefix = getZombieLevelPrefix(level);
                String enragedPrefix = isEnraged ? ChatColor.RED + "⚡ " : "";
                String enragedSuffix = isEnraged ? " " + ChatColor.RED + "[ENRAGED]" : "";

                zombie.setCustomName(enragedPrefix + namePrefix + "Mutated Zombie " +
                        ChatColor.GRAY + "[Lvl " + level + "]" + enragedSuffix);

                // Apply initial knockback effect if enraged
                if (isEnraged) {
                    performEnragedKnockback(zombie);
                }
            }
        }
    }

    private void performEnragedKnockback(Zombie zombie) {
        World world = zombie.getWorld();
        Location location = zombie.getLocation();

        // Visual effects
        world.spawnParticle(Particle.EXPLOSION, location, 3, 0.5, 0.5, 0.5, 0.1);
        world.spawnParticle(Particle.LAVA, location, 15, 0.5, 0.5, 0.5, 0.1);
        world.playSound(location, Sound.ENTITY_ENDER_DRAGON_GROWL, 0.8f, 1.2f);
        world.playSound(location, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.8f);

        // Red lightning effect
        Location lightningLoc = location.clone();
        world.strikeLightningEffect(lightningLoc);

        // Get entities within range
        Collection<Entity> nearbyEntities = world.getNearbyEntities(location, KNOCKBACK_RADIUS, KNOCKBACK_RADIUS, KNOCKBACK_RADIUS);

        for (Entity entity : nearbyEntities) {
            if (entity instanceof LivingEntity && entity != zombie) {
                // Calculate direction away from zombie
                Vector direction = entity.getLocation().subtract(location).toVector().normalize();

                // Apply knockback force
                direction.multiply(KNOCKBACK_STRENGTH).setY(KNOCKBACK_UPWARD);
                entity.setVelocity(direction);

                // Apply fire effect to entities
                if (entity instanceof LivingEntity livingEntity) {
                    if (random.nextInt(100) < 30) { // 30% chance to set on fire
                        livingEntity.setFireTicks(60); // 3 seconds of fire
                    }

                    // Apply brief stun effect to players
                    if (entity instanceof Player player) {
                        player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, 40, 2));
                        player.sendMessage(ChatColor.RED + "You feel the force of the enraged zombie's fury!");
                    }
                }
            }
        }
    }

    private int determineZombieLevel() {
        // Basic level distribution - weighted towards lower levels
        int baseLevel = 1;

        // 50% chance of level 1
        if (random.nextInt(100) < 50) {
            return baseLevel;
        }

        // For remaining 50%, distribute across levels 2-10
        // Higher % for lower levels, lower % for higher levels
        int roll = random.nextInt(100);
        if (roll < 30) return 2;      // 30% chance for level 2
        else if (roll < 50) return 3;  // 20% chance for level 3
        else if (roll < 65) return 4;  // 15% chance for level 4
        else if (roll < 75) return 5;  // 10% chance for level 5
        else if (roll < 83) return 6;  // 8% chance for level 6
        else if (roll < 90) return 7;  // 7% chance for level 7
        else if (roll < 95) return 8;  // 5% chance for level 8
        else if (roll < 98) return 9;  // 3% chance for level 9
        else return 10;                // 2% chance for level 10
    }

    private void applyZombieLevel(Zombie zombie, int level, boolean enraged) {
        // Apply health multiplier (base + 10% per level)
        double baseMaxHealth = 15.0; // Zombie base health
        double healthMultiplier = 1.0 + (level * 0.1);
        // Enraged zombies get additional health
        if (enraged) {
            healthMultiplier += 0.2; // 20% more health when enraged
        }
        double newMaxHealth = baseMaxHealth * healthMultiplier;

        zombie.getAttribute(Attribute.MAX_HEALTH).setBaseValue(newMaxHealth);
        zombie.setHealth(newMaxHealth);

        // Apply attack damage multiplier
        double baseDamage = zombie.getAttribute(Attribute.ATTACK_DAMAGE).getBaseValue();
        double damageMultiplier = BASE_DAMAGE_MULTIPLIER + (level * DAMAGE_INCREASE_PER_LEVEL);
        // Enraged zombies deal more damage
        if (enraged) {
            damageMultiplier += ENRAGED_DAMAGE_BONUS;
        }
        zombie.getAttribute(Attribute.ATTACK_DAMAGE).setBaseValue(baseDamage * damageMultiplier);

        // Apply movement speed based on level
        double baseSpeed = zombie.getAttribute(Attribute.MOVEMENT_SPEED).getBaseValue();
        double speedMultiplier = 1.0 + (level * 0.05); // 5% speed increase per level
        // Enraged zombies move faster
        if (enraged) {
            speedMultiplier += 0.15; // 15% more speed when enraged
        }
        zombie.getAttribute(Attribute.MOVEMENT_SPEED).setBaseValue(baseSpeed * speedMultiplier);

        // Apply resistance based on level
        double baseArmor = zombie.getAttribute(Attribute.ARMOR).getBaseValue();
        zombie.getAttribute(Attribute.ARMOR).setBaseValue(baseArmor + level);

        // Apply visual effects based on level and enraged state
        applyVisualEffects(zombie, level, enraged);
    }

    private void applyVisualEffects(Zombie zombie, int level, boolean enraged) {
        // Higher level zombies should look more intimidating
        if (level >= 5 || enraged) {
            // Mid-tier zombies and all enraged zombies glow
            zombie.setGlowing(true);
        }

        // Enraged zombies have fire effects
        if (enraged) {
            // Fiery red particles for enraged zombies
            Bukkit.getScheduler().runTaskTimer(dayZ, task -> {
                if (zombie.isDead() || !zombie.isValid()) {
                    task.cancel();
                    return;
                }

                zombie.getWorld().spawnParticle(Particle.FLAME,
                        zombie.getLocation().add(0, 1, 0),
                        5, 0.2, 0.5, 0.2, 0.01);

                // Add red dust particles for more intensity
                zombie.getWorld().spawnParticle(Particle.DUST,
                        zombie.getLocation().add(0, 1, 0),
                        5, 0.3, 0.5, 0.3, 0,
                        new Particle.DustOptions(Color.RED, 1.0F));
            }, 0L, 5L); // Every quarter second
        }
        else if (level >= 8) {
            // High-tier zombies that aren't enraged have soul effects
            Bukkit.getScheduler().runTaskTimer(dayZ, task -> {
                if (zombie.isDead() || !zombie.isValid()) {
                    task.cancel();
                    return;
                }

                Particle particleType = level == 10 ? Particle.SOUL_FIRE_FLAME : Particle.SOUL;
                zombie.getWorld().spawnParticle(particleType,
                        zombie.getLocation().add(0, 1, 0),
                        5, 0.2, 0.5, 0.2, 0.01);
            }, 0L, 10L); // Every half second
        }
    }

    private String getZombieLevelPrefix(int level) {
        if (level <= 3) return ChatColor.GREEN + ""; // Low level
        if (level <= 6) return ChatColor.YELLOW + ""; // Mid level
        if (level <= 8) return ChatColor.RED + ""; // High level
        return ChatColor.DARK_PURPLE + ""; // Elite level
    }
    private List<String> rageMessages = new ArrayList<>(List.of("&4--THE ZOMBIE IS ENRAGED--\n","&c-=The Zombie unleashes it's fury=-", "&4--There's no stopping this zombie. RUN!--"));
    @EventHandler
    public void onEntityAttack(EntityDamageByEntityEvent event) {
        if (event.getDamager() instanceof Zombie zombie) {
            String customName = zombie.getCustomName();
            if (customName != null && ChatColor.stripColor(customName).contains("Mutated Zombie")) {
                if (event.getEntity() instanceof Player player) {
                    // Get zombie level and enraged state
                    int level = getZombieLevel(zombie);
                    boolean isEnraged = isZombieEnraged(zombie);

                    // Apply level-based damage multiplier
                    double damageMultiplier = BASE_DAMAGE_MULTIPLIER + (level * DAMAGE_INCREASE_PER_LEVEL);

                    // Apply additional damage if enraged
                    if (isEnraged) {
                        damageMultiplier += ENRAGED_DAMAGE_BONUS;
                    }

                    event.setDamage(event.getDamage() * damageMultiplier);

                    // Basic attack effects
                    player.getWorld().playSound(player.getLocation(), Sound.ENTITY_ZOMBIE_BREAK_WOODEN_DOOR, 1f, 1f);

                    // If enraged, perform knockback on attack (25% chance)
                    if (isEnraged && random.nextInt(100) < 25) {
                        performEnragedKnockback(zombie);
                        player.sendMessage(ChatColor.RED + "The enraged zombie unleashes its fury!");
                    }
                    if (zombie.hasPotionEffect(PotionEffectType.SPEED)) {
                        initSpecialAttack(event, zombie, player, level, isEnraged);

                    }
                    // Otherwise, chance for special attack based on level
                    else {
                        // Higher level zombies have increased chance for special attacks
                        int specialAttackChance = 5 + (level * 2); // 5% base + 2% per level
                        if (isEnraged) {
                            specialAttackChance += 10; // Enraged zombies have higher special attack chance
                        }

                        if (random.nextInt(100) < specialAttackChance) {
                            initSpecialAttack(event, zombie, player, level, isEnraged);
                        } else {
                            // Regular attack behavior
                            player.setVelocity(zombie.getEyeLocation().getDirection().multiply(1.0));
                            player.addPotionEffect(new PotionEffect(PotionEffectType.BLINDNESS, 30, 1));
                        }
                    }
                }
            }
        } else if (event.getDamager() instanceof Player player) {
            if (event.getEntity() instanceof Zombie zombie) {
                String customName = zombie.getCustomName();

                if (customName == null || !ChatColor.stripColor(customName).contains("Mutated Zombie")) {
                    return;
                }

                player.getInventory().getItemInMainHand();
                if (!player.getInventory().getItemInMainHand().hasItemMeta()) return;
                if (random.nextInt(100) < 2) {
                    zombie.setVelocity(player.getLocation().getDirection().multiply(-1.0).normalize());
                    PotionEffect speed = new PotionEffect(PotionEffectType.SPEED, 200, 3);
                    zombie.addPotionEffect(speed);
                    player.sendMessage(ChatColor.translateAlternateColorCodes('&',rageMessages.get(random.nextInt(rageMessages.size()))));
                }

            }
        }
    }

    private void initSpecialAttack(EntityDamageByEntityEvent event, Zombie zombie, Player player, int level, boolean isEnraged) {
        ZombieSpecialAttack attack = specialAttacks.get(random.nextInt(specialAttacks.size()));

        // Announce the attack to the player
        player.sendMessage(ChatColor.translateAlternateColorCodes('&',String.format(attack.getAnnouncement(), zombie.getCustomName())));

        // Execute the attack
        double extraDamage = attack.execute(zombie, player);

        // Add extra damage (scaled by level and enraged state)
        double damageScale = 1.0 + (level * 0.1);
        if (isEnraged) {
            damageScale += 0.2; // 20% more special attack damage when enraged
        }
        event.setDamage(event.getDamage() + (extraDamage * damageScale));
    }

    @EventHandler
    public void onZombieDeath(EntityDeathEvent event) {
        if (!(event.getEntity() instanceof Zombie zombie)) return;
        String customName = zombie.getCustomName();
        if (customName == null || !ChatColor.stripColor(customName).contains("Mutated Zombie")) {
            return;
        }

        // Get zombie level and enraged state
        int level = getZombieLevel(zombie);
        boolean isEnraged = isZombieEnraged(zombie);

        // Death effects
        World world = zombie.getWorld();
        Location location = zombie.getLocation();

        // Special death effects for enraged zombies
        if (isEnraged) {
            world.spawnParticle(Particle.EXPLOSION, location, 2, 0.5, 0.5, 0.5, 0.1);
            world.spawnParticle(Particle.FLAME, location, 30, 0.5, 1, 0.5, 0.1);
            world.playSound(location, Sound.ENTITY_GENERIC_EXPLODE, 1.0f, 0.7f);
            world.playSound(location, Sound.ENTITY_BLAZE_DEATH, 1.0f, 0.8f);
        }

        // Check if killed by a player
        Player killer = zombie.getKiller();
        if (killer != null) {
            // Update kill count
            UUID playerId = killer.getUniqueId();
            int kills = killCount.getOrDefault(playerId, 0) + 1;
            killCount.put(playerId, kills);

            // Award zombie hunter experience (scaled by zombie level and enraged state)
            int baseExp = 10 + random.nextInt(5);
            double expMultiplier = 1.0 + (level * 0.2); // 20% more XP per level

            // Enraged zombies give bonus XP
            if (isEnraged) {
                expMultiplier += 0.5; // 50% more XP for enraged zombies
            }

            int scaledExp = (int)(baseExp * expMultiplier);
            awardZombieHunterExp(killer, scaledExp);

            // Show level-specific defeat message
            showDefeatMessage(killer, zombie, level, isEnraged);

            // Show kill counter milestone messages
            if (kills % 10 == 0) {
                killer.sendMessage(ChatColor.GOLD + "You've defeated " + ChatColor.RED + kills +
                        ChatColor.GOLD + " mutated zombies!");
            }

            if (kills % 50 == 0) {
                Bukkit.broadcastMessage(ChatColor.GOLD + killer.getName() + " has slain " +
                        ChatColor.RED + kills + ChatColor.GOLD + " mutated zombies!");
                killer.getWorld().playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            }
        }

        // Create loot chest with level-scaled loot
        createLootChest(zombie, killer, level, isEnraged);
    }

    private void showDefeatMessage(Player killer, Zombie zombie, int level, boolean isEnraged) {
        // Different messages based on zombie level and enraged state
        List<String> lowLevelMessages = Arrays.asList(
                "You've slain a Mutated Zombie!",
                "The mutated zombie falls to your might!",
                "Victory! The zombie has been defeated!"
        );

        List<String> midLevelMessages = Arrays.asList(
                "You've conquered a powerful Mutated Zombie!",
                "The formidable zombie crumbles before you!",
                "An impressive victory against the undead!"
        );

        List<String> highLevelMessages = Arrays.asList(
                "You've vanquished a fearsome Mutated Zombie!",
                "The terrifying zombie has been laid to rest!",
                "A legendary triumph against a deadly foe!"
        );

        List<String> enragedMessages = Arrays.asList(
                "The enraged zombie's fury has been quelled!",
                "You've survived the zombie's burning rage!",
                "The ground trembles as the enraged zombie falls!"
        );

        List<String> messages;
        ChatColor messageColor;

        if (isEnraged) {
            messages = enragedMessages;
            messageColor = ChatColor.RED;
        } else if (level <= 3) {
            messages = lowLevelMessages;
            messageColor = ChatColor.GREEN;
        } else if (level <= 7) {
            messages = midLevelMessages;
            messageColor = ChatColor.YELLOW;
        } else {
            messages = highLevelMessages;
            messageColor = ChatColor.RED;
        }

        // For level 10 or enraged zombies, always show a special message
        if (level == MAX_ZOMBIE_LEVEL || (isEnraged && level >= 8)) {
            String titlePrefix = isEnraged ? "ENRAGED " : "";
            killer.sendMessage("");
            killer.sendMessage(ChatColor.GOLD + "✧ LEGENDARY VICTORY ✧");
            killer.sendMessage(ChatColor.LIGHT_PURPLE + "You've defeated a " + titlePrefix + "Level " + level + " Mutated Zombie!");
            killer.sendMessage(ChatColor.LIGHT_PURPLE + "Such a powerful foe is rarely seen!");
            killer.sendMessage("");

            // Add sound and particles for epic victory
            killer.getWorld().playSound(killer.getLocation(), Sound.UI_TOAST_CHALLENGE_COMPLETE, 1.0f, 1.0f);
            Particle particle = isEnraged ? Particle.LAVA : Particle.TOTEM_OF_UNDYING;
            killer.getWorld().spawnParticle(particle, killer.getLocation().add(0, 1, 0), 50, 0.5, 0.5, 0.5, 0.1);

            // Broadcast the achievement
            Bukkit.broadcastMessage(ChatColor.GOLD + "✧ " + killer.getName() +
                    " has defeated a " + titlePrefix + "Level " + level + " Mutated Zombie! ✧");
        } else if (random.nextInt(100) < 30) { // 30% chance for normal messages
            killer.sendMessage(messageColor + messages.get(random.nextInt(messages.size())));
        }
    }

    private int getZombieLevel(Zombie zombie) {
        PersistentDataContainer container = zombie.getPersistentDataContainer();
        return container.getOrDefault(ZOMBIE_LEVEL_KEY, PersistentDataType.INTEGER, 1);
    }

    private boolean isZombieEnraged(Zombie zombie) {
        PersistentDataContainer container = zombie.getPersistentDataContainer();
        return container.getOrDefault(ZOMBIE_ENRAGED_KEY, PersistentDataType.BOOLEAN, false);
    }

    private void createLootChest(Zombie zombie, Player killer, int zombieLevel, boolean isEnraged) {
        // Collect dropped items
        Random random = new Random();
        if (!(random.nextInt(5) <= 1)) {
            return;
        }
        List<ItemStack> chestItems = new ArrayList<>();
        lootTables.forEach(lootTable -> {
            if (random.nextInt(100) < lootTable.getChance()) {
                chestItems.add(lootTable.getRandomItem());
            }
        });

        // Find a valid location for the chest
        Location chestLoc = findChestLocation(zombie.getLocation());
        if (chestLoc == null) return;

        // Create the chest
        Block chestBlock = chestLoc.getBlock();
        chestBlock.setType(Material.CHEST);
        Chest chest = (Chest) chestBlock.getState();
        Inventory inv = chest.getInventory();

        // Add collected items to chest
        for (int i = 0; i < chestItems.size() && i < inv.getSize(); i++) {
            inv.setItem(i, chestItems.get(i));
        }

        // Add special loot based on tables (if player killed the zombie)
        int lootQuality = zombieLevel; // Base loot quality on zombie level
        if (killer != null) {
            int zombieHunterLvl = zombieHunterLevel.getOrDefault(killer.getUniqueId(), 1);
            // Combine player level and zombie level for better loot
            lootQuality = Math.max(zombieLevel, zombieHunterLvl);
        }

        // Enraged zombies provide better quality loot
        if (isEnraged) {
            lootQuality += 2; // Treat the loot quality as 2 levels higher
        }

        // Add themed chest appearance based on zombie level and enraged state
        if (isEnraged) {
            // Enraged zombie chests have fiery effects
            Bukkit.getScheduler().runTaskTimer(dayZ, task -> {
                if (chestBlock.getType() != Material.CHEST) {
                    task.cancel();
                    return;
                }
                chestBlock.getWorld().spawnParticle(Particle.FLAME,
                        chestLoc.clone().add(0.5, 0.5, 0.5), 3, 0.3, 0.3, 0.3, 0.01);

                // Add red dust particles
                chestBlock.getWorld().spawnParticle(Particle.DUST,
                        chestLoc.clone().add(0.5, 0.5, 0.5), 3, 0.3, 0.3, 0.3, 0,
                        new Particle.DustOptions(Color.RED, 1.0F));
            }, 0L, 5L);
        }
        else {
            switch (zombieLevel) {
                case 8, 9 -> {
                    // Add glowing effect to the chest
                    Bukkit.getScheduler().runTaskTimer(dayZ, task -> {
                        if (chestBlock.getType() != Material.CHEST) {
                            task.cancel();
                            return;
                        }
                        chestBlock.getWorld().spawnParticle(Particle.END_ROD,
                                chestLoc.clone().add(0.5, 0.5, 0.5), 3, 0.3, 0.3, 0.3, 0.01);
                    }, 0L, 10L);
                }
                case 10 -> {
                    // Elite level chest gets dramatic effects
                    Bukkit.getScheduler().runTaskTimer(dayZ, task -> {
                        if (chestBlock.getType() != Material.CHEST) {
                            task.cancel();
                            return;
                        }
                        chestBlock.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME,
                                chestLoc.clone().add(0.5, 0.5, 0.5), 5, 0.3, 0.3, 0.3, 0.01);
                    }, 0L, 5L);
                }
            }
        }

        // Add special loot based on zombie level and enraged state
        addSpecialLoot(inv, lootQuality, isEnraged);

        // Chest effects
        World world = chestBlock.getWorld();
        world.playSound(chestLoc, Sound.ENTITY_ELDER_GUARDIAN_CURSE, 0.4f, 1.0f);

        if (isEnraged) {
            // Red particles for enraged zombie chests
            world.spawnParticle(Particle.FLAME, chestLoc, 30, 0.1, 0.1, 0.1, 0.5);
            world.playSound(chestLoc, Sound.BLOCK_FIRE_AMBIENT, 1.0f, 0.8f);
        } else {
            world.spawnParticle(Particle.DRAGON_BREATH, chestLoc, 30, 0.1, 0.1, 0.1, 0.5);
        }

        // Create a glowing effect around the chest
        world.spawnParticle(Particle.END_ROD, chestLoc.clone().add(0.5, 0.5, 0.5), 50, 0.3, 0.3, 0.3, 0.01);

        // Schedule chest removal
        Bukkit.getScheduler().runTaskLater(
                dayZ,
                () -> {
//                    if (chestBlock.getType() == Material.CHEST && chestBlock.getState() instanceof Chest chest1) {
//                        for (ItemStack stack : chest1.getInventory().getContents()) {
//                            if (stack != null)
//                                world.dropItemNaturally(chestLoc, stack);
//                        }
//                    }

                    chestBlock.setType(Material.AIR);

                    world.spawnParticle(
                            Particle.DRAGON_BREATH,
                            chestLoc,
                            10,
                            0.1,
                            0.1,
                            0.1
                    );

                    world.playSound(chestLoc, Sound.BLOCK_CHEST_OPEN, 1.0f, 0.8f);
                },
                20L * 15L // 15 seconds
        );
    }

    private Location findChestLocation(Location origin) {
        Block block = origin.getBlock();
        World world = block.getWorld();

        // Find the ground
        while (!block.getType().isSolid() && block.getY() > 0) {
            block = block.getLocation().subtract(0, 1, 0).getBlock();
        }

        // Start location
        Location chestLoc = block.getLocation().add(0, 1, 0);

        // Check if we're trying to place on a crop or other protected block
        if (isProtectedArea(chestLoc.getBlock())) {
            // Try nearby locations in a spiral pattern
            for (int radius = 1; radius <= 3; radius++) {
                for (int x = -radius; x <= radius; x++) {
                    for (int z = -radius; z <= radius; z++) {
                        // Skip positions not on the edge of the square
                        if (Math.abs(x) != radius && Math.abs(z) != radius) continue;

                        Block candidate = world.getBlockAt(
                                block.getX() + x,
                                block.getY() + 1,
                                block.getZ() + z);

                        // Check if block below is solid and current block is air
                        Block blockBelow = candidate.getRelative(BlockFace.DOWN);
                        if (blockBelow.getType().isSolid() && candidate.getType().isAir() &&
                                !isProtectedArea(candidate)) {
                            return candidate.getLocation();
                        }
                    }
                }
            }
            // If we can't find a suitable location, return null
            return null;
        }

        return chestLoc;
    }

    private boolean isProtectedArea(Block block) {
        // Check if the block is a crop or other protected material
        if (protectedMaterials.contains(block.getType())) {
            return true;
        }

        // Check if the block has Ageable data (crops)
        if (block.getBlockData() instanceof Ageable) {
            return true;
        }

        // Check adjacent blocks for crops (to avoid placing next to crops)
        for (BlockFace face : new BlockFace[]{BlockFace.NORTH, BlockFace.EAST, BlockFace.SOUTH, BlockFace.WEST}) {
            Block adjacent = block.getRelative(face);
            if (protectedMaterials.contains(adjacent.getType()) || adjacent.getBlockData() instanceof Ageable) {
                return true;
            }
        }

        return false;
    }

    private void addSpecialLoot(Inventory inv, int playerLevel, boolean isEnraged) {
        // Increased chance based on player level (1% per level)
        int bonusChance = playerLevel - 1;

        // Enraged zombies provide better loot chances
        if (isEnraged) {
            bonusChance += 5; // +5% base chance for all loot tables
        }

        // Create a list of available slots
        List<Integer> availableSlots = new ArrayList<>();
        for (int i = 0; i < inv.getSize(); i++) {
            if (inv.getItem(i) == null) {
                availableSlots.add(i);
            }
        }

        // If no slots available, return
        if (availableSlots.isEmpty()) {
            return;
        }

        // Add guaranteed loot based on level
        if (playerLevel >= 5) {
            // Level 5+ gets at least one uncommon item
            if (!availableSlots.isEmpty()) {
                int slot = availableSlots.remove(random.nextInt(availableSlots.size()));
                ItemStack guaranteedItem = createNamedItem(Material.EMERALD, "Zombie's Treasure",
                        List.of("Rare find from a", "powerful zombie"));
                inv.setItem(slot, guaranteedItem);
            }
        }

        if (playerLevel >= 8 || isEnraged) {
            // Level 8+ or any enraged zombie gets at least one rare item
            if (!availableSlots.isEmpty()) {
                int slot = availableSlots.remove(random.nextInt(availableSlots.size()));
                ItemStack guaranteedItem;

                if (isEnraged) {
                    guaranteedItem = createNamedItem(Material.DIAMOND, "Essence of Rage",
                            List.of("§cFilled with the fury of", "§can enraged zombie"));
                } else {
                    guaranteedItem = createNamedItem(Material.DIAMOND, "Elite Zombie Essence",
                            List.of("A powerful gem imbued with", "dark energy"));
                }

                // Add enchant glow effect
                ItemMeta meta = guaranteedItem.getItemMeta();
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                guaranteedItem.setItemMeta(meta);

                inv.setItem(slot, guaranteedItem);
            }
        }

        if (playerLevel == 10 || (isEnraged && playerLevel >= 8)) {
            // Level 10 or high-level enraged zombies get a guaranteed epic item
            if (!availableSlots.isEmpty()) {
                int slot = availableSlots.remove(random.nextInt(availableSlots.size()));
                ItemStack legendaryItem;

                if (isEnraged) {
                    legendaryItem = createNamedItem(Material.NETHER_STAR, "Heart of Fury",
                            List.of("§4The burning core of an", "§4enraged zombie lord", "§cPulsing with rage and power"));
                } else {
                    legendaryItem = createNamedItem(Material.NETHER_STAR, "Zombie Lord's Heart",
                            List.of("§dThe essence of a legendary zombie", "§dPulsing with dark magic", "§7A truly rare find"));
                }

                // Add enchant glow effect
                ItemMeta meta = legendaryItem.getItemMeta();
                meta.addEnchant(Enchantment.UNBREAKING, 1, true);
                meta.addItemFlags(ItemFlag.HIDE_ENCHANTS);
                legendaryItem.setItemMeta(meta);

                inv.setItem(slot, legendaryItem);
            }
        }

        // Roll for each loot table
        for (LootTable table : lootTables) {
            // Higher level zombies have better chances for rare loot
            int adjustedChance = table.getChance() + bonusChance;

            // Scale chance based on rarity and level
            if (table.getName().equals("Rare") && playerLevel >= 5) {
                adjustedChance += 5; // +5% for level 5+
            }
            if (table.getName().equals("Epic") && playerLevel >= 8) {
                adjustedChance += 3; // +3% for level 8+
            }

            // Additional bonus for enraged zombies
            if (isEnraged) {
                if (table.getName().equals("Rare")) {
                    adjustedChance += 7; // +7% for rare items from enraged zombies
                }
                if (table.getName().equals("Epic")) {
                    adjustedChance += 5; // +5% for epic items from enraged zombies
                }
            }

            if (random.nextInt(100) < adjustedChance) {
                // Add items from this loot table
                ItemStack item = table.getRandomItem();
                if (item != null) {
                    // Find an empty slot from our pre-calculated list
                    if (availableSlots.isEmpty()) {
                        // No more slots available
                        return;
                    }

                    // Select a random available slot
                    int randomIndex = random.nextInt(availableSlots.size());
                    int slot = availableSlots.get(randomIndex);
                    availableSlots.remove(randomIndex); // Remove the slot so we don't use it again

                    // Scale the item amount based on player level and enraged state
                    if (item.getAmount() > 1) {
                        int baseAmount = item.getAmount();
                        double yieldMultiplier = 1.0 + (playerLevel * 0.1); // +10% per level

                        // Bonus for enraged zombies
                        if (isEnraged) {
                            yieldMultiplier += 0.2; // Additional 20% for enraged zombies
                        }

                        int newAmount = (int) Math.ceil(baseAmount * yieldMultiplier);
                        item.setAmount(Math.min(item.getMaxStackSize(), newAmount));
                    }

                    inv.setItem(slot, item);

                    // Add visual flair based on rarity and enraged state
                    switch (table.getName()) {
                        case "Rare", "Epic" -> {
                            // Add glowing effect to the item
                            ItemMeta meta = item.getItemMeta();
                            if (meta != null) {
                                String prefix = isEnraged ? "§c⚡ " : "✦ ";
                                String suffix = isEnraged ? " ⚡§r" : " ✦";
                                meta.setDisplayName(table.getColor() + prefix + meta.getDisplayName() + suffix);

                                List<String> lore = meta.getLore();
                                if (lore == null) lore = new ArrayList<>();

                                String lorePrefix = isEnraged ? "Enraged " : "";
                                lore.add(ChatColor.GRAY + "Level " + playerLevel + " " + lorePrefix + "Zombie Loot");

                                if (isEnraged && random.nextInt(100) < 30) {
                                    // 30% chance to add special lore for enraged zombie items
                                    lore.add(ChatColor.RED + "Still warm with rage");
                                }

                                meta.setLore(lore);
                                item.setItemMeta(meta);
                            }
                        }
                    }
                }
            }
        }
    }

    private void awardZombieHunterExp(Player player, int expAmount) {
        UUID playerId = player.getUniqueId();
        int currentExp = zombieHunterExp.getOrDefault(playerId, 0);
        int currentLevel = zombieHunterLevel.getOrDefault(playerId, 1);

        int newExp = currentExp + expAmount;
        int expNeeded = currentLevel * 100; // Each level requires more exp

        // Level up if enough exp
        if (newExp >= expNeeded) {
            int newLevel = currentLevel + 1;
            zombieHunterLevel.put(playerId, newLevel);
            zombieHunterExp.put(playerId, newExp - expNeeded); // Keep leftover exp

            // Level up celebration
            player.sendMessage("");
            player.sendMessage(ChatColor.RED + "✧ ZOMBIE HUNTER LEVEL UP ✧");
            player.sendMessage(ChatColor.YELLOW + "Your zombie hunter level is now " + ChatColor.GOLD + newLevel);
            player.sendMessage(ChatColor.YELLOW + "You'll find better loot in zombie chests!");
            player.sendMessage("");

            player.playSound(player.getLocation(), Sound.ENTITY_PLAYER_LEVELUP, 1.0f, 1.0f);
            player.getWorld().spawnParticle(Particle.SOUL_FIRE_FLAME, player.getLocation().add(0, 1, 0), 30, 0.5, 0.5, 0.5, 0.1);

            // Give a reward at milestone levels
            if (newLevel % 5 == 0) {
                ItemStack reward = lootTables.get(Math.min(newLevel/5 - 1, lootTables.size()-1)).getRandomItem();
                if (reward != null) {
                    player.getInventory().addItem(reward);
                    player.sendMessage(ChatColor.GOLD + "You received a special reward: " + reward.getItemMeta().getDisplayName());
                }
            }
        } else {
            zombieHunterExp.put(playerId, newExp);
            // Show progress bar occasionally
            if (random.nextInt(10) == 0) {
                showProgressBar(player, newExp, expNeeded);
            }
        }
    }

    private void showProgressBar(Player player, int current, int max) {
        int bars = 20; // Progress bar length
        int filledBars = (int) Math.ceil((double) current / max * bars);

        StringBuilder progressBar = new StringBuilder(ChatColor.RED + "Zombie Hunter: " + ChatColor.DARK_RED);
        for (int i = 0; i < bars; i++) {
            if (i < filledBars) {
                progressBar.append("■");
            } else {
                progressBar.append(ChatColor.GRAY).append("■");
            }
        }

        progressBar.append(" ").append(ChatColor.YELLOW).append(current).append("/").append(max);
        player.sendMessage(progressBar.toString());
    }

    // Helper classes
    private static class ZombieSpecialAttack {
        private final String name;
        private final BiFunction<Zombie, Player, Double> action;
        private final String announcement;
        private final int cooldownSeconds;

        public ZombieSpecialAttack(String name, BiFunction<Zombie, Player, Double> action, String announcement, int cooldownSeconds) {
            this.name = name;
            this.action = action;
            this.announcement = announcement;
            this.cooldownSeconds = cooldownSeconds;
        }

        public String getName() {
            return name;
        }

        public double execute(Zombie zombie, Player player) {
            return action.apply(zombie, player);
        }

        public String getAnnouncement() {
            return announcement;
        }

        public int getCooldownSeconds() {
            return cooldownSeconds;
        }
    }

    private static class LootTable {
        private final String name;
        private final ChatColor color;
        private final int chance;
        private final List<ItemStack> items = new ArrayList<>();
        private final List<Integer> weights = new ArrayList<>();
        private int totalWeight = 0;

        private LootTable(String name, ChatColor color, int chance) {
            this.name = name;
            this.color = color;
            this.chance = chance;
        }

        public void addItem(ItemStack item, int weight) {
            items.add(item);
            weights.add(weight);
            totalWeight += weight;
        }

        public ItemStack getRandomItem() {
            if (items.isEmpty()) return null;

            int roll = new Random().nextInt(totalWeight);
            int currentWeight = 0;

            for (int i = 0; i < items.size(); i++) {
                currentWeight += weights.get(i);
                if (roll < currentWeight) {
                    return items.get(i).clone();
                }
            }

            return items.get(0).clone(); // Fallback
        }

        public String getName() {
            return name;
        }

        public ChatColor getColor() {
            return color;
        }

        public int getChance() {
            return chance;
        }
    }

    @FunctionalInterface
    private interface BiFunction<T, U, R> {
        R apply(T t, U u);
    }
}