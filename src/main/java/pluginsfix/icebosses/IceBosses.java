package pluginsfix.icebosses;

import org.bukkit.command.PluginCommand;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.plugin.java.JavaPlugin;
import pluginsfix.icebosses.ability.AbilityService;
import pluginsfix.icebosses.command.IceBossesCommand;
import pluginsfix.icebosses.config.ConfigManager;
import pluginsfix.icebosses.config.MessageService;
import pluginsfix.icebosses.listener.BossListener;
import pluginsfix.icebosses.service.BossService;

public final class IceBosses extends JavaPlugin {
    private BossService bossService;

    @Override
    public void onEnable() {
        ConfigManager configManager = new ConfigManager(this);
        YamlConfiguration messagesConfig = configManager.loadAll();

        MessageService messageService = new MessageService(messagesConfig);
        AbilityService abilityService = new AbilityService(this, messageService);
        bossService = new BossService(this, configManager, messageService, abilityService);
        bossService.startAutoSpawnTask();

        getServer().getPluginManager().registerEvents(new BossListener(configManager, bossService), this);

        PluginCommand command = getCommand("icebosses");
        if (command != null) {
            IceBossesCommand executor = new IceBossesCommand(configManager, messageService, bossService);
            command.setExecutor(executor);
            command.setTabCompleter(executor);
        }
    }

    @Override
    public void onDisable() {
        if (bossService != null) {
            bossService.shutdown();
        }
    }
}
