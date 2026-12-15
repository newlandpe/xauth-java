package com.chernegasergiy.xauth.common.form;

import com.chernegasergiy.xauth.common.platform.PlatformPlayer;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import java.util.function.IntFunction;

/**
 * A Bedrock custom form that each platform renders with its own form API.
 * Submitted values are keyed by the {@code id} of each input and toggle.
 */
public record XAuthForm(
        String title,
        List<Element> elements,
        BiConsumer<PlatformPlayer, Map<String, Object>> onSubmit,
        Consumer<PlatformPlayer> onClose
) {

    public sealed interface Element permits Label, Input, Toggle {}

    public record Label(String text) implements Element {}

    public record Input(String id, String label, String placeholder) implements Element {}

    public record Toggle(String id, String label, boolean defaultValue) implements Element {}

    /**
     * Passes the submitted values to {@link #onSubmit()}.
     *
     * @param response the platform's response value for each element index.
     */
    public void submit(PlatformPlayer player, IntFunction<Object> response) {
        Map<String, Object> values = new HashMap<>();
        for (int i = 0; i < elements.size(); i++) {
            Element element = elements.get(i);
            if (element instanceof Input input) {
                values.put(input.id(), response.apply(i));
            } else if (element instanceof Toggle toggle) {
                values.put(toggle.id(), response.apply(i));
            }
        }
        onSubmit.accept(player, values);
    }

    public void close(PlatformPlayer player) {
        onClose.accept(player);
    }
}
