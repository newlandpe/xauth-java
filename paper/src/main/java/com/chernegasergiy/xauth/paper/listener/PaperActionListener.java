package com.chernegasergiy.xauth.paper.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.paper.PaperPlayer;
import org.bukkit.Location;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.block.BlockBreakEvent;
import org.bukkit.event.block.BlockPlaceEvent;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent;
import org.bukkit.event.entity.EntityPickupItemEvent;
import org.bukkit.event.inventory.CraftItemEvent;
import org.bukkit.event.inventory.InventoryClickEvent;
import org.bukkit.event.inventory.InventoryOpenEvent;
import org.bukkit.event.player.AsyncPlayerChatEvent;
import org.bukkit.event.player.PlayerCommandPreprocessEvent;
import org.bukkit.event.player.PlayerDropItemEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerMoveEvent;

/**
 * Blocks actions of unauthenticated players according to {@code restrictions} in {@code config.yml}.
 */
@SuppressWarnings("deprecation")
public final class PaperActionListener implements Listener {

    private final XAuthCore core;

    public PaperActionListener(XAuthCore core) {
        this.core = core;
    }

    private void guard(Player player, ActionType type, Cancellable event) {
        if (core.shouldCancel(new PaperPlayer(player), type)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (to == null || (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ())) {
            return;
        }
        guard(event.getPlayer(), ActionType.MOVE, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(AsyncPlayerChatEvent event) {
        PaperPlayer player = new PaperPlayer(event.getPlayer());
        if (core.shouldCancel(player, ActionType.CHAT)) {
            event.setCancelled(true);
            player.sendMessage(core.translator().translate(player, "messages.chat_not_allowed"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        PaperPlayer player = new PaperPlayer(event.getPlayer());
        if (!core.isCommandAllowed(player, event.getMessage())) {
            event.setCancelled(true);
            player.sendMessage(core.translator().translate(player, "messages.command_not_allowed"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockBreak(BlockBreakEvent event) {
        guard(event.getPlayer(), ActionType.BLOCK_BREAK, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onBlockPlace(BlockPlaceEvent event) {
        guard(event.getPlayer(), ActionType.BLOCK_PLACE, event);
    }

    @EventHandler(priority = EventPriority.LOWEST)
    public void onInteract(PlayerInteractEvent event) {
        guard(event.getPlayer(), event.getClickedBlock() != null ? ActionType.INTERACT : ActionType.ITEM_USE, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        guard(event.getPlayer(), ActionType.DROP_ITEM, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPickup(EntityPickupItemEvent event) {
        if (event.getEntity() instanceof Player player) {
            guard(player, ActionType.PICKUP_ITEM, event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        if (event.getPlayer() instanceof Player player) {
            guard(player, ActionType.INVENTORY_OPEN, event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventoryClick(InventoryClickEvent event) {
        if (event.getWhoClicked() instanceof Player player) {
            ActionType type = event instanceof CraftItemEvent ? ActionType.CRAFT : ActionType.INVENTORY_TRANSACTION;
            guard(player, type, event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDamage(EntityDamageEvent event) {
        if (event.getEntity() instanceof Player victim) {
            guard(victim, ActionType.DAMAGE_RECEIVE, event);
        }
        if (!event.isCancelled() && event instanceof EntityDamageByEntityEvent byEntity
                && byEntity.getDamager() instanceof Player attacker) {
            guard(attacker, ActionType.DAMAGE_DEAL, event);
        }
    }
}
