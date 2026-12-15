package com.chernegasergiy.xauth.common.platform;

import com.chernegasergiy.xauth.common.config.ConfigSource;
import com.chernegasergiy.xauth.common.form.XAuthForm;

import java.nio.file.Path;
import java.util.Collection;
import java.util.concurrent.Executor;
import java.util.logging.Level;

/**
 * The bridge between the shared XAuth core and a concrete server (Paper or Nukkit).
 * Every method except {@link #mainThread()} and {@link #log(Level, String)} is called on the main thread.
 */
public interface Platform {

    void log(Level level, String message);

    /**
     * @return an executor that runs tasks on the server's main thread.
     */
    Executor mainThread();

    TaskHandle runLater(Runnable task, long delaySeconds);

    PlatformPlayer getPlayerExact(String name);

    Collection<? extends PlatformPlayer> getOnlinePlayers();

    Path dataFolder();

    /**
     * Reloads {@code config.yml} from disk.
     */
    ConfigSource reloadConfig();

    /**
     * Saves and hides the player's state until authentication completes. Calling it twice keeps the first state.
     */
    void protect(PlatformPlayer player);

    /**
     * Restores the state saved by {@link #protect(PlatformPlayer)}, if any.
     */
    void restore(PlatformPlayer player);

    /**
     * Updates who can see the player and whom the player can see, based on authentication state.
     */
    void refreshVisibility(PlatformPlayer player);

    void sendTitle(PlatformPlayer player, String title, String subtitle, int staySeconds);

    void clearTitle(PlatformPlayer player);

    /**
     * Shows a Bedrock custom form to the player.
     *
     * @return {@code false} when the platform has no forms, such as Paper.
     */
    default boolean sendForm(PlatformPlayer player, XAuthForm form) {
        return false;
    }

    XAuthEventBus events();
}
