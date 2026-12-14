# MineageNameTag

Standalone unlimited nametags for Spigot and Paper, adapted from TAB 4.1.9. The plugin descriptor credits **DebuffPvP**. The original armor stand and text-formatting code retains its Apache 2.0 attribution to NEZNAMY and TAB contributors.

## Supports

- Spigot/Paper on **1.8.x or 1.12.x only**. Other server families are rejected before configuration, packet-library injection or rendering starts.
- PacketEvents 2.14.0 and required text libraries are included in MineageNameTag. Bukkit and the server's Netty runtime are supplied by Spigot/Paper. The bundled update checker is disabled, so changes to the bundled PacketEvents arrive through MineageNameTag releases. Keep a separate PacketEvents installation if one of your other plugins requires it.
- Optional same-server TAB. The bridge was checked against the complete API sources in the supplied **TAB 4.1.9, 5.0.0, 6.2.0 and standalone TAB API 6.1.2** archives. TAB's installed plugin supplies its API; a separate TAB API JAR is not installed on the server.
- Optional PlaceholderAPI, LuckPerms, Vault, LibsDisguises, PremiumVanish, SuperVanish and Floodgate for the corresponding nametag integrations.
- Use the Java version required by your server and its dependencies. MineageNameTag's compiled classes target Java 8. Rebuilding and running the included tests requires JDK 21 and Maven 3.9.x.

The server and client allowlist contains only 1.8 and 1.12. Versions 1.20 and 1.21 remain excluded; 1.9–1.11, 1.13–1.19 and every other family remain excluded. Clients in excluded families receive no MineageNameTag armor stands when connecting through protocol translators. Their original team visibility is retained. Clients using supported families can still see tags belonging to other players, regardless of those players' own client versions.

Folia, Fabric servers and proxy installations are outside this build's supported scope. Packet behavior is tested for representative versions 1.8.8 and 1.12.2. The renderer uses legacy living-entity spawn, string-name metadata and teleport packets. Modern component metadata, position-sync packets, swimming poses and strider height handling have been removed. The source compiles against Spigot 1.12.2 with Java 8 bytecode. PacketEvents retains its general protocol catalog internally; that does not expand MineageNameTag's allowlist.

TAB 4.1.9 queried ViaVersion's API directly. This build obtains the client version from its embedded PacketEvents instance; it does not implement a separate direct ViaVersion/ViaRewind API adapter. ProtocolLib, ProtocolSupport, ViaVersion, ViaBackwards, ViaRewind and Geyser-Spigot are optional load-order dependencies for the embedded injector. An external PacketEvents installation is also an optional load-order dependency; MineageNameTag uses its own copy. Translator combinations still require a live check. PremiumVanish and LibsDisguises visibility adapters are retained, and an explicit SuperVanish adapter is added alongside the generic Bukkit visibility/`vanished` metadata checks. PlaceholderAPI relational calls preserve TAB's viewer-first, tag-owner-second argument order.

## Features

- Multiple configured lines above and below player names, with group and player overrides and a default health line.
- Per-viewer toggle for displaying other players' eligible nametags.
- Optional TAB formatting and visibility integration, plus animations and PlaceholderAPI placeholders.
- Validated config reloads keep the active renderer when the new inputs are invalid.
- Bundled, relocated PacketEvents 2.14.0 and a separate public API for plugin hooks.

MineageNameTag handles nametags. An installed TAB instance continues to manage its tablist, sorting, scoreboard, and bossbar features.

## Installation

