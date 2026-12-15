package com.chernegasergiy.xauth.paper.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.paper.PaperPlayer;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.player.AsyncPlayerPreLoginEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.player.PlayerLoginEvent;
import org.bukkit.event.player.PlayerQuitEvent;

/**
 * Forwards join, quit, and login events to the shared core.
 */
@SuppressWarnings("deprecation")
public final class PaperSessionListener implements Listener {

    private final XAuthCore core;

    public PaperSessionListener(XAuthCore core) {
        this.core = core;
    }

    /**
     * Runs off the main thread, so the GeoIP lookup can hold the login until it finishes.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(AsyncPlayerPreLoginEvent event) {
        if (event.getLoginResult() != AsyncPlayerPreLoginEvent.Result.ALLOWED) {
            return;
        }
        String kickMessage = core.geoIp().check(event.getAddress().getHostAddress());
        if (kickMessage != null) {
            event.disallow(AsyncPlayerPreLoginEvent.Result.KICK_OTHER, kickMessage);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onLogin(PlayerLoginEvent event) {
        if (event.getResult() != PlayerLoginEvent.Result.ALLOWED) {
            return;
        }
        if (core.isIpLimitExceeded(event.getAddress().getHostAddress())) {
            event.disallow(PlayerLoginEvent.Result.KICK_OTHER,
                    core.translator().translateDefault("messages.ip_join_limit_exceeded"));
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        core.handleJoin(new PaperPlayer(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        core.handleQuit(new PaperPlayer(event.getPlayer()));
    }
}
