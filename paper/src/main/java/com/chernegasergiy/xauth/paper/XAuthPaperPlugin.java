package com.chernegasergiy.xauth.paper;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.api.XAuthAPI;
import com.chernegasergiy.xauth.common.platform.PlatformSender;
import com.chernegasergiy.xauth.paper.listener.PaperActionListener;
import com.chernegasergiy.xauth.paper.listener.PaperSessionListener;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.IOException;
import java.util.logging.Level;

/**
 * XAuth entry point for Paper and Spigot: a thin bridge between Bukkit and {@link XAuthCore}.
 */
public final class XAuthPaperPlugin extends JavaPlugin {

    private static volatile XAuthPaperPlugin instance;

    private XAuthCore core;

    @Override
    public void onEnable() {
        saveDefaultConfig();
        try {
            core = new XAuthCore(new PaperPlatform(this), PaperPlatform.configSource(getConfig()));
        } catch (IOException e) {
            getLogger().log(Level.SEVERE, "Failed to create the xauthd client: " + e.getMessage(), e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        instance = this;
        core.start();

        getServer().getPluginManager().registerEvents(new PaperSessionListener(core), this);
        getServer().getPluginManager().registerEvents(new PaperActionListener(core), this);

        for (Player player : getServer().getOnlinePlayers()) {
            core.handleJoin(new PaperPlayer(player));
        }
    }

    @Override
    public void onDisable() {
        instance = null;
        if (core == null) {
            return;
        }
        for (Player player : getServer().getOnlinePlayers()) {
            core.handleQuit(new PaperPlayer(player));
        }
        core.stop();
        core = null;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (core == null) {
            return false;
        }
        PlatformSender platformSender = sender instanceof Player player ? new PaperPlayer(player) : new PaperSender(sender);
        return core.commands().dispatch(platformSender, command.getName(), args);
    }

    /**
     * @return the active plugin instance, or {@code null} while disabled.
     */
    public static XAuthPaperPlugin getInstance() {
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
