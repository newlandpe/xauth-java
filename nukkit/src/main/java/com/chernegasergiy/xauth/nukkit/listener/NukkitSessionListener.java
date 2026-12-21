package com.chernegasergiy.xauth.nukkit.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.nukkit.NukkitPlayer;
import org.powernukkitx.Player;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.player.PlayerJoinEvent;
import org.powernukkitx.event.player.PlayerLoginEvent;
import org.powernukkitx.event.player.PlayerQuitEvent;

import java.util.concurrent.CompletableFuture;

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
        NukkitPlayer nukkitPlayer = new NukkitPlayer(event.getPlayer());
        String waterdogKick = core.checkWaterdogLogin(
                nukkitPlayer.getAddress(),
                nukkitPlayer.getWaterdogIp(),
                nukkitPlayer.getWaterdogXuid()
        );
        if (waterdogKick != null) {
            event.setKickMessage(waterdogKick);
            event.setCancelled(true);
            return;
        }
        String address = core.resolveAddress(nukkitPlayer);
        if (core.isIpLimitExceeded(address)) {
            event.setKickMessage(core.translator().translateDefault("messages.ip_join_limit_exceeded"));
            event.setCancelled(true);
            return;
        }
        checkGeoIp(event.getPlayer(), address);
    }

    /**
     * PowerNukkitX has no async pre-login event and fires the pre-login one on a network thread,
     * so the lookup runs in the background and kicks the player once it finishes. Until then the
     * player is unauthenticated and restricted. {@code isConnected()} also covers players who are
     * still joining, for whom {@code isOnline()} is still {@code false}.
     */
    private void checkGeoIp(Player player, String address) {
        CompletableFuture.supplyAsync(() -> core.geoIp().check(address))
                .thenAcceptAsync(kickMessage -> {
                    if (kickMessage != null && player.isConnected()) {
                        player.kick(kickMessage);
                    }
                }, core.platform().mainThread());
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
