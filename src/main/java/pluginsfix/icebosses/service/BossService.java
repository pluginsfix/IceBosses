package pluginsfix.icebosses.service;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.World;
import org.bukkit.attribute.Attribute;
import org.bukkit.attribute.AttributeInstance;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.EntityEquipment;
import org.bukkit.inventory.ItemStack;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import pluginsfix.icebosses.ability.AbilityService;
import pluginsfix.icebosses.config.ConfigManager;
import pluginsfix.icebosses.config.MessageService;
import pluginsfix.icebosses.model.ActiveBoss;
import pluginsfix.icebosses.model.BossDefinition;
import pluginsfix.icebosses.model.BossDrop;
import pluginsfix.icebosses.model.SpawnPoint;

import java.text.DecimalFormat;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ThreadLocalRandom;

public final class BossService {
    private static final DecimalFormat HP_FORMAT = new DecimalFormat("0.#");

    private final JavaPlugin plugin;
    private final ConfigManager configManager;
    private final MessageService messages;
    private final AbilityService abilityService;
    private final NamespacedKey bossKey;

    private final Map<UUID, ActiveBoss> activeBosses = new ConcurrentHashMap<>();
    private final Map<String, Long> lastSpawnByPoint = new ConcurrentHashMap<>();
    private final Set<String> pendingSpawns = ConcurrentHashMap.newKeySet();
    private ScheduledTask autoSpawnTask;

    public BossService(JavaPlugin plugin, ConfigManager configManager, MessageService messages, AbilityService abilityService) {
        this.plugin = plugin;
        this.configManager = configManager;
        this.messages = messages;
        this.abilityService = abilityService;
        this.bossKey = new NamespacedKey(plugin, "ice_boss_id");
    }

