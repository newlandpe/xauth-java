package com.chernegasergiy.xauth.common.auth;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.TaskHandle;

import java.util.Locale;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Kicks players who do not finish authentication within {@code session.login-timeout} seconds.
 */
public final class KickTimer {

    private final XAuthCore core;
    private final Map<String, TaskHandle> tasks = new ConcurrentHashMap<>();

    public KickTimer(XAuthCore core) {
        this.core = core;
    }

    public void schedule(PlatformPlayer player) {
        cancel(player);
        int timeout = core.config().loginTimeoutSeconds();
        if (timeout <= 0) {
            return;
        }
        String key = key(player);
        String message = core.translator().translate(player, "messages.login_timeout");
        tasks.put(key, core.platform().runLater(() -> {
            tasks.remove(key);
            if (player.isOnline()) {
                player.kick(message);
            }
        }, timeout));
    }

    public void cancel(PlatformPlayer player) {
        TaskHandle task = tasks.remove(key(player));
        if (task != null) {
            task.cancel();
        }
    }

    private static String key(PlatformPlayer player) {
        return player.getName().toLowerCase(Locale.ROOT);
    }
}
