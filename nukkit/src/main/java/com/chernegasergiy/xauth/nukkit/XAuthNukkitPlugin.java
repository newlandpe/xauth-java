package com.chernegasergiy.xauth.nukkit;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.api.XAuthAPI;
import com.chernegasergiy.xauth.common.platform.PlatformSender;
import com.chernegasergiy.xauth.nukkit.listener.NukkitActionListener;
import com.chernegasergiy.xauth.nukkit.listener.NukkitSessionListener;
import org.powernukkitx.Player;
import org.powernukkitx.command.Command;
import org.powernukkitx.command.CommandSender;
import org.powernukkitx.plugin.PluginBase;

import java.io.IOException;

/**
 * XAuth entry point for PowerNukkitX: a thin bridge between the server and {@link XAuthCore}.
 */
public final class XAuthNukkitPlugin extends PluginBase {

    private static volatile XAuthNukkitPlugin instance;

    private XAuthCore core;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            core = new XAuthCore(new NukkitPlatform(this), getConfig()::get);
        } catch (IOException e) {
            getLogger().error("Failed to create the xauthd client: " + e.getMessage(), e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        instance = this;
        core.start();

        getServer().getPluginManager().registerEvents(new NukkitSessionListener(core), this);
        getServer().getPluginManager().registerEvents(new NukkitActionListener(core), this);

        for (Player player : getServer().getOnlinePlayers().values()) {
            core.handleJoin(new NukkitPlayer(player));
        }
    }

    @Override
    public void onDisable() {
        instance = null;
        if (core == null) {
            return;
        }
        for (Player player : getServer().getOnlinePlayers().values()) {
            core.handleQuit(new NukkitPlayer(player));
        }
        core.stop();
        core = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (core == null) {
            return false;
        }
        PlatformSender platformSender = sender instanceof Player player ? new NukkitPlayer(player) : new NukkitSender(sender);
        return core.commands().dispatch(platformSender, command.getName(), args);
    }

    /**
     * @return the active plugin instance, or {@code null} while disabled.
     */
    public static XAuthNukkitPlugin getInstance() {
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
