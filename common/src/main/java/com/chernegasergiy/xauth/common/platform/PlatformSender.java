package com.chernegasergiy.xauth.common.platform;

/**
 * Anything that can run XAuth commands: an online player or the server console.
 */
public interface PlatformSender {

    void sendMessage(String message);

    boolean hasPermission(String permission);

    /**
     * @return the player behind this sender, or {@code null} for the console.
     */
    PlatformPlayer asPlayer();

    /**
     * @return the sender's locale, such as {@code "uk_UA"}, or {@code null} to use the default language.
     */
    default String getLocale() {
        return null;
    }
}
