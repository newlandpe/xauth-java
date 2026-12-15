package com.chernegasergiy.xauth.nukkit.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.nukkit.NukkitPlayer;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerLoginEvent;
import org.powernukkitx.event.player.PlayerQuitEvent;

/**
 * Forwards join, quit, and login events to the shared core.
 */
public final class NukkitSessionListener implements Listener {

    private final XAuthCore core;

    public NukkitSessionListener(XAuthCore core) {
        this.core = core;
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLogin(PlayerLoginEvent event) {
        String address = new NukkitPlayer(event.getPlayer()).getAddress();
        if (core.isIpLimitExceeded(address)) {
            event.setKickMessage(core.translator().translateDefault("messages.ip_join_limit_exceeded"));
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        core.handleJoin(new NukkitPlayer(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        core.handleQuit(new NukkitPlayer(event.getPlayer()));
    }
}
