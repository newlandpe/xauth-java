package com.chernegasergiy.xauth.common.i18n;

import com.chernegasergiy.xauth.common.platform.PlatformSender;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Properties;

/**
 * Translates message keys using the bundled {@code lang/<locale>.properties} catalogs.
 * Placeholders such as {@code {player_name}} are replaced from name/value argument pairs.
 */
public final class Translator {

    private static final String FALLBACK_LOCALE = "en_US";
    private static final String[] BUNDLED_LOCALES = {"en_US", "uk_UA", "id_ID"};

    private final Map<String, Properties> catalogs = new HashMap<>();
    private final String defaultLocale;

    public Translator(String defaultLocale) {
        for (String locale : BUNDLED_LOCALES) {
            Properties catalog = new Properties();
            try (InputStream in = Translator.class.getResourceAsStream("/lang/" + locale + ".properties")) {
                if (in != null) {
                    catalog.load(new InputStreamReader(in, StandardCharsets.UTF_8));
                }
            } catch (IOException ignored) {
                // A missing catalog falls back to the default locale.
            }
            catalogs.put(locale, catalog);
        }
        String normalized = normalize(defaultLocale);
        this.defaultLocale = catalogs.containsKey(normalized) ? normalized : FALLBACK_LOCALE;
    }

    /**
     * Translates for the sender's locale, or the default language when the sender has none.
     */
    public String translate(PlatformSender sender, String key, Object... args) {
        return format(resolve(sender == null ? null : sender.getLocale()), key, args);
    }

    /**
     * Translates for the configured default language, for kick messages before a player exists.
     */
    public String translateDefault(String key, Object... args) {
        return format(defaultLocale, key, args);
    }

    public boolean has(String key) {
        return lookup(defaultLocale, key) != null;
    }

    private String format(String locale, String key, Object... args) {
        String message = lookup(locale, key);
        if (message == null) {
            return key;
        }
        for (int i = 0; i + 1 < args.length; i += 2) {
            message = message.replace("{" + args[i] + "}", String.valueOf(args[i + 1]));
        }
        return message;
    }

    private String lookup(String locale, String key) {
        String message = catalogs.get(locale).getProperty(key);
        if (message == null) {
            message = catalogs.get(defaultLocale).getProperty(key);
        }
        if (message == null) {
            message = catalogs.get(FALLBACK_LOCALE).getProperty(key);
        }
        return message;
    }

    private String resolve(String locale) {
        String normalized = normalize(locale);
        if (normalized == null) {
            return defaultLocale;
        }
        if (catalogs.containsKey(normalized)) {
            return normalized;
        }
        String language = normalized.split("_", 2)[0] + "_";
        for (String candidate : BUNDLED_LOCALES) {
            if (candidate.startsWith(language)) {
                return candidate;
            }
        }
        return defaultLocale;
    }

    private static String normalize(String locale) {
        if (locale == null || locale.isBlank()) {
            return null;
        }
        String[] parts = locale.trim().replace('-', '_').split("_", 2);
        String language = parts[0].toLowerCase(Locale.ROOT);
        return parts.length == 2 ? language + "_" + parts[1].toUpperCase(Locale.ROOT) : language;
    }
}
