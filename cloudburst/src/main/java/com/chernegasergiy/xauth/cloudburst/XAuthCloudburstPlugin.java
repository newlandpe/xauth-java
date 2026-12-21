package com.chernegasergiy.xauth.cloudburst;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.api.XAuthAPI;
import com.chernegasergiy.xauth.common.platform.PlatformSender;
import com.chernegasergiy.xauth.cloudburst.listener.CloudburstActionListener;
import com.chernegasergiy.xauth.cloudburst.listener.CloudburstSessionListener;
import cn.nukkit.Player;
import cn.nukkit.command.Command;
import cn.nukkit.command.CommandSender;
import cn.nukkit.plugin.PluginBase;

import java.io.IOException;

/**
 * XAuth entry point for Cloudburst Nukkit: a thin bridge between the server and {@link XAuthCore}.
 */
public final class XAuthCloudburstPlugin extends PluginBase {

    private static volatile XAuthCloudburstPlugin instance;

    private XAuthCore core;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            core = new XAuthCore(new CloudburstPlatform(this), getConfig()::get);
        } catch (IOException e) {
            getLogger().error("Failed to create the xauthd client: " + e.getMessage(), e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        instance = this;
        core.start();

        getServer().getPluginManager().registerEvents(new CloudburstSessionListener(core), this);
        getServer().getPluginManager().registerEvents(new CloudburstActionListener(core), this);

        for (Player player : getServer().getOnlinePlayers().values()) {
            core.handleJoin(new CloudburstPlayer(player));
        }
    }

    @Override
    public void onDisable() {
        instance = null;
        if (core == null) {
            return;
        }
        for (Player player : getServer().getOnlinePlayers().values()) {
            core.handleQuit(new CloudburstPlayer(player));
        }
        core.stop();
        core = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (core == null) {
            return false;
        }
        PlatformSender platformSender = sender instanceof Player player ? new CloudburstPlayer(player) : new CloudburstSender(sender);
        return core.commands().dispatch(platformSender, command.getName(), args);
    }

    /**
     * @return the active plugin instance, or {@code null} while disabled.
     */
    public static XAuthCloudburstPlugin getInstance() {
        return instance;
    }

    /**
     * @return the public XAuth API facade, or {@code null} while disabled.
     */
    public XAuthAPI getApi() {
        return core != null ? core.api() : null;
    }

    /**
     * @return the shared core, for registering custom {@code AuthenticationStep}s; {@code null} while disabled.
     */
    public XAuthCore core() {
        return core;
    }
}
