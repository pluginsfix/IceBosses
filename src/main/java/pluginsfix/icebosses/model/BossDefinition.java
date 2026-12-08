package pluginsfix.icebosses.model;

import net.kyori.adventure.bossbar.BossBar;
import org.bukkit.Material;
import org.bukkit.entity.EntityType;

import java.util.List;
import java.util.Map;

public record BossDefinition(
        String id,
        String displayName,
        EntityType entityType,
        double maxHealth,
        double damage,
        double speed,
        double armor,
        String bossBarTitle,
        BossBar.Color bossBarColor,
        BossBar.Overlay bossBarOverlay,
        int spawnIntervalSeconds,
        int despawnSeconds,
        boolean announceSpawn,
        boolean announceDeath,
        Map<String, Material> equipment,
        BossAbilities abilities,
        List<BossDrop> drops,
        List<String> rewardCommands
) {
}
