package com.chernegasergiy.xauth.paper;

import com.chernegasergiy.xauth.common.config.ConfigSource;
import com.chernegasergiy.xauth.common.platform.Platform;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.TaskHandle;
import com.chernegasergiy.xauth.common.platform.XAuthEventBus;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.scheduler.BukkitTask;

import java.nio.file.Path;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.Executor;
import java.util.logging.Level;

/**
 * Implements the shared {@link Platform} bridge with the Bukkit API.
 */
final class PaperPlatform implements Platform {

    private final XAuthPaperPlugin plugin;
    private final PaperPlayerProtector protector;
    private final PaperEventBus events = new PaperEventBus();
    private final Executor mainThread;

    PaperPlatform(XAuthPaperPlugin plugin) {
        this.plugin = plugin;
        this.protector = new PaperPlayerProtector(plugin);
        this.mainThread = task -> {
            if (!plugin.isEnabled()) {
                return;
            }
            if (Bukkit.isPrimaryThread()) {
                task.run();
            } else {
                Bukkit.getScheduler().runTask(plugin, task);
            }
        };
    }

    @Override
    public void log(Level level, String message) {
        plugin.getLogger().log(level, message);
    }

    @Override
    public Executor mainThread() {
        return mainThread;
    }

    @Override
    public TaskHandle runLater(Runnable task, long delaySeconds) {
        BukkitTask bukkitTask = Bukkit.getScheduler().runTaskLater(plugin, task, delaySeconds * 20L);
        return bukkitTask::cancel;
    }

    @Override
    public PlatformPlayer getPlayerExact(String name) {
        Player player = Bukkit.getPlayerExact(name);
        return player == null ? null : new PaperPlayer(player);
    }

    @Override
    public Collection<? extends PlatformPlayer> getOnlinePlayers() {
        return Bukkit.getOnlinePlayers().stream().map(PaperPlayer::new).toList();
    }

    @Override
    public Path dataFolder() {
        return plugin.getDataFolder().toPath();
    }

    @Override
    public ConfigSource reloadConfig() {
        plugin.reloadConfig();
        return configSource(plugin.getConfig());
    }

    /**
     * Returns sections as maps of their values. Bukkit splits keys with dots, such as {@code "ip-api.com"},
     * into nested sections, so only the leaf values keep the full key.
     */
    static ConfigSource configSource(FileConfiguration config) {
        return path -> {
            Object value = config.get(path);
            if (!(value instanceof ConfigurationSection section)) {
                return value;
            }
            Map<String, Object> values = new LinkedHashMap<>();
            section.getValues(true).forEach((key, leaf) -> {
                if (!(leaf instanceof ConfigurationSection)) {
                    values.put(key, leaf);
                }
            });
            return values;
        };
    }

    @Override
    public void protect(PlatformPlayer player) {
        protector.protect(bukkit(player));
    }

    @Override
    public void restore(PlatformPlayer player) {
        protector.restore(bukkit(player));
    }

    @Override
    public void refreshVisibility(PlatformPlayer player) {
        protector.refreshVisibility(bukkit(player));
    }

    @Override
    @SuppressWarnings("deprecation")
    public void sendTitle(PlatformPlayer player, String title, String subtitle, int staySeconds) {
        bukkit(player).sendTitle(title, subtitle, 10, staySeconds * 20, 10);
    }

    @Override
    public void clearTitle(PlatformPlayer player) {
        bukkit(player).resetTitle();
    }

    @Override
    public XAuthEventBus events() {
        return events;
    }

    private static Player bukkit(PlatformPlayer player) {
        return (Player) player.handle();
    }
}
