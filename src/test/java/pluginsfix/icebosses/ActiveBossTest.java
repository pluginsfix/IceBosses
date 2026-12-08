package pluginsfix.icebosses;

import net.kyori.adventure.bossbar.BossBar;
import net.kyori.adventure.text.Component;
import org.bukkit.entity.EntityType;
import org.junit.jupiter.api.Test;
import pluginsfix.icebosses.model.ActiveBoss;
import pluginsfix.icebosses.model.BossAbilities;
import pluginsfix.icebosses.model.BossDefinition;

import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class ActiveBossTest {

    private BossDefinition sampleDefinition() {
        BossAbilities abilities = new BossAbilities(
                new BossAbilities.FrostNova(true, 10, 5.0, 4.0, 3),
                new BossAbilities.IceSpikes(false, 15, 6.0, 5.0, 0.5),
                new BossAbilities.SummonMinions(false, 20, 2, EntityType.STRAY),
                new BossAbilities.FrostShield(false, 25, 4)
        );
        return new BossDefinition(
                "frost_king",
                "Frost King",
                EntityType.STRAY,
                500.0,
                14.0,
                0.28,
                12.0,
                "Frost King",
                BossBar.Color.BLUE,
                BossBar.Overlay.NOTCHED_10,
                1800,
                600,
                true,
                true,
                Map.of(),
                abilities,
                List.of(),
                List.of()
        );
    }

    @Test
    void tracksAndSortsTopDamagers() {
        BossBar bar = BossBar.bossBar(Component.text("Test"), 1.0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        ActiveBoss boss = new ActiveBoss(UUID.randomUUID(), sampleDefinition(), null, bar, System.currentTimeMillis());

        UUID p1 = UUID.randomUUID();
        UUID p2 = UUID.randomUUID();
        UUID p3 = UUID.randomUUID();

        boss.addDamage(p1, 50.0);
        boss.addDamage(p2, 120.0);
        boss.addDamage(p1, 30.0);
        boss.addDamage(p3, 95.0);
        boss.addDamage(p3, -10.0);

        List<Map.Entry<UUID, Double>> top = boss.getTopDamagers(2);
        assertThat(top).hasSize(2);
        assertThat(top.get(0).getKey()).isEqualTo(p2);
        assertThat(top.get(0).getValue()).isEqualTo(120.0);
        assertThat(top.get(1).getKey()).isEqualTo(p3);
        assertThat(top.get(1).getValue()).isEqualTo(95.0);
    }

    @Test
    void enforcesAbilityCooldowns() {
        BossBar bar = BossBar.bossBar(Component.text("Test"), 1.0f, BossBar.Color.BLUE, BossBar.Overlay.PROGRESS);
        ActiveBoss boss = new ActiveBoss(UUID.randomUUID(), sampleDefinition(), null, bar, 1000L);

        assertThat(boss.isAbilityReady("frost-nova", 1000L, 10)).isTrue();
        assertThat(boss.isAbilityReady("frost-nova", 5000L, 10)).isFalse();
        assertThat(boss.isAbilityReady("frost-nova", 11000L, 10)).isTrue();
    }
}
