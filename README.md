[![Stand With Ukraine](https://raw.githubusercontent.com/vshymanskyy/StandWithUkraine/main/banner-direct.svg)](https://stand-with-ukraine.pp.ua)

# <img src=".github/logo.png" align="right" width="128" alt="XAuth logo">XAuth (`xauth-java`) [![Build](https://github.com/newlandpe/xauth-java/actions/workflows/build.yml/badge.svg?branch=main)](https://github.com/newlandpe/xauth-java/actions/workflows/build.yml)

> [!CAUTION]
> **Experimental Software Notice**
>
> `xauth-java` is the Java port of [`xauth-pmmp`](https://github.com/newlandpe/xauth-pmmp): a thin client plugin for the centralized [`xauthd`](https://github.com/newlandpe/xauthd) authentication daemon over NDJSON-RPC.
>
> - Accounts, password hashes, brute-force lockouts, TOTP secrets, and sessions live in `xauthd`, not on the game server.
> - Only the Paper/Spigot plugin is tested against a live server, by the [end-to-end tests](#end-to-end-tests). The PowerNukkitX and Cloudburst plugins have not been tested live yet.

Authentication plugin for **Paper/Spigot** (Java Edition), **PowerNukkitX**, and **Cloudburst Nukkit** (Bedrock Edition) powered by the centralized [`xauthd`](https://github.com/newlandpe/xauthd) Rust daemon.

## Features

- **Centralized `xauthd` Authentication:** Registration, login, and TOTP 2FA run on `xauthd` through non-blocking NDJSON-RPC calls. The game server stores no passwords and runs no SQL.
- **Auto-Login Sessions:** Caches `xauthd` session JWTs in `sessions.json` and validates them on join with `ValidateSession`.
- **Dynamic Authentication Flows:** Follows `register_chain` and `login_chain` from `xauthd.toml`, and lets other plugins handle custom steps such as captchas.
- **Persistent Daemon Connection:** Keeps one TCP/TLS NDJSON-RPC socket open to multiplex RPC requests, receive `KICK_PLAYER`, `SEND_MESSAGE`, `REQUIRE_REAUTH`, and `FETCH_SCOPES` commands, and report joins and quits.
- **Player Protection & Restrictions:** Hides an unauthenticated player's inventory, forces survival mode, teleports them to a safe spot, hides them from other players, and blocks configurable actions until login completes.
- **GeoIP Protection:** Blocks or allows players by country with an ip-api.com lookup, and can block connections from local networks.
- **Bedrock Forms:** On PowerNukkitX and Cloudburst Nukkit, players can log in, register, and enter TOTP codes in forms instead of commands.
- **WaterdogPE Proxy Support:** Resolves real player IP addresses from `Waterdog_IP`/`Waterdog_XUID` JWT claims on PowerNukkitX and Cloudburst Nukkit, with optional enforcement against direct connections bypassing the proxy.
- **Admin Controls:** `/xauth` commands for account lookup, forced password changes, online session management, and configuration reload.
- **Multi-language Support:** Messages follow each player's client language (`en_US`, `uk_UA`, `id_ID`).

## Architecture

One Gradle build produces a plugin JAR per server. All adapters share the same core and differ only in how they talk to their server.

| Module | Contents |
| --- | --- |
| `:common` | Pure Java: the single-socket NDJSON-RPC client and protocol models, session token cache, authentication flow, commands, restrictions, and translations. |
| `:paper` | Adapter for Paper and Spigot 1.20+. Uses only the Bukkit API. |
| `:nukkit` | Adapter for PowerNukkitX 3.x (`org.powernukkitx` API). |
| `:cloudburst` | Adapter for Cloudburst Nukkit (`cn.nukkit` API). |

The core never imports server classes. Each adapter implements the `Platform` bridge (scheduling, players, state protection, visibility, titles, forms) and an `XAuthEventBus` that turns lifecycle callbacks into native events, then forwards its server's join, quit, chat, command, and block events to `XAuthCore`.

```text
Paper / PowerNukkitX / Cloudburst events ──▶ adapter (Platform, XAuthEventBus, listeners)
                                                    │
                                                    ▼
                                            :common XAuthCore ──NDJSON-RPC──▶ xauthd
```

Each JAR bundles Gson and relocates `com.google.*` under `com.chernegasergiy.xauth.libs`, so it does not clash with the server's own libraries.

> [!NOTE]
> PowerNukkitX 3 renamed the `cn.nukkit` packages to `org.powernukkitx`, so Bedrock servers need the JAR that matches their server: `XAuth-Nukkit` for PowerNukkitX and `XAuth-Cloudburst` for Cloudburst Nukkit.

## Prerequisites

1. **A running `xauthd` daemon:** set up [`xauthd`](https://github.com/newlandpe/xauthd) with its `rpc_address`, templates, and database.
2. **Java 17 or newer** for Paper/Spigot, **Java 21 or newer** for PowerNukkitX and Cloudburst Nukkit.
3. **Paper/Spigot 1.20+**, **PowerNukkitX 3.x**, or **Cloudburst Nukkit**.

## Installation

To get XAuth running on your Java or Cloudburst server, follow these steps:

1. Download `XAuth-Paper-<version>.jar`, `XAuth-Nukkit-<version>.jar`, or `XAuth-Cloudburst-<version>.jar` from [Releases](https://github.com/newlandpe/xauth-java/releases) or the latest [Build](https://github.com/newlandpe/xauth-java/actions/workflows/build.yml) run.
2. Put it in the server's `plugins/` folder, start the server once to generate `plugins/XAuth/config.yml`, then stop it.
3. Point `config.yml` at your `xauthd` instance:
   ```yaml
   xauthd:
     rpc_address: "127.0.0.1:50052"
     server_id: "java-1"
     rpc_secret: ""
     tls_ca_cert: ""
     request_timeout_seconds: 5
     reconnect_interval_seconds: 5
     auto_login_enabled: true
     auto_complete_unhandled_steps: false
   ```
4. Firewall `xauthd`'s NDJSON-RPC port (`50052`) or bind it to a private network, so only trusted game servers can reach it, and set a matching `rpc_secret` in `xauthd.toml` (`[network].rpc_secret`) and `config.yml`.
5. Start the server. The plugin opens the persistent NDJSON-RPC connection and sends `SERVER_START`.

## Configuration Split (`xauthd.toml` vs `config.yml`)

| Responsibility | Where to Configure |
| --- | --- |
| Database, password hashing, rate limiting, TOTP requirement, `register_chain` / `login_chain`, session IP check | `xauthd.toml` |
| `xauthd` endpoint and `server_id`, auto-login, login timeout, titles, forms, restrictions, safe teleport, visibility, IP join limit, GeoIP, WaterdogPE (`waterdog-fix`) | `plugins/XAuth/config.yml` |

`/xauth reload` rereads `config.yml`. Changes to the `xauthd` connection settings apply after a server restart.

### Platform Differences

| Setting | Paper/Spigot | PowerNukkitX | Cloudburst Nukkit |
| --- | --- | --- | --- |
| `protection.protect_player_state` | Inventory, armor, off-hand, potion effects, XP | Inventory, armor, off-hand | Inventory, armor, off-hand |
| `protection.apply_blindness` | Supported | Ignored | Ignored |
| `restrictions.allow_inventory_transaction` | Inventory clicks | Item stack requests | Inventory transactions |
| `forms` | Ignored | Supported | Supported |
| `waterdog-fix` | Ignored | Supported | Supported |
| `geoip` | Blocks before login | Kicks after the lookup finishes | Blocks before login |

## Commands & Permissions

| Command | Permission | Default | Description |
| --- | --- | --- | --- |
| `/register <password> <confirm>` | `xauth.command.register` | `true` | Complete the `register` step in `xauthd`. |
| `/login <password>` | `xauth.command.login` | `true` | Complete the `password` step in `xauthd`. |
| `/totp <code>` | `xauth.command.totp` | `true` | Complete the `totp` 2FA step in `xauthd`. |
| `/logout` | `xauth.command.logout` | `true` | End the session on `xauthd` and re-enter the auth flow. |
| `/xauth help` | `xauth.command.admin` | `op` | Show admin subcommands. |
| `/xauth lookup <player>` | `xauth.command.admin` | `op` | Query player status from `xauthd` (`GetPlayerInfo`). |
| `/xauth forcepasswordchange <player>` | `xauth.command.admin` | `op` | Trigger `ForcePasswordChange` in `xauthd`. |
| `/xauth status <list\|end> [player]` | `xauth.command.admin` | `op` | Inspect or end an online player's session. |
| `/xauth reload` | `xauth.command.admin` | `op` | Reload `config.yml` and refresh visibility. |

> [!NOTE]
> Password resets and account unbans are managed centrally with `xauth-core admin reset-password` and `xauth-core admin unban` on the `xauthd` host.

## Developer API

### Public API (`XAuthAPI`)

External plugins can access the public API facade through the active plugin instance:

```java
import com.chernegasergiy.xauth.common.api.XAuthAPI;

// Paper / Spigot
XAuthAPI api = com.chernegasergiy.xauth.paper.XAuthPaperPlugin.getInstance().getApi();

// PowerNukkitX
XAuthAPI api = com.chernegasergiy.xauth.nukkit.XAuthNukkitPlugin.getInstance().getApi();

// Cloudburst Nukkit
XAuthAPI api = com.chernegasergiy.xauth.cloudburst.XAuthCloudburstPlugin.getInstance().getApi();

if (api != null && api.isAuthenticated("Steve")) {
    var online = api.getAuthenticatedPlayers();
    api.lookup("Steve").thenAccept(info -> { /* inspect player status */ });
}
```

`XAuthAPI` also exposes `registerAuthenticationStep(step)`, `completeAuthenticationStep(player, stepId)`, and `skipAuthenticationStep(player, stepId)`.

### Custom Authentication Steps

When `xauthd.toml` puts a custom step such as `captcha` in a chain, `xauthd` answers `next_action = "require_captcha"`. XAuth then calls the registered `AuthenticationStep` whose `getId()` returns `captcha`. The step is shared code: it receives a `PlatformPlayer`, and `handle()` returns the native player.

```java
import com.chernegasergiy.xauth.common.XAuthCore;
import com.chernegasergiy.xauth.common.auth.AuthenticationStep;
import com.chernegasergiy.xauth.common.platform.PlatformPlayer;

public final class CaptchaStep implements AuthenticationStep {

    private final XAuthCore xauth;

    public CaptchaStep(XAuthCore xauth) {
        this.xauth = xauth;
    }

    @Override
    public String getId() {
        return "captcha";
    }

    @Override
    public void start(PlatformPlayer player) {
        player.sendMessage("§eComplete the captcha to continue!");
        // After the player passes the check, report it to xauthd as step "captcha_complete":
        // xauth.flow().completeStep(player, getId());
        // Or skip it: xauth.flow().skipStep(player, getId());
    }
}
```

Register the step when your plugin enables:

```java
// Paper / Spigot
var xauth = (com.chernegasergiy.xauth.paper.XAuthPaperPlugin) getServer().getPluginManager().getPlugin("XAuth");
xauth.core().flow().registerAuthenticationStep(new CaptchaStep(xauth.core()));

// PowerNukkitX
var xauth = (com.chernegasergiy.xauth.nukkit.XAuthNukkitPlugin) getServer().getPluginManager().getPlugin("XAuth");
xauth.core().flow().registerAuthenticationStep(new CaptchaStep(xauth.core()));

// Cloudburst Nukkit
var xauth = (com.chernegasergiy.xauth.cloudburst.XAuthCloudburstPlugin) getServer().getPluginManager().getPlugin("XAuth");
xauth.core().flow().registerAuthenticationStep(new CaptchaStep(xauth.core()));
```

Add `depend: [XAuth]` (or `softdepend`) to your `plugin.yml` so XAuth enables first.

### Events

All adapters fire the same events: as Bukkit events in `com.chernegasergiy.xauth.paper.event`, as PowerNukkitX events in `com.chernegasergiy.xauth.nukkit.event`, and as Cloudburst Nukkit events in `com.chernegasergiy.xauth.cloudburst.event`. Every player lifecycle event has `getPlayer()`; `FetchScopesEvent` fires for offline players as well, so it always provides `getUsername()` and a nullable `getPlayer()`.

| Event | Cancellable | When and what |
| --- | --- | --- |
| `PlayerPreAuthenticateEvent` | Yes | After `xauthd` completes the chain, before the player is marked authenticated. `getLoginType()`; `disallow(kickMessage)` restores the player's state and kicks them. |
| `PlayerAuthenticateEvent` | No | After authentication, session caching, and state restore. `getLoginType()` returns `MANUAL`, `AUTO`, or `REGISTRATION`. |
| `PlayerRegisterEvent` | No | After a registration flow, right before `PlayerAuthenticateEvent`. |
| `PlayerAuthenticationFailedEvent` | No | After a failed step. `getFailedAttempts()` counts failures in the current flow. |
| `PlayerDeauthenticateEvent` | No | On `/logout`, `/xauth status end`, or disconnect. `isQuit()` tells them apart. |
| `PlayerAuthActionEvent` | Yes | An unauthenticated player tries an action that `config.yml` allows: cancelling blocks it. For `COMMAND`, it fires for commands outside `allowed_commands`, and cancelling lets the command run. `getActionType()`. |
| `FetchScopesEvent` | No | `xauthd` needs custom OAuth2 scopes (`FETCH_SCOPES`) for an online or offline player (`getUsername()`, nullable `getPlayer()`). Fill them via `setScopeValue(scope, value)` or `setScopeValueAsync(scope, future)` (2.5s timeout); XAuth answers with `SCOPE_DATA_RESPONSE`. |

On Paper, `PlayerAuthActionEvent` for chat fires asynchronously, like the chat event itself.

```java
// Paper example
@EventHandler
public void onFetchScopes(FetchScopesEvent event) {
    String username = event.getUsername();
    if (event.hasRequestedScope("economy:balance")) {
        event.setScopeValueAsync("economy:balance", database.loadBalanceAsync(username));
    }
    if (event.hasRequestedScope("guilds:name")) {
        event.setScopeValue("guilds:name", "Warriors");
    }
}
```

## Building from Source

```bash
./gradlew build
```

The plugin JARs land in `paper/build/libs/`, `nukkit/build/libs/`, and `cloudburst/build/libs/`.

## End-to-End Tests

`e2e/` starts `xauthd` and a Spigot or Paper server with the Paper JAR, then joins with [mineflayer](https://github.com/PrismarineJS/mineflayer) bots and runs the scenarios in [`e2e/scenarios.js`](e2e/scenarios.js):

- Registration, login, auto-login, and `/logout`, and the kick for a player who never logs in.
- Restrictions before login: chat, commands, breaking blocks, and opening chests.
- Hiding unauthenticated players, and the teleport to the safe spot and back.
- The xauthd account lock after too many wrong passwords, and commands sent for the wrong step.
- The `/xauth` console commands, the kick while `xauthd` is down and recovery after it restarts, and `max_joins_per_ip` after `/xauth reload`.

The [End-to-end](.github/workflows/e2e.yml) workflow runs them on every push and pull request against Spigot 1.20.4 and Paper 1.20.4, 1.21.11, and 26.1.2.

To run them locally, you need Node.js, a server JAR (a [Paper download](https://papermc.io/downloads/paper) or a Spigot JAR built with [BuildTools](https://www.spigotmc.org/wiki/buildtools/)), and an `xauthd` binary built from [its repository](https://github.com/newlandpe/xauthd):

```bash
./gradlew :paper:build
cd e2e
npm ci
XAUTHD_BIN=/path/to/xauthd/target/release/xauth-core \
XAUTHD_TEMPLATES=/path/to/xauthd/templates \
SERVER_JAR=/path/to/paper-1.21.11.jar \
MINECRAFT_VERSION=1.21.11 \
npm test
```

The tests use ports `25565`, `50052`, and `8080`. Server and `xauthd` logs stay in `e2e/work/`.

## Translations

XAuth translations are coordinated in the [NewLand Translations project](https://weblate.fyennyi.pp.ua/engage/xauth/). Both plugin implementations are available there as separate components:

- **Java** contains the messages used by `xauth-java`.
- **PocketMine-MP** contains the messages used by `xauth-pmmp`.

Choose a language and the **Java** component to translate this plugin. In Weblate, you can fill in missing messages or improve existing translations without cloning the repository. The project also includes a shared glossary to keep XAuth terminology consistent across both implementations.

## Contributing

Contributions are welcome and appreciated! Here's how you can contribute:

1. Fork the project
2. Create your feature branch (`git checkout -b feature/AmazingFeature`)
3. Commit your changes (`git commit -m 'Add some AmazingFeature'`)
4. Push to the branch (`git push origin feature/AmazingFeature`)
5. Open a Pull Request

Please make sure to update tests as appropriate and adhere to the existing coding style.

## License

This project is licensed under the CSSM Unlimited License v2.0 (CSSM-ULv2). Please note that this is a custom license. See the [LICENSE](LICENSE) file for details.
