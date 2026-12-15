package com.chernegasergiy.xauth.common.command;

import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.auth.AuthenticationContext;
import com.chernegasergiy.xauth.common.exception.AuthStepException;
import com.chernegasergiy.xauth.common.exception.DaemonUnavailableException;
import com.chernegasergiy.xauth.common.exception.NotRegisteredException;
import com.chernegasergiy.xauth.common.exception.XAuthException;
import com.chernegasergiy.xauth.common.i18n.Translator;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;
import com.chernegasergiy.xauth.common.platform.PlatformSender;
import com.chernegasergiy.xauth.grpc.PlayerInfoResponse;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Collection;
import java.util.Locale;
import java.util.logging.Level;

/**
 * Implements {@code /register}, {@code /login}, {@code /totp}, {@code /logout}, and {@code /xauth}
 * once for every platform. Adapters only forward the command name and arguments.
 */
public final class XAuthCommands {

    public static final String ADMIN_PERMISSION = "xauth.command.admin";
    private static final DateTimeFormatter DATE_FORMAT =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault());

    private final XAuthCore core;

    public XAuthCommands(XAuthCore core) {
        this.core = core;
    }

    /**
     * @return {@code false} when the command does not belong to XAuth.
     */
    public boolean dispatch(PlatformSender sender, String command, String[] args) {
        switch (command.toLowerCase(Locale.ROOT)) {
            case "register" -> register(sender, args);
            case "login" -> login(sender, args);
            case "totp" -> totp(sender, args);
            case "logout" -> logout(sender);
            case "xauth" -> admin(sender, args);
            default -> {
                return false;
            }
        }
        return true;
    }

    private void register(PlatformSender sender, String[] args) {
        PlatformPlayer player = requireStep(sender, "require_register", "messages.register_not_expected");
        if (player == null) {
            return;
        }
        if (args.length != 2) {
            player.sendMessage(t(player, "messages.register_usage"));
            return;
        }
        if (!args[0].equals(args[1])) {
            player.sendMessage(t(player, "messages.password_mismatch"));
            return;
        }
        submit(player, "register", args[0]);
    }

    private void login(PlatformSender sender, String[] args) {
        PlatformPlayer player = requireStep(sender, "require_password", "messages.login_not_expected");
        if (player == null) {
            return;
        }
        if (args.length != 1) {
            player.sendMessage(t(player, "messages.login_usage"));
            return;
        }
        submit(player, "password", args[0]);
    }

    private void totp(PlatformSender sender, String[] args) {
        PlatformPlayer player = requireStep(sender, "require_totp", "messages.totp_not_expected");
        if (player == null) {
            return;
        }
        if (args.length != 1) {
            player.sendMessage(t(player, "messages.totp_usage"));
            return;
        }
        submit(player, "totp", args[0]);
    }

    private void logout(PlatformSender sender) {
        if (!core.config().logoutCommandAllowed()) {
            sender.sendMessage(t(sender, "messages.logout_disabled"));
            return;
        }
        PlatformPlayer player = sender.asPlayer();
        if (player == null) {
            sender.sendMessage(t(sender, "messages.command_only_in_game"));
            return;
        }
        if (!core.auth().isAuthenticated(player)) {
            player.sendMessage(t(player, "messages.not_logged_in"));
            return;
        }
        core.auth().logout(player).whenComplete((ignored, error) -> {
            if (error != null || !player.isOnline()) {
                return;
            }
            player.sendMessage(t(player, "messages.logout_success"));
            core.flow().startFlow(player);
        });
    }

    private PlatformPlayer requireStep(PlatformSender sender, String expectedAction, String notExpectedKey) {
        PlatformPlayer player = sender.asPlayer();
        if (player == null) {
            sender.sendMessage(t(sender, "messages.command_only_in_game"));
            return null;
        }
        if (core.auth().isAuthenticated(player)) {
            player.sendMessage(t(player, "messages.already_logged_in"));
            return null;
        }
        AuthenticationContext context = core.flow().getContext(player);
        if (context == null || !expectedAction.equals(context.getCurrentAction())) {
            player.sendMessage(t(player, notExpectedKey));
            return null;
        }
        return player;
    }

    private void submit(PlatformPlayer player, String stepType, String input) {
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
                    player.sendMessage(message);
                }
            } else {
                player.sendMessage(t(player, "messages.unexpected_error"));
                core.platform().log(Level.SEVERE, "Unexpected error during " + stepType + " step: " + cause);
            }
        });
    }

    private void admin(PlatformSender sender, String[] args) {
        if (!sender.hasPermission(ADMIN_PERMISSION)) {
            return;
        }
        if (args.length < 1) {
            sender.sendMessage(t(sender, "messages.xauth_command_usage"));
            return;
        }
        switch (args[0].toLowerCase(Locale.ROOT)) {
            case "help" -> sender.sendMessage(t(sender, "messages.xauth_help_message"));
            case "lookup" -> lookup(sender, args);
            case "forcepasswordchange", "forcepass" -> forcePasswordChange(sender, args);
            case "status" -> status(sender, args);
            case "reload" -> {
                core.reload();
                sender.sendMessage(t(sender, "messages.xauth_reload_success"));
            }
            default -> sender.sendMessage(t(sender, "messages.xauth_unknown_subcommand"));
        }
    }

    private void lookup(PlatformSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage(t(sender, "messages.xauth_lookup_usage"));
            return;
        }
        String playerName = args[1];
        core.auth().lookup(playerName).whenCompleteAsync((info, error) -> {
            if (error != null) {
                sender.sendMessage(t(sender, "messages.unexpected_error"));
                return;
            }
            if (!info.getExists()) {
                sender.sendMessage(t(sender, "messages.player_not_registered", "player_name", playerName));
                return;
            }
            sender.sendMessage(t(sender, "messages.xauth_lookup_daemon_info",
                    "player_name", info.getUsername().isEmpty() ? playerName : info.getUsername(),
                    "is_banned", yesNo(info.getIsBanned()),
                    "has_2fa", yesNo(info.getHas2Fa()),
                    "last_ip", info.getLastIp().isEmpty() ? "N/A" : info.getLastIp(),
                    "last_login", formatLastLogin(info),
                    "failed_attempts", info.getFailedAttempts()));
        }, core.platform().mainThread());
    }

    private void forcePasswordChange(PlatformSender sender, String[] args) {
        if (args.length != 2) {
            sender.sendMessage(t(sender, "messages.xauth_forcepasswordchange_usage"));
            return;
        }
        String playerName = args[1];
        core.auth().forcePasswordChange(playerName).whenCompleteAsync((ignored, error) -> {
            if (error == null) {
                sender.sendMessage(t(sender, "messages.xauth_forcepasswordchange_success", "player_name", playerName));
            } else if (XAuthException.unwrap(error) instanceof NotRegisteredException) {
                sender.sendMessage(t(sender, "messages.player_not_registered", "player_name", playerName));
            } else {
                sender.sendMessage(t(sender, "messages.unexpected_error"));
            }
        }, core.platform().mainThread());
    }

    private void status(PlatformSender sender, String[] args) {
        if (args.length < 2) {
            sender.sendMessage(t(sender, "messages.xauth_status_usage"));
            return;
        }
        switch (args[1].toLowerCase(Locale.ROOT)) {
            case "list" -> {
                Collection<? extends PlatformPlayer> online = core.platform().getOnlinePlayers();
                sender.sendMessage(t(sender, "messages.xauth_status_list_header", "count", online.size()));
                for (PlatformPlayer player : online) {
                    String state = core.auth().isAuthenticated(player)
                            ? t(sender, "messages.xauth_status_authenticated")
                            : t(sender, "messages.xauth_status_unauthenticated");
                    sender.sendMessage("§f- " + player.getName() + ": " + state);
                }
            }
            case "end" -> endSession(sender, args);
            default -> sender.sendMessage(t(sender, "messages.xauth_status_unknown_subcommand"));
        }
    }

    private void endSession(PlatformSender sender, String[] args) {
        if (args.length != 3) {
            sender.sendMessage(t(sender, "messages.xauth_status_end_usage"));
            return;
        }
        PlatformPlayer target = core.platform().getPlayerExact(args[2]);
        if (target == null) {
            sender.sendMessage(t(sender, "messages.xauth_player_not_online"));
            return;
        }
        if (!core.auth().isAuthenticated(target)) {
            sender.sendMessage(t(sender, "messages.xauth_player_not_authenticated"));
            return;
        }
        core.auth().logout(target).whenComplete((ignored, error) -> {
            sender.sendMessage(t(sender, "messages.xauth_status_end_success", "player_name", target.getName()));
            if (target.isOnline()) {
                target.sendMessage(t(target, "messages.session_ended_by_admin"));
                core.flow().startFlow(target);
            }
        });
    }

    private static String yesNo(boolean value) {
        return value ? "Yes" : "No";
    }

    private static String formatLastLogin(PlayerInfoResponse info) {
        return info.getLastLogin() > 0 ? DATE_FORMAT.format(Instant.ofEpochSecond(info.getLastLogin())) : "N/A";
    }

    private String t(PlatformSender sender, String key, Object... args) {
        Translator translator = core.translator();
        return translator.translate(sender, key, args);
    }
}
