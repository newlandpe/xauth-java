package com.chernegasergiy.xauth.paper;

import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.potion.PotionEffect;
import org.bukkit.potion.PotionEffectType;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Hides an unauthenticated player's inventory, effects, and XP, moves them to a safe spot,
 * and controls who can see them, following the {@code protection} and {@code visibility} config.
 */
final class PaperPlayerProtector {

    private record SavedState(
            ItemStack[] contents,
            Collection<PotionEffect> effects,
            int level,
            float exp,
            GameMode gameMode,
            Location location
    ) {}

    private final XAuthPaperPlugin plugin;
    private final Map<UUID, SavedState> states = new HashMap<>();

    PaperPlayerProtector(XAuthPaperPlugin plugin) {
        this.plugin = plugin;
    }

    void protect(Player player) {
        FileConfiguration config = plugin.getConfig();
        if (!states.containsKey(player.getUniqueId())) {
            boolean protectState = config.getBoolean("protection.protect_player_state", true);
            states.put(player.getUniqueId(), new SavedState(
                    protectState ? player.getInventory().getContents().clone() : null,
                    new ArrayList<>(player.getActivePotionEffects()),
                    player.getLevel(),
                    player.getExp(),
                    player.getGameMode(),
                    player.getLocation().clone()));
            if (protectState) {
                player.getInventory().clear();
                player.getActivePotionEffects().forEach(effect -> player.removePotionEffect(effect.getType()));
                player.setLevel(0);
                player.setExp(0);
            }
        }
        if (config.getBoolean("protection.force_survival", true)) {
            player.setGameMode(GameMode.SURVIVAL);
        }
        if (config.getBoolean("protection.teleport.enabled", true)) {
            Location safeLocation = safeLocation(config);
            if (safeLocation != null) {
                player.teleport(safeLocation);
            }
        }
        if (config.getBoolean("protection.apply_blindness", true)) {
            player.addPotionEffect(new PotionEffect(
                    PotionEffectType.BLINDNESS, PotionEffect.INFINITE_DURATION, 0, false, false, false));
        }
    }

    void restore(Player player) {
        SavedState state = states.remove(player.getUniqueId());
        if (state == null) {
            return;
        }
        FileConfiguration config = plugin.getConfig();
        player.removePotionEffect(PotionEffectType.BLINDNESS);
        if (state.contents() != null) {
            player.getInventory().setContents(state.contents());
            player.setLevel(state.level());
            player.setExp(state.exp());
        }
        player.addPotionEffects(state.effects());
        player.setGameMode(state.gameMode());
        if (config.getBoolean("protection.teleport.enabled", true)
                && config.getBoolean("protection.teleport.return_to_original_position", true)) {
            player.teleport(state.location());
        }
    }

    void refreshVisibility(Player player) {
        FileConfiguration config = plugin.getConfig();
        boolean hideUnauthenticated = config.getBoolean("visibility.hide_unauthenticated", true);
        boolean hideOthers = config.getBoolean("visibility.hide_others_from_unauthenticated", true);
        boolean playerAuthenticated = isAuthenticated(player);

        for (Player other : Bukkit.getOnlinePlayers()) {
            if (other.equals(player)) {
                continue;
            }
            boolean otherAuthenticated = isAuthenticated(other);
            setVisible(other, player, !(hideUnauthenticated && !playerAuthenticated));
            setVisible(player, other, !((hideOthers && !playerAuthenticated) || (hideUnauthenticated && !otherAuthenticated)));
        }
    }

    private void setVisible(Player viewer, Player target, boolean visible) {
        if (visible) {
            viewer.showPlayer(plugin, target);
        } else {
            viewer.hidePlayer(plugin, target);
        }
    }

    private boolean isAuthenticated(Player player) {
        return plugin.core().auth().isAuthenticated(new PaperPlayer(player));
    }

    private static Location safeLocation(FileConfiguration config) {
        World world = Bukkit.getWorld(config.getString("protection.teleport.world", "world"));
        if (world == null) {
            return null;
        }
        return new Location(world,
                config.getDouble("protection.teleport.coords.x"),
                config.getDouble("protection.teleport.coords.y"),
                config.getDouble("protection.teleport.coords.z"));
    }
}