1. Stop the backend server, replace any older MineageNameTag JAR with `MineageNameTag.jar` in its `plugins` folder, and keep your existing TAB installation if you use it. MineageNameTag needs no separate PacketEvents installation. The `-api.jar` is for developers and does not go in the server's plugins folder.
2. Start the server. MineageNameTag generates only `plugins/MineageNameTag/config.yml`. TAB retains its own `groups.yml`, `users.yml`, `animations.yml` and `messages.yml`. Shared settings are read from TAB rather than repeated locally.
3. Existing MineageNameTag companion files migrate automatically into `config.yml`. Every existing config file is backed up under `plugins/MineageNameTag/backups/before-single-config-<timestamp>-<id>/`. Custom formats, scoped player/group values, animations and messages are retained; the four old companion files are retired only after the combined config is validated and saved. Earlier embedded configs remain supported. The previous five-file layout gave standalone values precedence; after migration, `config.yml` values take precedence if an old file is reintroduced. An empty internal `.single-config` file records the completed migration; it has no settings to edit.
4. On TAB 4.x, set `scoreboard-teams.unlimited-nametag-mode.enabled: false` in **TAB's** `config.yml`, then run `/tab reload`. MineageNameTag suspends its own renderer while TAB's old unlimited feature is active. Keep `scoreboard-teams.enabled: true` in TAB for its team sorting and collision handling.
5. Inspect `config.yml` and use `/mnt reload` after editing it or shared TAB settings. Run `/tab reload` as well when changing TAB files. MineageNameTag validates all relevant inputs before replacing the active renderer. Viewing other players' nametags starts enabled. Use `/mnt toggle` to switch viewing off or on for yourself.

## Commands

The registered command is `/mineagenametag` with the alias `/mnt`.

| **Command** | **Description** |
| --- | --- |
| `/mineagenametag`, `/mnt` | Show usage for the subcommands available to the sender. |
| `/mineagenametag reload`, `/mnt reload` | Validate the main config and shared TAB inputs, then reload the renderer. Available in game and from the console. |
| `/mineagenametag toggle`, `/mnt toggle` | Toggle whether you see other players' nametags. In game only. |

Missing, unknown or extra arguments use `messages.IncorrectUsage`. The plugin substitutes the slash-command syntax for `%usage%`. Operators and senders with `mineage.admin` see `/mineagenametag <toggle,reload>`. Players with only `mineagenametag.toggle` see `/mnt toggle`. The bundled template is `&cUSAGE: %usage%`. Older configs without that entry show only the command syntax. Permission denials use `messages.NoPermissions`, which defaults to `&cInsufficient Permission`. Tab completion lists the subcommands available to the sender.

## Permissions

| **Permission** | **Description** | **Default** |
| --- | --- | --- |
| `mineage.admin` | Reload the plugin and see admin usage. | Operator access enforced in code |
| `mineagenametag.toggle` | Toggle your own view of nametags. | Operator |
| `mineagenametag.group.<group>`, `tab.group.<group>` | Supply a fallback group when `assign-groups-by-permissions` is enabled and TAB supplies no group. | Depends on permission setup |
| `mineagenametag.seevanished`, `tab.seevanished` | Pass the generic vanished-metadata visibility check. Disguise, vanish plugin, and other visibility rules can also apply. | Depends on permission setup |

Operators can use both subcommands even if a permissions plugin denies a node.

## Placeholders

| PlaceholderAPI placeholder | Description |
| --- | --- |
| `%mineagenametag_hidden%` | Returns `true` when the player has toggled off their view of other players' nametags. Defaults to `false`. |

These built-in tokens can be used in nametag lines, conditions, and animations as applicable. The player values refer to the owner of the nametag.

| Nametag token | Description |
| --- | --- |
| `%player%`, `%displayname%` | The account name and Bukkit display name. |
| `%world%`, `%group%` | The player's world and resolved group. |
| `%health%`, `%ping%` | Health rounded up to a whole number, and ping in milliseconds. |
| `%online%`, `%worldonline%` | Players online on the server and players visible to the tag owner in their world. |
| `%gamemode%`, `%bedrock%` | Numeric Bukkit game mode and whether the player was detected as a Bedrock client. |
| `%player-version-id%`, `%player-version%` | The client's protocol number and display version, or `0` and `unknown` when unavailable. |
| `%date%`, `%time%` | The current date and time using the configured formats, locale, and offset. |
| `%server%` | Returns `N/A` in this backend plugin. |
| `%animation:<name>%`, `%condition:<name>%` | The current animation frame or the text resolved by the named condition. |
| `%luckperms-prefix%`, `%luckperms-suffix%` | The player's prefix and suffix from the LuckPerms integration. |
| `%vault-prefix%`, `%vault-suffix%` | The player's prefix and suffix from the Vault chat integration. |
| `%usage%` | The appropriate command syntax in `messages.IncorrectUsage`. |

Other installed PlaceholderAPI expansions can supply values to nametag lines. Relational placeholders receive the tag viewer first and the tag owner second.

## Configuration

