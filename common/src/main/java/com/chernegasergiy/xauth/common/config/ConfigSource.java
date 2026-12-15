package com.chernegasergiy.xauth.common.config;

import java.util.List;

/**
 * Read access to a platform's YAML configuration by dotted path, such as {@code "xauthd.grpc_address"}.
 * Bukkit's {@code FileConfiguration::get} and Nukkit's {@code Config::get} both fit this interface.
 */
@FunctionalInterface
public interface ConfigSource {

    Object get(String path);

    default String getString(String path, String def) {
        Object value = get(path);
        return value == null ? def : String.valueOf(value);
    }

    default int getInt(String path, int def) {
        return get(path) instanceof Number number ? number.intValue() : def;
    }

    default double getDouble(String path, double def) {
        return get(path) instanceof Number number ? number.doubleValue() : def;
    }

    default boolean getBoolean(String path, boolean def) {
        return get(path) instanceof Boolean bool ? bool : def;
    }

    default List<String> getStringList(String path) {
        return get(path) instanceof List<?> list ? list.stream().map(String::valueOf).toList() : List.of();
    }
}
