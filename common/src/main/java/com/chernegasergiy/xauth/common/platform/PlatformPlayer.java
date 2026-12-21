package com.chernegasergiy.xauth.common.platform;

/**
 * A server-agnostic view of an online player, implemented by each platform adapter.
 */
public interface PlatformPlayer extends PlatformSender {

    String getName();

    /**
     * @return the player's IP address, or an empty string when it is unknown.
     */
    String getAddress();

    default String getWaterdogIp() {
        return null;
    }

    default String getWaterdogXuid() {
        return null;
    }

    boolean isOnline();

    void kick(String reason);

    /**
     * @return the native player object, such as {@code org.bukkit.entity.Player} or {@code cn.nukkit.Player}.
     */
    Object handle();

    @Override
    default PlatformPlayer asPlayer() {
        return this;
    }
}
