package com.chernegasergiy.xauth.common.platform;

/**
 * A delayed task scheduled on the server's main thread.
 */
@FunctionalInterface
public interface TaskHandle {

    void cancel();
}