**MineageNameTag has one active configuration file: `config.yml`.** TAB 6.2.0 already has all four companion files. MineageNameTag reads their shared nametag settings from TAB and keeps feature-specific values or intentional overrides inside its own main config.

| TAB file | Reused by MineageNameTag | Local values in MineageNameTag `config.yml` |
| --- | --- | --- |
| `groups.yml` | Group/default and per-world tag prefix/suffix; TAB's API provides current values. | `Groups` under `Unlimited-Name-Tag-Mode` for rank-specific names, extra lines and intentional prefix/suffix overrides. |
| `users.yml` | Player/UUID tag prefix/suffix, through TAB's settings/API. | `users:` for custom player/UUID names, extra lines and overrides. |
| `animations.yml` | Shared named animation definitions, including `ServerName`. | `animations:` for unique local definitions or intentional overrides. |
| `messages.yml` | TAB 6's `nametag.view-shown` and `nametag.view-hidden` as shared on/off fallbacks, with older TAB message-key support. | `messages.Nametag-Enable` and `messages.Nametag-Disable` control viewer toggle feedback. |

The bundled config sets the default below-name line to `%health%&c❤`. TAB integration, prefix/suffix inheritance and visibility synchronization are enabled automatically. Existing custom definitions stay embedded in `config.yml` after migration. Backups retain the original bytes and comments.

When TAB is installed and enabled on the same server, shared team flags/disable conditions, date/time/locale, conditions, placeholder output replacements, refresh intervals, group-selection settings, permission refresh, debug, animations and nametag-view messages are read from TAB at startup and `/mnt reload`. TAB's files are never rewritten. Older explicit `tab-compatibility` overrides remain supported; all three options default to `true` when absent. See [TAB-CONFIGURATION.md](TAB-CONFIGURATION.md) for the complete comparison.

Configuration errors name the file and setting. YAML parse errors include a line and column when available. The console warns about unused line names under `Groups`, such as a misspelled `belowname`. A failed `/mnt reload` reports the cause in chat and in the server log while the current renderer keeps using its loaded configuration.

The effective order is built-in fallback values, then shared TAB values, then explicit MineageNameTag overrides. Each named condition, replacement map or animation is overridden as a complete definition. With TAB active, deleting a shared animation or condition keeps it deleted. Without TAB, internal legacy defaults keep the extracted feature usable without generating duplicated settings. Local blank values and empty mappings remain supported.

TAB 6's `placeholder-refresh-intervals` key is recognized. Older `placeholderapi-refresh-intervals` entries migrate to it; the modern key wins when both exist. Conditions accept `true`/`false` and legacy `yes`/`no` branches. Named TAB animations can be used directly in nametag text, such as `%animation:ServerName%`, without copying their definitions.

The generated renderer options are under `scoreboard-teams.Unlimited-Name-Tag-Mode`.

| Option | Purpose |
| --- | --- |
| `Enabled` | Enables the extracted armor stand renderer. |
| `Disable-On-Boats` | Suppresses armor stand names while riding a boat. |
| `dynamic-lines` | Defines named lines in top-to-bottom order. The `nametag` line combines `tagprefix`, `customtagname` and `tagsuffix`. Empty visible text collapses, with 0.26 blocks between remaining lines. |
| `Line-Height` | Vertical offset of the dynamic lines from the regular nametag height, in blocks. Defaults to `0.0`. |
| `Groups` | Sets text per group. Each line falls back to `Default` when the matching group omits it. |

Existing lowercase renderer options are supported, including `static-lines` for lines at fixed offsets.

The related team options remain supported: `enabled`, `enable-collision`, `invisible-nametags`, `can-see-friendly-invisibles` and `disable-condition` are read from TAB; `anti-override` remains local to MineageNameTag. With an active TAB nametag manager, TAB's team formatting, sorting, collision and friendly-invisibility flags are preserved; MineageNameTag changes the visibility field to hide the vanilla name under the armor stand name. Configure team collision and friendly flags in TAB in that arrangement. Without an active TAB manager, MineageNameTag uses its own packet teams and these settings.

The empty extra `unlimited-nametag-mode.disable-condition` is not generated. MineageNameTag follows TAB's `scoreboard-teams.disable-condition`. An older empty-string extra entry is retired on load, with the original config backed up first. Nonempty custom extra rules remain supported; omitting the extra rule imposes no additional disable condition.

