package com.chernegasergiy.xauth.nukkit;

import org.powernukkitx.Player;
import org.powernukkitx.item.Item;
import org.powernukkitx.level.Level;
import org.powernukkitx.level.Location;
import org.powernukkitx.utils.Config;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hides an unauthenticated player's inventory, moves them to a safe spot,
 * and controls who can see them, following the {@code protection} and {@code visibility} config.
 */
final class NukkitPlayerProtector {

    private record SavedState(
            Map<Integer, Item> contents,
            Map<Integer, Item> offhand,
            int gamemode,
            Location location
    ) {}

    private final XAuthNukkitPlugin plugin;
    private final Map<UUID, SavedState> states = new HashMap<>();

    NukkitPlayerProtector(XAuthNukkitPlugin plugin) {
        this.plugin = plugin;
    }

    void protect(Player player) {
        Config config = plugin.getConfig();
        if (!states.containsKey(player.getUniqueId())) {
            boolean protectState = config.getBoolean("protection.protect_player_state", true);
            states.put(player.getUniqueId(), new SavedState(
                    protectState ? new HashMap<>(player.getInventory().getContents()) : null,
                    protectState ? new HashMap<>(player.getOffhandInventory().getContents()) : null,
                    player.getGamemode(),
                    player.getLocation().clone()));
            if (protectState) {
                player.getInventory().clearAll();
                player.getOffhandInventory().clearAll();
            }
        }
        if (config.getBoolean("protection.force_survival", true)) {
            player.setGamemode(Player.SURVIVAL);
        }
        if (config.getBoolean("protection.teleport.enabled", true)) {
            Location safeLocation = safeLocation(config);
            if (safeLocation != null) {
                player.teleport(safeLocation);
            }
        }
    }

    void restore(Player player) {
        SavedState state = states.remove(player.getUniqueId());
        if (state == null) {
            return;
        }
        Config config = plugin.getConfig();
        if (state.contents() != null) {
            player.getInventory().setContents(state.contents());
            player.getOffhandInventory().setContents(state.offhand());
        }
        player.setGamemode(state.gamemode());
        if (config.getBoolean("protection.teleport.enabled", true)
                && config.getBoolean("protection.teleport.return_to_original_position", true)) {
            player.teleport(state.location());
        }
    }

    void refreshVisibility(Player player) {
        Config config = plugin.getConfig();
        boolean hideUnauthenticated = config.getBoolean("visibility.hide_unauthenticated", true);
        boolean hideOthers = config.getBoolean("visibility.hide_others_from_unauthenticated", true);
        boolean playerAuthenticated = isAuthenticated(player);

        for (Player other : plugin.getServer().getOnlinePlayers().values()) {
            if (other == player) {
                continue;
            }
            boolean otherAuthenticated = isAuthenticated(other);
            setVisible(other, player, !(hideUnauthenticated && !playerAuthenticated));
            setVisible(player, other, !((hideOthers && !playerAuthenticated) || (hideUnauthenticated && !otherAuthenticated)));
        }
    }

    private static void setVisible(Player viewer, Player target, boolean visible) {
        if (visible) {
            viewer.showPlayer(target);
        } else {
            viewer.hidePlayer(target);
        }
    }

    private boolean isAuthenticated(Player player) {
        return plugin.core().auth().isAuthenticated(new NukkitPlayer(player));
    }

    private Location safeLocation(Config config) {
        Level level = plugin.getServer().getLevelByName(config.getString("protection.teleport.world", "world"));
        if (level == null) {
            return null;
        }
        return new Location(
                config.getDouble("protection.teleport.coords.x"),
                config.getDouble("protection.teleport.coords.y"),
                config.getDouble("protection.teleport.coords.z"),
                level);
    }
}
