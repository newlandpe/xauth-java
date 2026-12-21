package com.chernegasergiy.xauth.common.daemon;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.daemon.protocol.CoreCommand;
import com.chernegasergiy.xauth.common.daemon.protocol.EventType;

import java.util.function.Consumer;

/**
 * Bridges {@link XAuthCore} events and pushed {@link CoreCommand}s onto the shared
 * {@link XAuthDaemonClient} NDJSON-RPC connection.
 */
public final class DaemonStream {

    private final XAuthCore core;
    private final Consumer<CoreCommand> commandHandler;

    public DaemonStream(XAuthCore core, Consumer<CoreCommand> commandHandler) {
        this.core = core;
        this.commandHandler = commandHandler;
    }

    public void start() {
        core.daemon().start(command -> core.platform().mainThread().execute(() -> commandHandler.accept(command)));
    }

    /**
     * Sends an event to xauthd. Events raised while the connection is down are dropped.
     */
    public void send(EventType type, String username, String ipAddress, String payload) {
        core.daemon().sendEvent(type, username, ipAddress, payload);
    }

    public void stop() {
        // SERVER_STOP and socket shutdown are handled by XAuthDaemonClient.close() in XAuthCore.stop().
    }
}
