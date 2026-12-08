package pluginsfix.icebosses.config;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.EntityType;
import org.bukkit.plugin.java.JavaPlugin;
import pluginsfix.icebosses.model.BossAbilities;
import pluginsfix.icebosses.model.BossDefinition;
import pluginsfix.icebosses.model.BossDrop;
import pluginsfix.icebosses.model.SpawnPoint;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.logging.Level;

public final class ConfigManager {
    private final JavaPlugin plugin;
    private final Map<String, BossDefinition> bosses = new LinkedHashMap<>();
    private final Map<String, SpawnPoint> spawnPoints = new LinkedHashMap<>();

    private double bossBarRadius;
    private int autoSpawnCheckSeconds;
    private int topDamagersLimit;
    private boolean preventNameTag;
    private boolean preventSunBurn;

    private File spawnsFile;
    private YamlConfiguration spawnsConfig;

    public ConfigManager(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public YamlConfiguration loadAll() {
        plugin.saveDefaultConfig();
        plugin.reloadConfig();
        FileConfiguration config = plugin.getConfig();

        File messagesFile = new File(plugin.getDataFolder(), "messages.yml");
        if (!messagesFile.exists()) {
            plugin.saveResource("messages.yml", false);
        }
        YamlConfiguration messages = YamlConfiguration.loadConfiguration(messagesFile);

        spawnsFile = new File(plugin.getDataFolder(), "spawns.yml");
        if (!spawnsFile.exists()) {
            try {
                if (spawnsFile.getParentFile() != null) {
                    spawnsFile.getParentFile().mkdirs();
                }
                spawnsFile.createNewFile();
            } catch (IOException exception) {
                plugin.getLogger().log(Level.SEVERE, "Failed to create spawns.yml", exception);
            }
        }
        spawnsConfig = YamlConfiguration.loadConfiguration(spawnsFile);

        loadSettings(config);
        loadBosses(config);
        loadSpawnPoints();
        return messages;
    }

    private void loadSettings(FileConfiguration config) {
        bossBarRadius = config.getDouble("settings.bossbar-radius", 48.0);
        autoSpawnCheckSeconds = Math.max(1, config.getInt("settings.auto-spawn-check-seconds", 10));
        topDamagersLimit = Math.max(1, config.getInt("settings.top-damagers-limit", 3));
        preventNameTag = config.getBoolean("settings.prevent-nametag", true);
        preventSunBurn = config.getBoolean("settings.prevent-sun-burn", true);
    }

    private void loadBosses(FileConfiguration config) {
        bosses.clear();
        ConfigurationSection section = config.getConfigurationSection("bosses");
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection bossSec = section.getConfigurationSection(id);
            if (bossSec == null) {
                continue;
            }
            EntityType entityType = parseEnum(EntityType.class, bossSec.getString("entity-type", "STRAY"), EntityType.STRAY);
            BossBar.Color barColor = parseEnum(BossBar.Color.class, bossSec.getString("bossbar.color", "BLUE"), BossBar.Color.BLUE);
            BossBar.Overlay barOverlay = parseEnum(BossBar.Overlay.class, bossSec.getString("bossbar.style", "NOTCHED_10"), BossBar.Overlay.NOTCHED_10);

            Map<String, Material> equipment = new HashMap<>();
            ConfigurationSection equipSec = bossSec.getConfigurationSection("equipment");
            if (equipSec != null) {
                for (String slot : equipSec.getKeys(false)) {
                    String matName = equipSec.getString(slot);
                    if (matName != null && !matName.isEmpty()) {
                        Material material = Material.matchMaterial(matName);
                        if (material != null) {
                            equipment.put(slot, material);
                        }
                    }
                }
            }

            BossAbilities abilities = loadAbilities(bossSec.getConfigurationSection("abilities"));
            List<BossDrop> drops = loadDrops(bossSec.getMapList("drops"));

            BossDefinition definition = new BossDefinition(
                    id,
                    bossSec.getString("display-name", id),
                    entityType,
                    bossSec.getDouble("max-health", 500.0),
                    bossSec.getDouble("damage", 12.0),
                    bossSec.getDouble("speed", 0.28),
                    bossSec.getDouble("armor", 10.0),
                    bossSec.getString("bossbar.title", id),
                    barColor,
                    barOverlay,
                    bossSec.getInt("spawn-interval-seconds", 1800),
                    bossSec.getInt("despawn-seconds", 600),
                    bossSec.getBoolean("announce-spawn", true),
                    bossSec.getBoolean("announce-death", true),
                    equipment,
                    abilities,
                    drops,
                    bossSec.getStringList("reward-commands")
            );
            bosses.put(id.toLowerCase(), definition);
        }
    }

