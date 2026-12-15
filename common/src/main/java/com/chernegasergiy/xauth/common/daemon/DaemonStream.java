package com.chernegasergiy.xauth.common.daemon;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.grpc.CoreCommand;
import com.chernegasergiy.xauth.grpc.PluginEvent;
import io.grpc.Status;
import io.grpc.stub.StreamObserver;

import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Keeps the bidirectional {@code ConnectServer} stream to xauthd open, reconnecting after failures.
 * Sends {@link PluginEvent}s over it and hands incoming {@link CoreCommand}s to the main thread.
 */
public final class DaemonStream {

    private final XAuthCore core;
    private final Consumer<CoreCommand> commandHandler;
    private final ScheduledExecutorService scheduler = Executors.newSingleThreadScheduledExecutor(runnable -> {
        Thread thread = new Thread(runnable, "XAuth-DaemonStream");
        thread.setDaemon(true);
        return thread;
    });

    private volatile boolean running;
    private StreamObserver<PluginEvent> requests;

    public DaemonStream(XAuthCore core, Consumer<CoreCommand> commandHandler) {
        this.core = core;
        this.commandHandler = commandHandler;
    }

    public void start() {
        running = true;
        scheduler.execute(this::connect);
    }

    private void connect() {
        if (!running) {
            return;
        }
        try {
            StreamObserver<PluginEvent> observer = core.daemon().streamingStub().connectServer(new StreamObserver<>() {
                @Override
                public void onNext(CoreCommand command) {
                    core.platform().mainThread().execute(() -> commandHandler.accept(command));
                }

                @Override
                public void onError(Throwable error) {
                    if (running) {
                        core.platform().log(Level.WARNING, "xauthd stream disconnected: " + Status.fromThrowable(error));
                    }
                    scheduleReconnect();
                }

                @Override
                public void onCompleted() {
                    scheduleReconnect();
                }
            });
            synchronized (this) {
                requests = observer;
            }
            send(PluginEvent.EventType.SERVER_START, "", "", "");
        } catch (RuntimeException e) {
            core.platform().log(Level.WARNING, "Failed to open xauthd stream: " + e.getMessage());
            scheduleReconnect();
        }
    }

    private void scheduleReconnect() {
        synchronized (this) {
            requests = null;
        }
        if (running) {
            scheduler.schedule(this::connect, Math.max(1, core.config().reconnectIntervalSeconds()), TimeUnit.SECONDS);
        }
    }

    /**
     * Sends an event to xauthd. Events raised while the stream is reconnecting are dropped.
     */
    public void send(PluginEvent.EventType type, String username, String ipAddress, String payload) {
        PluginEvent event = PluginEvent.newBuilder()
                .setServerId(core.config().serverId())
                .setType(type)
                .setUsername(username)
                .setIpAddress(ipAddress)
                .setPayload(payload)
                .build();
        synchronized (this) {
            if (requests == null) {
                core.platform().log(Level.FINE, "Dropped " + type + " event: xauthd stream is not connected.");
                return;
            }
            try {
                requests.onNext(event);
            } catch (RuntimeException e) {
                core.platform().log(Level.FINE, "Failed to send " + type + " event: " + e.getMessage());
            }
        }
    }

    public void stop() {
        if (!running) {
            return;
        }
        send(PluginEvent.EventType.SERVER_STOP, "", "", "");
        running = false;
        scheduler.shutdownNow();
        synchronized (this) {
            if (requests != null) {
                try {
                    requests.onCompleted();
                } catch (RuntimeException ignored) {
                    // The stream is already closed.
                }
                requests = null;
            }
        }
    }
}
