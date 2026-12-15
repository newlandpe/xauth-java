package com.chernegasergiy.xauth.common.auth;

/**
 * Actions an unauthenticated player may attempt, with the {@code restrictions.*} key that allows each one.
 */
public enum ActionType {
    MOVE("allow_movement"),
    COMMAND(null),
    CHAT("allow_chat"),
    BLOCK_BREAK("allow_block_breaking"),
    BLOCK_PLACE("allow_block_placing"),
    INTERACT("allow_block_interaction"),
    ITEM_USE("allow_item_use"),
    DROP_ITEM("allow_item_dropping"),
    PICKUP_ITEM("allow_item_pickup"),
    INVENTORY_OPEN("allow_inventory_open"),
    INVENTORY_TRANSACTION("allow_inventory_transaction"),
    CRAFT("allow_crafting"),
    DAMAGE_RECEIVE("allow_damage_receive"),
    DAMAGE_DEAL("allow_damage_deal");

    private final String configKey;

    ActionType(String configKey) {
        this.configKey = configKey;
    }

    /**
     * @return the key under {@code restrictions}, or {@code null} for {@link #COMMAND},
     *         which {@code restrictions.allowed_commands} controls instead.
     */
    public String configKey() {
        return configKey;
    }
}
