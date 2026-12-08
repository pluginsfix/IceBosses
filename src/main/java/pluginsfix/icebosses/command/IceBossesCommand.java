package pluginsfix.icebosses.command;

import org.bukkit.Location;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import pluginsfix.icebosses.config.ConfigManager;
import pluginsfix.icebosses.config.MessageService;
import pluginsfix.icebosses.model.BossDefinition;
import pluginsfix.icebosses.model.SpawnPoint;
import pluginsfix.icebosses.service.BossService;

import java.text.DecimalFormat;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

public final class IceBossesCommand implements CommandExecutor, TabCompleter {
    private static final DecimalFormat COORD_FORMAT = new DecimalFormat("0.0");
    private static final List<String> SUBCOMMANDS = List.of(
            "help", "spawn", "setspawn", "delspawn", "list", "kill", "tp", "reload"
    );

    private final ConfigManager configManager;
    private final MessageService messages;
    private final BossService bossService;

    public IceBossesCommand(ConfigManager configManager, MessageService messages, BossService bossService) {
        this.configManager = configManager;
        this.messages = messages;
        this.bossService = bossService;
    }

    @Override
    public boolean onCommand(@NotNull CommandSender sender, @NotNull Command command, @NotNull String label, @NotNull String[] args) {
        if (!sender.hasPermission("icebosses.admin")) {
            messages.send(sender, "errors.no-permission");
            return true;
        }

        if (args.length == 0 || args[0].equalsIgnoreCase("help")) {
            messages.sendList(sender, "help");
            return true;
        }

        String sub = args[0].toLowerCase();
        switch (sub) {
            case "reload" -> handleReload(sender);
            case "list" -> handleList(sender);
            case "spawn" -> handleSpawn(sender, args);
            case "setspawn" -> handleSetSpawn(sender, args);
            case "delspawn" -> handleDelSpawn(sender, args);
            case "tp" -> handleTeleport(sender, args);
            case "kill" -> handleKill(sender, args);
            default -> messages.send(sender, "errors.invalid-usage");
        }
        return true;
    }

    private void handleReload(CommandSender sender) {
        YamlConfiguration reloadedMessages = configManager.loadAll();
        messages.reload(reloadedMessages);
        bossService.reload();
        messages.send(sender, "commands.reload");
    }

    private void handleList(CommandSender sender) {
        messages.send(sender, "commands.list-header");
        messages.send(sender, "commands.list-bosses-title");
        if (configManager.getBosses().isEmpty()) {
            messages.send(sender, "commands.list-empty");
        } else {
            for (BossDefinition boss : configManager.getBosses().values()) {
                messages.send(sender, "commands.list-boss-entry", Map.of(
                        "id", boss.id(),
                        "name", boss.displayName(),
                        "hp", COORD_FORMAT.format(boss.maxHealth())
                ));
            }
        }
        messages.send(sender, "commands.list-spawns-title");
        if (configManager.getSpawnPoints().isEmpty()) {
            messages.send(sender, "commands.list-empty");
        } else {
            for (SpawnPoint sp : configManager.getSpawnPoints().values()) {
                messages.send(sender, "commands.list-spawn-entry", Map.of(
                        "id", sp.id(),
                        "boss", sp.bossId(),
                        "world", sp.worldName(),
                        "x", COORD_FORMAT.format(sp.x()),
                        "y", COORD_FORMAT.format(sp.y()),
                        "z", COORD_FORMAT.format(sp.z())
                ));
            }
        }
        messages.send(sender, "commands.list-footer");
    }

    private void handleSpawn(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages.send(sender, "errors.invalid-usage");
            return;
        }
        BossDefinition boss = configManager.getBoss(args[1]);
        if (boss == null) {
            messages.send(sender, "errors.boss-not-found", Map.of("id", args[1]));
            return;
        }

        if (args.length >= 3) {
            SpawnPoint spawnPoint = configManager.getSpawnPoint(args[2]);
            if (spawnPoint == null) {
                messages.send(sender, "errors.spawn-not-found", Map.of("id", args[2]));
                return;
            }
            Location loc = spawnPoint.toLocation();
            if (loc == null) {
                messages.send(sender, "errors.world-not-loaded", Map.of("world", spawnPoint.worldName()));
                return;
            }
            bossService.spawnBoss(boss, loc, spawnPoint);
            messages.send(sender, "commands.spawn-success", Map.of("boss", boss.displayName()));
            return;
        }

