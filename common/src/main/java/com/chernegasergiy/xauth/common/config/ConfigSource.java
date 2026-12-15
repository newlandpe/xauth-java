package com.chernegasergiy.xauth.common.config;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Read access to a platform's YAML configuration by dotted path, such as {@code "xauthd.grpc_address"}.
 * Bukkit's {@code FileConfiguration::get} and Nukkit's {@code Config::get} both fit this interface.
 * {@link #getStringMap(String)} needs a section as a {@link Map} with full keys, which Nukkit returns and Paper converts.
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

    default Map<String, String> getStringMap(String path) {
        if (!(get(path) instanceof Map<?, ?> map)) {
            return Map.of();
        }
        Map<String, String> result = new LinkedHashMap<>();
        map.forEach((key, value) -> result.put(String.valueOf(key), String.valueOf(value)));
        return result;
    }
}
