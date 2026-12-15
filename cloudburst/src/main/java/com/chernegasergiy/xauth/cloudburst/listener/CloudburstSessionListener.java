package com.chernegasergiy.xauth.cloudburst.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.cloudburst.CloudburstPlayer;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.player.PlayerAsyncPreLoginEvent;
import cn.nukkit.event.player.PlayerJoinEvent;
import cn.nukkit.event.player.PlayerLoginEvent;
import cn.nukkit.event.player.PlayerQuitEvent;

/**
 * Forwards join, quit, and login events to the shared core.
 */
public final class CloudburstSessionListener implements Listener {

    private final XAuthCore core;

    public CloudburstSessionListener(XAuthCore core) {
        this.core = core;
    }

    /**
     * Runs in an async task, so the GeoIP lookup can hold the login until it finishes.
     */
    @EventHandler(priority = EventPriority.HIGHEST)
    public void onPreLogin(PlayerAsyncPreLoginEvent event) {
        if (event.getLoginResult() != PlayerAsyncPreLoginEvent.LoginResult.SUCCESS) {
            return;
        }
        String kickMessage = core.geoIp().check(event.getAddress());
        if (kickMessage != null) {
            event.disAllow(kickMessage);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST, ignoreCancelled = true)
    public void onLogin(PlayerLoginEvent event) {
        String address = new CloudburstPlayer(event.getPlayer()).getAddress();
        if (core.isIpLimitExceeded(address)) {
            event.setKickMessage(core.translator().translateDefault("messages.ip_join_limit_exceeded"));
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.HIGHEST)
    public void onJoin(PlayerJoinEvent event) {
        core.handleJoin(new CloudburstPlayer(event.getPlayer()));
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void onQuit(PlayerQuitEvent event) {
        core.handleQuit(new CloudburstPlayer(event.getPlayer()));
    }
}