    public void startAutoSpawnTask() {
        if (autoSpawnTask != null) {
            autoSpawnTask.cancel();
        }
        long periodTicks = configManager.getAutoSpawnCheckSeconds() * 20L;
        autoSpawnTask = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> checkAutoSpawns(), periodTicks, periodTicks);
    }

    public void reload() {
        startAutoSpawnTask();
    }

    public void shutdown() {
        if (autoSpawnTask != null) {
            autoSpawnTask.cancel();
            autoSpawnTask = null;
        }
        for (ActiveBoss active : activeBosses.values()) {
            clearBossBar(active.getBossBar());
        }
        activeBosses.clear();
    }

    private void checkAutoSpawns() {
        long now = System.currentTimeMillis();
        for (SpawnPoint spawnPoint : configManager.getSpawnPoints().values()) {
            String key = spawnPoint.id().toLowerCase();
            BossDefinition definition = configManager.getBoss(spawnPoint.bossId());
            if (definition == null) {
                continue;
            }
            if (pendingSpawns.contains(key) || hasActiveBossAt(spawnPoint.id())) {
                continue;
            }
            long lastSpawn = lastSpawnByPoint.getOrDefault(key, 0L);
            if (now - lastSpawn >= definition.spawnIntervalSeconds() * 1000L) {
                Location location = spawnPoint.toLocation();
                if (location != null) {
                    lastSpawnByPoint.put(key, now);
                    spawnBoss(definition, location, spawnPoint);
                }
            }
        }
    }

    private boolean hasActiveBossAt(String spawnPointId) {
        for (ActiveBoss active : activeBosses.values()) {
            if (active.getSpawnPoint() != null && active.getSpawnPoint().id().equalsIgnoreCase(spawnPointId)) {
                return true;
            }
        }
        return false;
    }

    public void spawnBoss(BossDefinition definition, Location location, SpawnPoint spawnPoint) {
        String spawnKey = spawnPoint != null ? spawnPoint.id().toLowerCase() : null;
        if (spawnKey != null && !pendingSpawns.add(spawnKey)) {
            return;
        }
        Bukkit.getRegionScheduler().execute(plugin, location, () -> {
            try {
                World world = location.getWorld();
                if (world == null) {
                    return;
                }
                if (spawnPoint != null && hasExistingBossNearby(location)) {
                    return;
                }
                Entity entity = world.spawnEntity(location, definition.entityType(), org.bukkit.event.entity.CreatureSpawnEvent.SpawnReason.CUSTOM, spawned -> {
                    spawned.getPersistentDataContainer().set(bossKey, PersistentDataType.STRING, definition.id());
                });
                if (!(entity instanceof LivingEntity living) || !living.isValid()) {
                    if (entity.isValid()) {
                        entity.remove();
                    }
                    plugin.getLogger().warning("Failed to spawn boss " + definition.id() + " at " + world.getName() + " (spawn cancelled or peaceful difficulty)");
                    return;
                }

                living.customName(messages.parse(definition.displayName()));
                living.setCustomNameVisible(true);
                living.setRemoveWhenFarAway(false);
                living.setPersistent(true);

                applyAttributes(living, definition);
                applyEquipment(living, definition);

                BossBar bossBar = BossBar.bossBar(
                        formatBossBarTitle(definition, definition.maxHealth()),
                        1.0f,
                        definition.bossBarColor(),
                        definition.bossBarOverlay()
                );

                ActiveBoss activeBoss = new ActiveBoss(living.getUniqueId(), definition, spawnPoint, bossBar, System.currentTimeMillis());
                activeBosses.put(living.getUniqueId(), activeBoss);
                updateBossBar(living, activeBoss);

                if (spawnKey != null) {
                    lastSpawnByPoint.put(spawnKey, System.currentTimeMillis());
                }

                living.getScheduler().runAtFixedRate(plugin, task -> tickBoss(living, activeBoss, task), null, 20L, 20L);

                if (definition.announceSpawn()) {
                    messages.broadcast("broadcast.boss-spawned", Map.of(
                            "boss", definition.displayName(),
                            "world", world.getName(),
                            "x", String.valueOf(location.getBlockX()),
                            "y", String.valueOf(location.getBlockY()),
                            "z", String.valueOf(location.getBlockZ())
                    ));
                }
            } finally {
                if (spawnKey != null) {
                    pendingSpawns.remove(spawnKey);
                }
            }
        });
    }

    private boolean hasExistingBossNearby(Location location) {
        World world = location.getWorld();
        if (world == null) {
            return false;
        }
        for (Entity nearby : world.getNearbyEntities(location, 48.0, 48.0, 48.0)) {
            if (isBoss(nearby) && nearby.isValid() && !nearby.isDead()) {
                return true;
            }
        }
        return false;
    }

    private void tickBoss(LivingEntity living, ActiveBoss activeBoss, ScheduledTask task) {
        if (!living.isValid() || living.isDead() || !activeBosses.containsKey(living.getUniqueId())) {
            clearBossBar(activeBoss.getBossBar());
            activeBosses.remove(living.getUniqueId());
            task.cancel();
            return;
        }

        BossDefinition def = activeBoss.getDefinition();
        long elapsedSeconds = (System.currentTimeMillis() - activeBoss.getSpawnedAtMillis()) / 1000L;
        if (def.despawnSeconds() > 0 && elapsedSeconds >= def.despawnSeconds()) {
            activeBosses.remove(living.getUniqueId());
            clearBossBar(activeBoss.getBossBar());
            if (activeBoss.getSpawnPoint() != null) {
                lastSpawnByPoint.put(activeBoss.getSpawnPoint().id().toLowerCase(), System.currentTimeMillis());
            }
            living.remove();
            task.cancel();
            messages.broadcast("broadcast.boss-despawned", Map.of("boss", def.displayName()));
            return;
        }

        updateBossBar(living, activeBoss);
        abilityService.tickAbilities(living, activeBoss);
    }

    public void updateBossBar(LivingEntity living, ActiveBoss activeBoss) {
        double maxHp = getMaxHealth(living, activeBoss.getDefinition());
        double hp = Math.max(0.0, living.getHealth());
        float progress = (float) Math.max(0.0, Math.min(1.0, hp / maxHp));

        BossBar bar = activeBoss.getBossBar();
        bar.name(formatBossBarTitle(activeBoss.getDefinition(), hp));
        bar.progress(progress);

        double radiusSquared = configManager.getBossBarRadius() * configManager.getBossBarRadius();
        Location bossLoc = living.getLocation();
        Set<UUID> shouldSee = new HashSet<>();

        for (Player player : Bukkit.getOnlinePlayers()) {
            if (player.getWorld().equals(bossLoc.getWorld()) && player.getLocation().distanceSquared(bossLoc) <= radiusSquared) {
                shouldSee.add(player.getUniqueId());
                player.showBossBar(bar);
            } else {
                player.hideBossBar(bar);
            }
        }
    }

    public void handleBossDeath(LivingEntity entity, Player killer) {
        ActiveBoss activeBoss = activeBosses.remove(entity.getUniqueId());
        if (activeBoss == null) {
            return;
        }
        clearBossBar(activeBoss.getBossBar());
        if (activeBoss.getSpawnPoint() != null) {
            lastSpawnByPoint.put(activeBoss.getSpawnPoint().id().toLowerCase(), System.currentTimeMillis());
        }

        BossDefinition def = activeBoss.getDefinition();
        Location deathLoc = entity.getLocation();
        World world = deathLoc.getWorld();
        if (world != null) {
            for (BossDrop drop : def.drops()) {
                if (ThreadLocalRandom.current().nextDouble() <= drop.chance()) {
                    world.dropItemNaturally(deathLoc, new ItemStack(drop.material(), drop.amount()));
                }
            }
        }

        if (killer != null && !def.rewardCommands().isEmpty()) {
            Bukkit.getGlobalRegionScheduler().execute(plugin, () -> {
                for (String cmd : def.rewardCommands()) {
                    String parsed = cmd.replace("{player}", killer.getName());
                    Bukkit.dispatchCommand(Bukkit.getConsoleSender(), parsed);
                }
            });
        }

        if (def.announceDeath()) {
            String killerName = killer != null ? killer.getName() : "-";
            messages.broadcast("broadcast.boss-killed", Map.of(
                    "boss", def.displayName(),
                    "killer", killerName
            ));
            List<Map.Entry<UUID, Double>> top = activeBoss.getTopDamagers(configManager.getTopDamagersLimit());
            if (!top.isEmpty()) {
                messages.broadcast("broadcast.boss-top-header", Map.of());
                int rank = 1;
                for (Map.Entry<UUID, Double> entry : top) {
                    String playerName = Bukkit.getOfflinePlayer(entry.getKey()).getName();
                    if (playerName == null) {
                        playerName = entry.getKey().toString();
                    }
                    messages.broadcast("broadcast.boss-top-entry", Map.of(
                            "rank", String.valueOf(rank++),
                            "player", playerName,
                            "damage", HP_FORMAT.format(entry.getValue())
                    ));
                }
            }
        }
    }

    public int killBosses(String targetBossId) {
        int count = 0;
        boolean killAll = targetBossId.equalsIgnoreCase("all");
        for (Map.Entry<UUID, ActiveBoss> entry : List.copyOf(activeBosses.entrySet())) {
            ActiveBoss active = entry.getValue();
            if (!killAll && !active.getDefinition().id().equalsIgnoreCase(targetBossId)) {
                continue;
            }
            activeBosses.remove(entry.getKey());
            clearBossBar(active.getBossBar());
            Entity entity = Bukkit.getEntity(entry.getKey());
            if (entity != null) {
                entity.getScheduler().execute(plugin, entity::remove, null, 1L);
            }
            count++;
        }
        return count;
    }

    public ActiveBoss getActiveBoss(UUID entityId) {
        return activeBosses.get(entityId);
    }

    public boolean isBoss(Entity entity) {
        return entity != null && entity.getPersistentDataContainer().has(bossKey, PersistentDataType.STRING);
    }

    private void clearBossBar(BossBar bar) {
        for (Player player : Bukkit.getOnlinePlayers()) {
            player.hideBossBar(bar);
        }
    }

    private net.kyori.adventure.text.Component formatBossBarTitle(BossDefinition def, double hp) {
        String raw = def.bossBarTitle()
                .replace("{hp}", HP_FORMAT.format(hp))
                .replace("{max_hp}", HP_FORMAT.format(def.maxHealth()));
        return messages.parse(raw);
    }

    private double getMaxHealth(LivingEntity living, BossDefinition def) {
        AttributeInstance attr = living.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        return attr != null ? attr.getValue() : def.maxHealth();
    }

    private void applyAttributes(LivingEntity living, BossDefinition def) {
        AttributeInstance maxHealth = living.getAttribute(Attribute.GENERIC_MAX_HEALTH);
        if (maxHealth != null) {
            maxHealth.setBaseValue(def.maxHealth());
            living.setHealth(def.maxHealth());
        }
        AttributeInstance damage = living.getAttribute(Attribute.GENERIC_ATTACK_DAMAGE);
        if (damage != null) {
            damage.setBaseValue(def.damage());
        }
        AttributeInstance speed = living.getAttribute(Attribute.GENERIC_MOVEMENT_SPEED);
        if (speed != null) {
            speed.setBaseValue(def.speed());
        }
        AttributeInstance armor = living.getAttribute(Attribute.GENERIC_ARMOR);
        if (armor != null) {
            armor.setBaseValue(def.armor());
        }
    }

    private void applyEquipment(LivingEntity living, BossDefinition def) {
        EntityEquipment eq = living.getEquipment();
        if (eq == null) {
            return;
        }
        setEquip(eq, "helmet", def.equipment().get("helmet"));
        setEquip(eq, "chestplate", def.equipment().get("chestplate"));
        setEquip(eq, "leggings", def.equipment().get("leggings"));
        setEquip(eq, "boots", def.equipment().get("boots"));
        setEquip(eq, "main-hand", def.equipment().get("main-hand"));
        setEquip(eq, "off-hand", def.equipment().get("off-hand"));
    }

    private void setEquip(EntityEquipment eq, String slot, Material material) {
        if (material == null) {
            return;
        }
        ItemStack item = new ItemStack(material);
        switch (slot) {
            case "helmet" -> {
                eq.setHelmet(item);
                eq.setHelmetDropChance(0.0f);
            }
            case "chestplate" -> {
                eq.setChestplate(item);
                eq.setChestplateDropChance(0.0f);
            }
            case "leggings" -> {
                eq.setLeggings(item);
                eq.setLeggingsDropChance(0.0f);
            }
            case "boots" -> {
                eq.setBoots(item);
                eq.setBootsDropChance(0.0f);
            }
            case "main-hand" -> {
                eq.setItemInMainHand(item);
                eq.setItemInMainHandDropChance(0.0f);
            }
            case "off-hand" -> {
                eq.setItemInOffHand(item);
                eq.setItemInOffHandDropChance(0.0f);
            }
            default -> {
            }
        }
    }
}