    private BossAbilities loadAbilities(ConfigurationSection section) {
        if (section == null) {
            return new BossAbilities(
                    new BossAbilities.FrostNova(false, 15, 6.0, 5.0, 3),
                    new BossAbilities.IceSpikes(false, 20, 7.0, 7.0, 0.7),
                    new BossAbilities.SummonMinions(false, 30, 2, EntityType.STRAY),
                    new BossAbilities.FrostShield(false, 30, 5)
            );
        }
        BossAbilities.FrostNova nova = new BossAbilities.FrostNova(
                section.getBoolean("frost-nova.enabled", false),
                section.getInt("frost-nova.cooldown-seconds", 15),
                section.getDouble("frost-nova.radius", 6.0),
                section.getDouble("frost-nova.damage", 5.0),
                section.getInt("frost-nova.slowness-seconds", 3)
        );
        BossAbilities.IceSpikes spikes = new BossAbilities.IceSpikes(
                section.getBoolean("ice-spikes.enabled", false),
                section.getInt("ice-spikes.cooldown-seconds", 20),
                section.getDouble("ice-spikes.radius", 7.0),
                section.getDouble("ice-spikes.damage", 7.0),
                section.getDouble("ice-spikes.knockup", 0.7)
        );
        BossAbilities.SummonMinions minions = new BossAbilities.SummonMinions(
                section.getBoolean("summon-minions.enabled", false),
                section.getInt("summon-minions.cooldown-seconds", 30),
                section.getInt("summon-minions.count", 2),
                parseEnum(EntityType.class, section.getString("summon-minions.entity-type", "STRAY"), EntityType.STRAY)
        );
        BossAbilities.FrostShield shield = new BossAbilities.FrostShield(
                section.getBoolean("frost-shield.enabled", false),
                section.getInt("frost-shield.cooldown-seconds", 30),
                section.getInt("frost-shield.duration-seconds", 5)
        );
        return new BossAbilities(nova, spikes, minions, shield);
    }

    private List<BossDrop> loadDrops(List<Map<?, ?>> rawDrops) {
        List<BossDrop> drops = new ArrayList<>();
        for (Map<?, ?> entry : rawDrops) {
            Object matObj = entry.get("material");
            if (matObj == null) {
                continue;
            }
            Material material = Material.matchMaterial(String.valueOf(matObj));
            if (material == null) {
                continue;
            }
            int amount = entry.get("amount") instanceof Number num ? num.intValue() : 1;
            double chance = entry.get("chance") instanceof Number num ? num.doubleValue() : 1.0;
            drops.add(new BossDrop(material, Math.max(1, amount), Math.max(0.0, Math.min(1.0, chance))));
        }
        return drops;
    }

    private void loadSpawnPoints() {
        spawnPoints.clear();
        ConfigurationSection section = spawnsConfig.getConfigurationSection("spawns");
        if (section == null) {
            return;
        }
        for (String id : section.getKeys(false)) {
            ConfigurationSection sp = section.getConfigurationSection(id);
            if (sp == null) {
                continue;
            }
            SpawnPoint spawnPoint = new SpawnPoint(
                    id,
                    sp.getString("world", "world"),
                    sp.getDouble("x"),
                    sp.getDouble("y"),
                    sp.getDouble("z"),
                    (float) sp.getDouble("yaw"),
                    (float) sp.getDouble("pitch"),
                    sp.getString("boss-id", "")
            );
            spawnPoints.put(id.toLowerCase(), spawnPoint);
        }
    }

    public void saveSpawnPoint(SpawnPoint spawnPoint) {
        spawnPoints.put(spawnPoint.id().toLowerCase(), spawnPoint);
        String base = "spawns." + spawnPoint.id();
        spawnsConfig.set(base + ".world", spawnPoint.worldName());
        spawnsConfig.set(base + ".x", spawnPoint.x());
        spawnsConfig.set(base + ".y", spawnPoint.y());
        spawnsConfig.set(base + ".z", spawnPoint.z());
        spawnsConfig.set(base + ".yaw", spawnPoint.yaw());
        spawnsConfig.set(base + ".pitch", spawnPoint.pitch());
        spawnsConfig.set(base + ".boss-id", spawnPoint.bossId());
        saveSpawnsFile();
    }

    public boolean deleteSpawnPoint(String id) {
        SpawnPoint removed = spawnPoints.remove(id.toLowerCase());
        if (removed == null) {
            return false;
        }
        spawnsConfig.set("spawns." + removed.id(), null);
        saveSpawnsFile();
        return true;
    }

    private void saveSpawnsFile() {
        try {
            spawnsConfig.save(spawnsFile);
        } catch (IOException exception) {
            plugin.getLogger().log(Level.SEVERE, "Failed to save spawns.yml", exception);
        }
    }

    private <E extends Enum<E>> E parseEnum(Class<E> enumClass, String value, E fallback) {
        if (value == null) {
            return fallback;
        }
        try {
            return Enum.valueOf(enumClass, value.toUpperCase());
        } catch (IllegalArgumentException exception) {
            return fallback;
        }
    }

    public BossDefinition getBoss(String id) {
        return bosses.get(id.toLowerCase());
    }

    public Map<String, BossDefinition> getBosses() {
        return Collections.unmodifiableMap(bosses);
    }

    public SpawnPoint getSpawnPoint(String id) {
        return spawnPoints.get(id.toLowerCase());
    }

    public Map<String, SpawnPoint> getSpawnPoints() {
        return Collections.unmodifiableMap(spawnPoints);
    }

    public double getBossBarRadius() {
        return bossBarRadius;
    }

    public int getAutoSpawnCheckSeconds() {
        return autoSpawnCheckSeconds;
    }

    public int getTopDamagersLimit() {
        return topDamagersLimit;
    }

    public boolean isPreventNameTag() {
        return preventNameTag;
    }

    public boolean isPreventSunBurn() {
        return preventSunBurn;
    }
}
