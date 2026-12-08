package pluginsfix.icebosses.model;

import net.kyori.adventure.bossbar.BossBar;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

public final class ActiveBoss {
    private final UUID entityId;
    private final BossDefinition definition;
    private final SpawnPoint spawnPoint;
    private final BossBar bossBar;
    private final long spawnedAtMillis;
    private final Map<UUID, Double> damageByPlayer = new ConcurrentHashMap<>();
    private final Map<String, Long> abilityCooldowns = new ConcurrentHashMap<>();

    public ActiveBoss(UUID entityId, BossDefinition definition, SpawnPoint spawnPoint, BossBar bossBar, long spawnedAtMillis) {
        this.entityId = entityId;
        this.definition = definition;
        this.spawnPoint = spawnPoint;
        this.bossBar = bossBar;
        this.spawnedAtMillis = spawnedAtMillis;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public BossDefinition getDefinition() {
        return definition;
    }

    public SpawnPoint getSpawnPoint() {
        return spawnPoint;
    }

    public BossBar getBossBar() {
        return bossBar;
    }

    public long getSpawnedAtMillis() {
        return spawnedAtMillis;
    }

    public void addDamage(UUID playerId, double damage) {
        if (damage <= 0) {
            return;
        }
        damageByPlayer.merge(playerId, damage, Double::sum);
    }

    public List<Map.Entry<UUID, Double>> getTopDamagers(int limit) {
        return damageByPlayer.entrySet().stream()
                .sorted(Map.Entry.<UUID, Double>comparingByValue(Comparator.reverseOrder()))
                .limit(limit)
                .toList();
    }

    public boolean isAbilityReady(String abilityKey, long nowMillis, int cooldownSeconds) {
        Long nextAvailable = abilityCooldowns.get(abilityKey);
        if (nextAvailable == null || nowMillis >= nextAvailable) {
            abilityCooldowns.put(abilityKey, nowMillis + cooldownSeconds * 1000L);
            return true;
        }
        return false;
    }
}
