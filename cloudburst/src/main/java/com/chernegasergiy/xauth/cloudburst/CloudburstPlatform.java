package com.chernegasergiy.xauth.cloudburst;

import com.chernegasergiy.xauth.common.config.ConfigSource;
import com.chernegasergiy.xauth.common.form.XAuthForm;
import com.chernegasergiy.xauth.common.platform.Platform;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.TaskHandle;
import com.chernegasergiy.xauth.common.platform.XAuthEventBus;
import cn.nukkit.Player;
import cn.nukkit.plugin.PluginLogger;
import cn.nukkit.scheduler.TaskHandler;

import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.Executor;
import java.util.logging.Level;

/**
 * Implements the shared {@link Platform} bridge with the Cloudburst Nukkit API.
 */
final class CloudburstPlatform implements Platform {

    private final XAuthCloudburstPlugin plugin;
    private final CloudburstPlayerProtector protector;
    private final CloudburstEventBus events = new CloudburstEventBus();
    private final Executor mainThread;

    CloudburstPlatform(XAuthCloudburstPlugin plugin) {
        this.plugin = plugin;
        this.protector = new CloudburstPlayerProtector(plugin);
        this.mainThread = task -> {
            if (!plugin.isEnabled()) {
                return;
            }
            if (plugin.getServer().isPrimaryThread()) {
                task.run();
            } else {
                plugin.getServer().getScheduler().scheduleTask(plugin, task);
            }
        };
    }

    @Override
    public void log(Level level, String message) {
        PluginLogger logger = plugin.getLogger();
        if (level.intValue() >= Level.SEVERE.intValue()) {
            logger.error(message);
        } else if (level.intValue() >= Level.WARNING.intValue()) {
            logger.warning(message);
        } else if (level.intValue() >= Level.INFO.intValue()) {
            logger.info(message);
        } else {
            logger.debug(message);
        }
    }

    @Override
    public Executor mainThread() {
        return mainThread;
    }

    @Override
    public TaskHandle runLater(Runnable task, long delaySeconds) {
        TaskHandler handler = plugin.getServer().getScheduler()
                .scheduleDelayedTask(plugin, task, (int) (delaySeconds * 20));
        return handler::cancel;
    }

    @Override
    public PlatformPlayer getPlayerExact(String name) {
        Player player = plugin.getServer().getPlayerExact(name);
        return player == null ? null : new CloudburstPlayer(player);
    }

    @Override
    public Collection<? extends PlatformPlayer> getOnlinePlayers() {
        return plugin.getServer().getOnlinePlayers().values().stream().map(CloudburstPlayer::new).toList();
    }

    @Override
    public Path dataFolder() {
        return plugin.getDataFolder().toPath();
    }

    @Override
    public ConfigSource reloadConfig() {
        plugin.reloadConfig();
        return plugin.getConfig()::get;
    }

    @Override
    public void protect(PlatformPlayer player) {
        protector.protect(nukkit(player));
    }

    @Override
    public void restore(PlatformPlayer player) {
        protector.restore(nukkit(player));
    }

    @Override
    public void refreshVisibility(PlatformPlayer player) {
        protector.refreshVisibility(nukkit(player));
    }

    @Override
    public void sendTitle(PlatformPlayer player, String title, String subtitle, int staySeconds) {
        nukkit(player).sendTitle(title, subtitle, 10, staySeconds * 20, 10);
    }

    @Override
    public void clearTitle(PlatformPlayer player) {
        nukkit(player).clearTitle();
    }

    @Override
    public boolean sendForm(PlatformPlayer player, XAuthForm form) {
        CloudburstForms.send(nukkit(player), form);
        return true;
    }

    @Override
    public XAuthEventBus events() {
        return events;
    }

    private static Player nukkit(PlatformPlayer player) {
        return (Player) player.handle();
    }
}
