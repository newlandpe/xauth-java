package com.chernegasergiy.xauth.common.form;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.exception.AuthStepException;
import com.chernegasergiy.xauth.common.exception.DaemonUnavailableException;
import com.chernegasergiy.xauth.common.exception.XAuthException;
import com.chernegasergiy.xauth.common.form.XAuthForm.Element;
import com.chernegasergiy.xauth.common.form.XAuthForm.Input;
import com.chernegasergiy.xauth.common.form.XAuthForm.Label;
import com.chernegasergiy.xauth.common.form.XAuthForm.Toggle;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.logging.Level;

/**
 * Shows login, registration, and TOTP forms when {@code forms.enabled} is set and the platform supports forms.
 * A rejected step shows the form again with the error.
 */
public final class FormManager {

    private final XAuthCore core;

    public FormManager(XAuthCore core) {
        this.core = core;
    }

    /**
     * @return {@code true} when a form was shown, so the caller skips the title prompt.
     */
    public boolean sendLoginForm(PlatformPlayer player) {
        return core.config().formsEnabled() && sendLoginForm(player, null);
    }

    public boolean sendRegisterForm(PlatformPlayer player) {
        return core.config().formsEnabled() && sendRegisterForm(player, null);
    }

    public boolean sendTotpForm(PlatformPlayer player, String setupUri) {
        return core.config().formsEnabled() && sendTotpForm(player, setupUri, null);
    }

    private boolean sendLoginForm(PlatformPlayer player, String errorMessage) {
        List<Element> elements = header(player, "forms.login.content", errorMessage);
        elements.add(new Input("password",
                t(player, "forms.login.password_label"), t(player, "forms.login.password_placeholder")));

        return send(player, "forms.login.title", elements,
                values -> submit(player, "password", string(values, "password"), "form login",
                        error -> sendLoginForm(player, error)),
                () -> onClose(player, "messages.login_form_closed", () -> sendLoginForm(player, null)));
    }

    private boolean sendRegisterForm(PlatformPlayer player, String errorMessage) {
        boolean rulesToggle = core.config().formsRulesToggleEnabled();
        List<Element> elements = header(player, "forms.register.content", errorMessage);
        if (rulesToggle) {
            String rulesText = t(player, "forms.register.rules_text");
            if (!rulesText.isEmpty()) {
                elements.add(new Label(rulesText));
            }
            elements.add(new Toggle("rules_accepted", t(player, "forms.register.rules_toggle_label"), false));
        }
        elements.add(new Input("password",
                t(player, "forms.register.password_label"), t(player, "forms.register.password_placeholder")));
        elements.add(new Input("confirm_password",
                t(player, "forms.register.confirm_password_label"), t(player, "forms.register.confirm_password_placeholder")));

        return send(player, "forms.register.title", elements, values -> {
            if (rulesToggle && !Boolean.TRUE.equals(values.get("rules_accepted"))) {
                sendRegisterForm(player, t(player, "messages.form_register_rules_not_accepted"));
                return;
            }
            String password = string(values, "password");
            if (!password.equals(string(values, "confirm_password"))) {
                sendRegisterForm(player, t(player, "messages.password_mismatch"));
                return;
            }
            submit(player, "register", password, "form registration", error -> sendRegisterForm(player, error));
        }, () -> onClose(player, "messages.register_form_closed", () -> sendRegisterForm(player, null)));
    }

    private boolean sendTotpForm(PlatformPlayer player, String setupUri, String errorMessage) {
        List<Element> elements = new ArrayList<>();
        String content = setupUri != null
                ? t(player, "forms.totp.setup_content", "uri", setupUri)
                : t(player, "forms.totp.content");
        if (!content.isEmpty()) {
            elements.add(new Label(content));
        }
        if (errorMessage != null) {
            elements.add(new Label(errorMessage));
        }
        elements.add(new Input("code", t(player, "forms.totp.code_label"), t(player, "forms.totp.code_placeholder")));

        return send(player, "forms.totp.title", elements,
                values -> submit(player, "totp", string(values, "code").trim(), "TOTP form",
                        error -> sendTotpForm(player, setupUri, error)),
                () -> onClose(player, "messages.login_form_closed", () -> sendTotpForm(player, setupUri, null)));
    }

    private List<Element> header(PlatformPlayer player, String contentKey, String errorMessage) {
        List<Element> elements = new ArrayList<>();
        String content = t(player, contentKey);
        if (!content.isEmpty()) {
            elements.add(new Label(content));
        }
        if (errorMessage != null) {
            elements.add(new Label(errorMessage));
        }
        return elements;
    }

    private boolean send(PlatformPlayer player, String titleKey, List<Element> elements,
                         Consumer<Map<String, Object>> onSubmit, Runnable onClose) {
        XAuthForm form = new XAuthForm(t(player, titleKey), List.copyOf(elements),
                (ignored, values) -> onSubmit.accept(values), ignored -> onClose.run());
        return core.platform().sendForm(player, form);
    }

    private void onClose(PlatformPlayer player, String kickKey, Runnable reopen) {
        if (!player.isOnline() || core.auth().isAuthenticated(player)) {
            return;
        }
        if (core.config().formsKickOnClose()) {
            player.kick(t(player, kickKey));
        } else {
            reopen.run();
        }
    }

    private void submit(PlatformPlayer player, String stepType, String input, String description, Consumer<String> retry) {
        core.flow().submitStep(player, stepType, input).whenComplete((ignored, error) -> {
            if (error == null || !player.isOnline()) {
                return;
            }
            Throwable cause = XAuthException.unwrap(error);
            if (cause instanceof DaemonUnavailableException) {
                player.kick(t(player, "messages.daemon_unavailable"));
            } else if (cause instanceof AuthStepException stepError) {
                String message = core.flow().translateError(player, stepError);
                if (stepError.isFatal()) {
                    player.kick(message);
                } else {
                    retry.accept(message);
                }
            } else {
                retry.accept(t(player, "messages.unexpected_error"));
                core.platform().log(Level.SEVERE, "Unexpected error during " + description + ": " + cause);
            }
        });
    }

    private String t(PlatformPlayer player, String key, Object... args) {
        return core.translator().translate(player, key, args);
    }

    private static String string(Map<String, Object> values, String key) {
        Object value = values.get(key);
        return value == null ? "" : String.valueOf(value);
    }
}