        if (!(sender instanceof Player player)) {
            messages.send(sender, "errors.player-only");
            return;
        }
        bossService.spawnBoss(boss, player.getLocation(), null);
        messages.send(sender, "commands.spawn-success", Map.of("boss", boss.displayName()));
    }

    private void handleSetSpawn(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "errors.player-only");
            return;
        }
        if (args.length < 3) {
            messages.send(sender, "errors.invalid-usage");
            return;
        }
        String spawnId = args[1];
        BossDefinition boss = configManager.getBoss(args[2]);
        if (boss == null) {
            messages.send(sender, "errors.boss-not-found", Map.of("id", args[2]));
            return;
        }
        Location loc = player.getLocation();
        SpawnPoint spawnPoint = new SpawnPoint(
                spawnId,
                loc.getWorld().getName(),
                loc.getX(),
                loc.getY(),
                loc.getZ(),
                loc.getYaw(),
                loc.getPitch(),
                boss.id()
        );
        configManager.saveSpawnPoint(spawnPoint);
        messages.send(sender, "commands.setspawn-success", Map.of(
                "spawn", spawnId,
                "boss", boss.displayName()
        ));
    }

    private void handleDelSpawn(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages.send(sender, "errors.invalid-usage");
            return;
        }
        String spawnId = args[1];
        if (!configManager.deleteSpawnPoint(spawnId)) {
            messages.send(sender, "errors.spawn-not-found", Map.of("id", spawnId));
            return;
        }
        messages.send(sender, "commands.delspawn-success", Map.of("spawn", spawnId));
    }

    private void handleTeleport(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            messages.send(sender, "errors.player-only");
            return;
        }
        if (args.length < 2) {
            messages.send(sender, "errors.invalid-usage");
            return;
        }
        SpawnPoint spawnPoint = configManager.getSpawnPoint(args[1]);
        if (spawnPoint == null) {
            messages.send(sender, "errors.spawn-not-found", Map.of("id", args[1]));
            return;
        }
        Location loc = spawnPoint.toLocation();
        if (loc == null) {
            messages.send(sender, "errors.world-not-loaded", Map.of("world", spawnPoint.worldName()));
            return;
        }
        player.teleportAsync(loc);
        messages.send(sender, "commands.tp-success", Map.of("spawn", spawnPoint.id()));
    }

    private void handleKill(CommandSender sender, String[] args) {
        if (args.length < 2) {
            messages.send(sender, "errors.invalid-usage");
            return;
        }
        int count = bossService.killBosses(args[1]);
        messages.send(sender, "commands.kill-success", Map.of("count", String.valueOf(count)));
    }

    @Override
    public @Nullable List<String> onTabComplete(@NotNull CommandSender sender, @NotNull Command command, @NotNull String alias, @NotNull String[] args) {
        if (!sender.hasPermission("icebosses.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return filterPrefix(SUBCOMMANDS, args[0]);
        }
        String sub = args[0].toLowerCase();
        if (args.length == 2) {
            return switch (sub) {
                case "spawn" -> filterPrefix(new ArrayList<>(configManager.getBosses().keySet()), args[1]);
                case "delspawn", "tp" -> filterPrefix(new ArrayList<>(configManager.getSpawnPoints().keySet()), args[1]);
                case "kill" -> {
                    List<String> options = new ArrayList<>(configManager.getBosses().keySet());
                    options.add("all");
                    yield filterPrefix(options, args[1]);
                }
                default -> List.of();
            };
        }
        if (args.length == 3) {
            return switch (sub) {
                case "spawn" -> filterPrefix(new ArrayList<>(configManager.getSpawnPoints().keySet()), args[2]);
                case "setspawn" -> filterPrefix(new ArrayList<>(configManager.getBosses().keySet()), args[2]);
                default -> List.of();
            };
        }
        return List.of();
    }

    private List<String> filterPrefix(List<String> options, String prefix) {
        String lower = prefix.toLowerCase();
        return options.stream()
                .filter(option -> option.toLowerCase().startsWith(lower))
                .toList();
    }
}