The former hidden `always-visible` option is hardcoded to `false`. Normal disguise, boat, game-mode and hiding checks always apply, together with TAB's per-viewer visibility rules. The generated config contains neither the setting nor its comments. Existing true/false entries in MineageNameTag's config are removed with an exact backup on load.

`Groups` holds `tagprefix`, `customtagname`, `tagsuffix` and any configured custom line. Add each rank at the same indentation as `Default`, using the player's primary group name. Group names are case-insensitive. Use `belowname: ""` to hide the line for a specific rank. Existing top-level `groups:`, `users:` and `per-world` overrides are supported.

For example, add `VIP` under the existing `Groups` section in MineageNameTag's `config.yml`.

```yaml
scoreboard-teams:
  Unlimited-Name-Tag-Mode:
    Groups:
      Default:
        belowname: "%health%&c❤"
      VIP:
        belowname: "&6%health%❤"
```

Animation definitions (`change-interval`, `texts`), conditions, output replacements, PlaceholderAPI refresh intervals, date/time settings, permission refresh and group assignment options support nametag text. TAB's legacy `&` colors, hex formats, gradients and MiniMessage input are accepted by the formatting helpers and converted to the legacy colors available to 1.8/1.12 clients.

The bridge automatically uses TAB's configured or temporary tag prefix/suffix. It uses TAB 6's `getOriginalRawPrefix`/`getOriginalRawSuffix` when available and the older getters on TAB 4/5, preserving raw placeholders and temporary overrides. An explicit local prefix/suffix takes precedence, including an intentional blank value; removing it returns to TAB's API value. An older explicit `tab-compatibility.use-tab-prefix-suffix: false` override still selects MineageNameTag's local/fallback prefix and suffix throughout. `customtagname` and additional lines come from MineageNameTag. TAB's `customtabname`, `tabprefix` and `tabsuffix` belong to its tablist feature and are not copied into nametag formats.

TAB hide, per-viewer hide, viewer toggle and team-pause states are observed automatically. An older explicit `tab-compatibility.respect-tab-visibility: false` override remains supported. With an active bridge, MineageNameTag also reads each viewer's original team visibility before replacing it to suppress the vanilla name. This covers TAB 6 command, condition and opaque-occlusion hides that its API hide queries do not report. The membership index follows profile names and team changes. MineageNameTag's own replacement visibility does not feed back into armor-stand hiding, and the original team state is carried across `/mnt reload`. See [TAB-6-COMPATIBILITY.md](TAB-6-COMPATIBILITY.md) for the supplied archive comparison and fixes.

MineageNameTag registers an expansion for **`%mineagenametag_hidden%`** when PlaceholderAPI is installed and enabled. Registration is automatic. Both the retired local `placeholderapi.register-expansion` key and the older local `placeholders.register-tab-expansion` key are removed on load, with the original config backed up before saving. TAB manages its own expansion switch. Set `debug: true` for startup and reload details about the server, version policy, line definitions and TAB bridge.

The viewer toggle uses `messages.Nametag-Enable` and `messages.Nametag-Disable`, including intentional blanks. Legacy `nametag-toggle-on` and `nametag-toggle-off` still work. Older message keys, including those from the retired preview feature, migrate automatically with an exact backup. Removing the local message lets TAB supply it when available. After a successful `/mnt reload`, the plugin sends the newly loaded `messages.Reload`.

Every player starts with viewing enabled for other players' nametags. Players see other eligible players' tags, including when those players are riding a vehicle. Normal TAB, disguise, boat, invisibility and client-version visibility rules apply. Players with `mineagenametag.toggle` and server operators can change their own viewer state with `/mnt toggle`. Reconnecting or reloading resets the viewer state to enabled.

When upgrading, replace the JAR and restart. The retired expansion switches and `always-visible` setting are removed automatically, regardless of their old values, while unrelated custom settings are preserved. The old `config-version` value is read once to select the appropriate upgrade, then removed with a backup; subsequent migration tracking uses the internal `.single-config` marker. You can remove the old `tab-compatibility` section to use automatic integration; no replacement section is needed. `always-visible` is fixed to `false` in code.

## Building from source

