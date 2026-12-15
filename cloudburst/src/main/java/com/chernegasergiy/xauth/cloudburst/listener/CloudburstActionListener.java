package com.chernegasergiy.xauth.cloudburst.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.cloudburst.CloudburstPlayer;
import cn.nukkit.Player;
import cn.nukkit.event.Event;
import cn.nukkit.event.EventHandler;
import cn.nukkit.event.EventPriority;
import cn.nukkit.event.Listener;
import cn.nukkit.event.block.BlockBreakEvent;
import cn.nukkit.event.block.BlockPlaceEvent;
import cn.nukkit.event.entity.EntityDamageByEntityEvent;
import cn.nukkit.event.entity.EntityDamageEvent;
import cn.nukkit.event.inventory.CraftItemEvent;
import cn.nukkit.event.inventory.InventoryOpenEvent;
import cn.nukkit.event.inventory.InventoryPickupItemEvent;
import cn.nukkit.event.inventory.ItemStackRequestActionEvent;
import cn.nukkit.event.player.PlayerChatEvent;
import cn.nukkit.event.player.PlayerCommandPreprocessEvent;
import cn.nukkit.event.player.PlayerDropItemEvent;
import cn.nukkit.event.player.PlayerInteractEvent;
import cn.nukkit.event.player.PlayerMoveEvent;
import cn.nukkit.level.Location;

/**
 * Blocks actions of unauthenticated players according to {@code restrictions} in {@code config.yml}.
 */
public final class CloudburstActionListener implements Listener {

    private final XAuthCore core;

    public CloudburstActionListener(XAuthCore core) {
        this.core = core;
    }

    private void guard(Player player, ActionType type, Event event) {
        if (core.shouldCancel(new CloudburstPlayer(player), type)) {
            event.setCancelled(true);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onMove(PlayerMoveEvent event) {
        Location from = event.getFrom();
        Location to = event.getTo();
        if (from.getX() == to.getX() && from.getY() == to.getY() && from.getZ() == to.getZ()) {
            return;
        }
        guard(event.getPlayer(), ActionType.MOVE, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onChat(PlayerChatEvent event) {
        CloudburstPlayer player = new CloudburstPlayer(event.getPlayer());
        if (core.shouldCancel(player, ActionType.CHAT)) {
            event.setCancelled(true);
            player.sendMessage(core.translator().translate(player, "messages.chat_not_allowed"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        CloudburstPlayer player = new CloudburstPlayer(event.getPlayer());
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

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInteract(PlayerInteractEvent event) {
        PlayerInteractEvent.Action action = event.getAction();
        ActionType type = action == PlayerInteractEvent.Action.LEFT_CLICK_AIR
                || action == PlayerInteractEvent.Action.RIGHT_CLICK_AIR
                ? ActionType.ITEM_USE
                : ActionType.INTERACT;
        guard(event.getPlayer(), type, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onDrop(PlayerDropItemEvent event) {
        guard(event.getPlayer(), ActionType.DROP_ITEM, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onPickup(InventoryPickupItemEvent event) {
        if (event.getInventory().getHolder() instanceof Player player) {
            guard(player, ActionType.PICKUP_ITEM, event);
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventoryOpen(InventoryOpenEvent event) {
        guard(event.getPlayer(), ActionType.INVENTORY_OPEN, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onInventoryTransaction(ItemStackRequestActionEvent event) {
        guard(event.getPlayer(), ActionType.INVENTORY_TRANSACTION, event);
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCraft(CraftItemEvent event) {
        if (event.getHolder() instanceof Player player) {
            guard(player, ActionType.CRAFT, event);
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
