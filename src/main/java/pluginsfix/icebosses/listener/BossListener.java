package pluginsfix.icebosses.listener;

import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.entity.Projectile;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.CreatureSpawnEvent;
import org.bukkit.event.entity.EntityCombustEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDeathEvent;
import org.bukkit.event.entity.EntityTransformEvent;
import org.bukkit.event.entity.PlayerLeashEntityEvent;
import org.bukkit.event.player.PlayerInteractEntityEvent;
import org.bukkit.event.vehicle.VehicleEnterEvent;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import pluginsfix.icebosses.config.ConfigManager;
import pluginsfix.icebosses.model.ActiveBoss;
import pluginsfix.icebosses.service.BossService;

public final class BossListener implements Listener {
    private final ConfigManager configManager;
    private final BossService bossService;

    public BossListener(ConfigManager configManager, BossService bossService) {
        this.configManager = configManager;
        this.bossService = bossService;
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onBossSpawn(CreatureSpawnEvent event) {
        if (bossService.isBoss(event.getEntity())) {
            event.setCancelled(false);
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void onBossDamaged(EntityDamageByEntityEvent event) {
        ActiveBoss activeBoss = bossService.getActiveBoss(event.getEntity().getUniqueId());
        if (activeBoss == null) {
            return;
        }
        Player attacker = resolvePlayerAttacker(event.getDamager());
        if (attacker != null) {
            activeBoss.addDamage(attacker.getUniqueId(), event.getFinalDamage());
        }
        if (event.getEntity() instanceof LivingEntity living) {
            bossService.updateBossBar(living, activeBoss);
        }
    }

    @EventHandler(priority = EventPriority.HIGH)
    public void onBossDeath(EntityDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (!bossService.isBoss(entity)) {
            return;
        }
        event.getDrops().clear();
        event.setDroppedExp(0);
        bossService.handleBossDeath(entity, entity.getKiller());
    }

    @EventHandler(ignoreCancelled = true)
    public void onBossCombust(EntityCombustEvent event) {
        if (!configManager.isPreventSunBurn()) {
            return;
        }
        if (bossService.isBoss(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onNameTagUse(PlayerInteractEntityEvent event) {
        if (!configManager.isPreventNameTag()) {
            return;
        }
        if (!bossService.isBoss(event.getRightClicked())) {
            return;
        }
        ItemStack item = event.getPlayer().getInventory().getItem(event.getHand());
        if (item.getType() == Material.NAME_TAG) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onVehicleEnter(VehicleEnterEvent event) {
        if (bossService.isBoss(event.getEntered())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onLeash(PlayerLeashEntityEvent event) {
        if (bossService.isBoss(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    @EventHandler(ignoreCancelled = true)
    public void onTransform(EntityTransformEvent event) {
        if (bossService.isBoss(event.getEntity())) {
            event.setCancelled(true);
        }
    }

    private Player resolvePlayerAttacker(Entity damager) {
        if (damager instanceof Player player) {
            return player;
        }
        if (damager instanceof Projectile projectile && projectile.getShooter() instanceof Player player) {
            return player;
        }
        return null;
    }
}