Run `mvn clean package` using JDK 21. The installable plugin is built at `target/MineageNameTag-1.0.0.jar`. Maven Shade also generates an `original-...jar` as an intermediate file. `target/MineageNameTag-1.0.0-api.jar` contains only the public integration API and its notices. The compile-time Bukkit dependency is Spigot 1.12.2 and is supplied by the server at runtime. PacketEvents and text libraries are bundled and relocated; TAB is accessed through its public API. PacketEvents loads in `onLoad`, initializes in `onEnable` and terminates after nametag cleanup in `onDisable`. Config reload keeps the packet runtime alive.

## Public API

The extracted interfaces live in `me.mineage.nametag.api`. **Public API version 1** is separate from the plugin's implementation version and the bundled PacketEvents version. `MineageNameTagAPI.getApiVersion()` returns `1`. Public method signatures from MineageNameTag 1.0.0 are preserved and checked by the test suite. The deprecated `NameTagPreview` service and `MineageNameTagAPI.setNameTagPreview` method are no-ops retained for binary compatibility.

Compile against `MineageNameTag-1.0.0-api.jar` with Maven `provided` or Gradle `compileOnly`, and against the Bukkit API for your target server. Do not shade MineageNameTag's API classes or compile a hook against its engine/private `libs` packages. Declare `depend: [MineageNameTag]` or an optional dependency in the calling plugin's descriptor. Obtain the manager from `MineageNameTagAPI` on the Bukkit server thread:

```java
import me.mineage.nametag.api.MineageNameTagAPI;
import me.mineage.nametag.api.UnlimitedNameTagManager;

UnlimitedNameTagManager tags = MineageNameTagAPI.getNameTagManager();
tags.setLine(player, "abovename", "&6Champion");
tags.setName(player, "&aNickname");
tags.setPrefix(player, "&c[VIP] ");
// Pass null to a text setter to return to the configured value.
```

The line must be defined in `dynamic-lines` or `static-lines`. Setters are temporary per-player overrides. The manager also provides hide/show, per-viewer hide/show, collision, viewer toggle, pause/resume and armor stand enable/disable operations derived from the original API. Obtain a current manager when handling an action; a config reload replaces the renderer and resets temporary overrides. The API entry point throws `IllegalStateException` when the plugin is disabled.

API v1's compatibility policy preserves its published method signatures when packet internals change. Hooks that use this public API do not import or manage PacketEvents. A future breaking API change must use a new API contract version instead of silently changing v1. This boundary reduces integration maintenance; it cannot guarantee that future Minecraft changes, Bukkit changes, or an unrelated plugin's own behavior will never need an update. A protocol fix is delivered by replacing MineageNameTag's JAR.

Existing plugins that call TAB's removed `UnlimitedNameTagManager` must update their integration to this API. Installing MineageNameTag does not restore removed classes inside TAB 5's classloader.

## Validation and practical limits

See [VALIDATION.md](VALIDATION.md) for the exact automated checks and [UPSTREAM-MAPPING.md](UPSTREAM-MAPPING.md) for the extraction and option inventory. The package has been compiled and tested automatically, including a classloader smoke test with no external PacketEvents, TAB or PlaceholderAPI present. **A live Spigot/Paper server and Minecraft client session have not been run.** Visual alignment, movement, world transitions and third-party plugin combinations still need a staging-server check.

TAB's original same-tick armor stand respawn limitation on a 1.8.0 client is retained; prefer the final 1.8 client release. Teams containing a mixture of controlled players and unrelated entities keep their original visibility, so such external shared teams may leave a duplicate vanilla name. Bedrock detection is available for conditions, but Bedrock client rendering through Geyser is not tested.

## License

The combined plugin distribution follows PacketEvents' [GPL-3.0-or-later license](LICENSE). TAB-derived files retain their [Apache 2.0 license](LICENSE-TAB) and [NOTICE](NOTICE); the separately distributed developer API is also [Apache 2.0](LICENSE-API), as described in [NOTICE-API](NOTICE-API). Bundled Adventure, Examination, bStats and Gson retain their [third-party notices](THIRD-PARTY-NOTICES). The source project includes the tests, complete original API sources from all four supplied TAB/API archives as test fixtures, and unmodified bundled-library source archives with their build files in [vendor/sources](vendor/README.md).
