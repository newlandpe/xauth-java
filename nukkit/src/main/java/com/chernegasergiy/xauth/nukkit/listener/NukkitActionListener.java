package com.chernegasergiy.xauth.nukkit.listener;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.auth.ActionType;
import com.chernegasergiy.xauth.nukkit.NukkitPlayer;
import org.powernukkitx.Player;
import org.powernukkitx.event.Event;
import org.powernukkitx.event.EventHandler;
import org.powernukkitx.event.EventPriority;
import org.powernukkitx.event.Listener;
import org.powernukkitx.event.block.BlockBreakEvent;
import org.powernukkitx.event.block.BlockPlaceEvent;
import org.powernukkitx.event.entity.EntityDamageByEntityEvent;
import org.powernukkitx.event.entity.EntityDamageEvent;
import org.powernukkitx.event.inventory.CraftItemEvent;
import org.powernukkitx.event.inventory.InventoryOpenEvent;
import org.powernukkitx.event.inventory.InventoryPickupItemEvent;
import org.powernukkitx.event.inventory.ItemStackRequestActionEvent;
import org.powernukkitx.event.player.PlayerChatEvent;
import org.powernukkitx.event.player.PlayerCommandPreprocessEvent;
import org.powernukkitx.event.player.PlayerDropItemEvent;
import org.powernukkitx.event.player.PlayerInteractEvent;
import org.powernukkitx.event.player.PlayerMoveEvent;
import org.powernukkitx.level.Location;

/**
 * Blocks actions of unauthenticated players according to {@code restrictions} in {@code config.yml}.
 */
public final class NukkitActionListener implements Listener {

    private final XAuthCore core;

    public NukkitActionListener(XAuthCore core) {
        this.core = core;
    }

    private void guard(Player player, ActionType type, Event event) {
        if (core.shouldCancel(new NukkitPlayer(player), type)) {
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
        NukkitPlayer player = new NukkitPlayer(event.getPlayer());
        if (core.shouldCancel(player, ActionType.CHAT)) {
            event.setCancelled(true);
            player.sendMessage(core.translator().translate(player, "messages.chat_not_allowed"));
        }
    }

    @EventHandler(priority = EventPriority.LOWEST, ignoreCancelled = true)
    public void onCommand(PlayerCommandPreprocessEvent event) {
        NukkitPlayer player = new NukkitPlayer(event.getPlayer());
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
