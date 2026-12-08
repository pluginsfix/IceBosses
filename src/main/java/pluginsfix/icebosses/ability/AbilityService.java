package pluginsfix.icebosses.ability;

import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.NamespacedKey;
import org.bukkit.Particle;
import org.bukkit.Sound;
import org.bukkit.World;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.persistence.PersistentDataType;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;
import org.bukkit.util.Vector;
import pluginsfix.icebosses.config.MessageService;
import pluginsfix.icebosses.model.ActiveBoss;
import pluginsfix.icebosses.model.BossAbilities;

import java.util.Map;

public final class AbilityService {
    private final NamespacedKey minionKey;
    private final MessageService messages;

    public AbilityService(JavaPlugin plugin, MessageService messages) {
        this.minionKey = new NamespacedKey(plugin, "ice_minion");
        this.messages = messages;
    }

    public void tickAbilities(LivingEntity bossEntity, ActiveBoss activeBoss) {
        long now = System.currentTimeMillis();
        BossAbilities abilities = activeBoss.getDefinition().abilities();
        Location center = bossEntity.getLocation();

        if (abilities.frostNova().enabled()
                && activeBoss.isAbilityReady("frost-nova", now, abilities.frostNova().cooldownSeconds())) {
            triggerFrostNova(bossEntity, activeBoss, abilities.frostNova(), center);
            return;
        }

        if (abilities.iceSpikes().enabled()
                && activeBoss.isAbilityReady("ice-spikes", now, abilities.iceSpikes().cooldownSeconds())) {
            triggerIceSpikes(bossEntity, activeBoss, abilities.iceSpikes(), center);
            return;
        }

        if (abilities.summonMinions().enabled()
                && activeBoss.isAbilityReady("summon-minions", now, abilities.summonMinions().cooldownSeconds())) {
            triggerSummonMinions(bossEntity, activeBoss, abilities.summonMinions(), center);
            return;
        }

        if (abilities.frostShield().enabled()
                && activeBoss.isAbilityReady("frost-shield", now, abilities.frostShield().cooldownSeconds())) {
            triggerFrostShield(bossEntity, activeBoss, abilities.frostShield(), center);
        }
    }

    private void triggerFrostNova(LivingEntity bossEntity, ActiveBoss activeBoss, BossAbilities.FrostNova nova, Location center) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        boolean hitAny = false;
        for (Entity nearby : bossEntity.getNearbyEntities(nova.radius(), nova.radius(), nova.radius())) {
            if (nearby instanceof Player player && !player.isDead()) {
                player.damage(nova.damage(), bossEntity);
                player.addPotionEffect(new PotionEffect(PotionEffectType.SLOWNESS, nova.slownessSeconds() * 20, 1));
                hitAny = true;
            }
        }
        if (hitAny) {
            world.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 1, 0), 40, nova.radius() * 0.4, 0.6, nova.radius() * 0.4, 0.05);
            world.playSound(center, Sound.ENTITY_PLAYER_HURT_FREEZE, 1.5f, 0.8f);
            messages.broadcastNearby(center, 32.0, "abilities.frost-nova", Map.of("boss", activeBoss.getDefinition().displayName()));
        }
    }

    private void triggerIceSpikes(LivingEntity bossEntity, ActiveBoss activeBoss, BossAbilities.IceSpikes spikes, Location center) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        boolean hitAny = false;
        for (Entity nearby : bossEntity.getNearbyEntities(spikes.radius(), spikes.radius(), spikes.radius())) {
            if (nearby instanceof Player player && !player.isDead()) {
                player.damage(spikes.damage(), bossEntity);
                Vector velocity = player.getVelocity();
                player.setVelocity(new Vector(velocity.getX(), spikes.knockup(), velocity.getZ()));
                hitAny = true;
            }
        }
        if (hitAny) {
            world.spawnParticle(Particle.BLOCK, center.clone().add(0, 0.5, 0), 50, spikes.radius() * 0.4, 0.5, spikes.radius() * 0.4, Material.PACKED_ICE.createBlockData());
            world.playSound(center, Sound.BLOCK_GLASS_BREAK, 1.5f, 0.7f);
            messages.broadcastNearby(center, 32.0, "abilities.ice-spikes", Map.of("boss", activeBoss.getDefinition().displayName()));
        }
    }

    private void triggerSummonMinions(LivingEntity bossEntity, ActiveBoss activeBoss, BossAbilities.SummonMinions minions, Location center) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        boolean hasPlayers = bossEntity.getNearbyEntities(20.0, 12.0, 20.0).stream().anyMatch(e -> e instanceof Player);
        if (!hasPlayers) {
            return;
        }
        for (int i = 0; i < minions.count(); i++) {
            double offsetX = (i % 2 == 0 ? 1.5 : -1.5);
            double offsetZ = (i < 2 ? 1.5 : -1.5);
            Location spawnLoc = center.clone().add(offsetX, 0, offsetZ);
            Entity entity = world.spawnEntity(spawnLoc, minions.entityType());
            entity.getPersistentDataContainer().set(minionKey, PersistentDataType.BYTE, (byte) 1);
        }
        world.playSound(center, Sound.ENTITY_EVOKER_PREPARE_SUMMON, 1.2f, 1.1f);
        messages.broadcastNearby(center, 32.0, "abilities.summon-minions", Map.of("boss", activeBoss.getDefinition().displayName()));
    }

    private void triggerFrostShield(LivingEntity bossEntity, ActiveBoss activeBoss, BossAbilities.FrostShield shield, Location center) {
        World world = center.getWorld();
        if (world == null) {
            return;
        }
        bossEntity.addPotionEffect(new PotionEffect(PotionEffectType.RESISTANCE, shield.durationSeconds() * 20, 1));
        world.spawnParticle(Particle.SNOWFLAKE, center.clone().add(0, 1.2, 0), 30, 0.8, 1.0, 0.8, 0.02);
        world.playSound(center, Sound.BLOCK_AMETHYST_BLOCK_CHIME, 1.4f, 0.9f);
        messages.broadcastNearby(center, 32.0, "abilities.frost-shield", Map.of("boss", activeBoss.getDefinition().displayName()));
    }
}
