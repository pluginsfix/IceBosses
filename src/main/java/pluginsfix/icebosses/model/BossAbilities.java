package pluginsfix.icebosses.model;

import org.bukkit.entity.EntityType;

public record BossAbilities(
        FrostNova frostNova,
        IceSpikes iceSpikes,
        SummonMinions summonMinions,
        FrostShield frostShield
) {
    public record FrostNova(boolean enabled, int cooldownSeconds, double radius, double damage, int slownessSeconds) {
    }

    public record IceSpikes(boolean enabled, int cooldownSeconds, double radius, double damage, double knockup) {
    }

    public record SummonMinions(boolean enabled, int cooldownSeconds, int count, EntityType entityType) {
    }

    public record FrostShield(boolean enabled, int cooldownSeconds, int durationSeconds) {
    }
}
