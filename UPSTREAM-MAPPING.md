# Extraction from TAB 4.1.9

Source of record: the supplied `TAB-4.1.9.zip`, archive commit `0827d083bf03181a08a88805afb6d4fcfc49a6cc`. The supplied `TAB-5.0.0.zip` is used to check the continuing public TAB integration after unlimited mode's removal.

MineageNameTag 1.0.0 supports the TAB 6.2.0 and standalone TAB API 6.1.2 bridges and Minecraft 1.8.x and 1.12.x. See [TAB-6-COMPATIBILITY.md](TAB-6-COMPATIBILITY.md) for archive identities, API changes and visibility and reload behavior.

TAB 6.2.0 retains its own five configuration files. MineageNameTag now generates only `config.yml`, reads shared settings from TAB, and keeps unlimited-mode-specific values and custom overrides in that main file. Previous local companion files migrate with a full backup and are retired after a validated save.

All runtime code uses `me.mineage.nametag`. No `me.neznamy` classes or TAB API classes are bundled in the plugin JAR. The unmodified TAB public interfaces included as test resources are only compiled into isolated test classloaders.

## Implementation mapping

Original paths below are relative to the TAB 4.1.9 source root. Destination paths are below `src/main/java/me/mineage/nametag`.

| Original implementation | Destination | Treatment |
| --- | --- | --- |
| `shared/.../backend/features/unlimitedtags/ArmorStand.java` | `engine/ArmorStand.java` | Directly ported core line visibility, metadata, movement and pose/vehicle height logic; adapters renamed. Color-only empty text detection and unsupported-client gates added. |
| `shared/.../backend/features/unlimitedtags/BackendArmorStandManager.java` | `engine/BackendArmorStandManager.java` | Ported line creation, 0.26-block spacing, empty-line collapse, spawning for other viewers and refresh. Guards duplicate viewer registration and untracked respawns. |
| `shared/.../features/nametags/unlimited/NameTagX.java`, `shared/.../backend/features/unlimitedtags/BackendNameTagX.java`, `bukkit/.../features/BukkitNameTagX.java` | `engine/NameTagEngine.java` | Feature behavior adapted to an independent Bukkit lifecycle, validated nametag configuration, viewer tracking and a same-server TAB bridge. |
| `shared/.../backend/features/unlimitedtags/PacketListener.java` | `packet/PacketListener.java` | Spawn, destroy, move, teleport and vehicle tracking adapted to PacketEvents. Network events queue updates for the Bukkit thread. Only legacy movement/teleport events are handled; modern position-sync handling is removed. |
| `shared/.../backend/features/unlimitedtags/VehicleRefresher.java` | `engine/VehicleRefresher.java` | Vehicle/boat transitions adapted to server-thread polling and packet tracking. |
| TAB platform NMS entity transport | `packet/EntityView.java`, `packet/EmbeddedPacketRuntime.java` | Replaced with privately bundled PacketEvents 2.14.0 wrappers and an owned lifecycle. Only 1.8 and 1.12 server schemas exist in MineageNameTag: living-entity spawn, string-name metadata, marker indexes 10/11 and legacy teleport. Every transport operation rejects unsupported server families. The dependency's general protocol catalog remains internal; eligibility is enforced by MineageNameTag. |
| TAB scoreboard-team integration | `packet/TeamController.java`, `hook/TabBridge.java` | Existing TAB team packets are retained; only nametag visibility changes. Original team data is restored during unload and carried across renderer reload. TAB 6's raw prefix/suffix getters are selected with older API fallbacks. Original per-viewer team visibility covers command/condition/opaque hides beyond API hiding. Public group/profile/hide/pause/collision calls remain bridged without importing TAB classes. |
| `shared/.../chat` color and gradient helpers | `chat/` | Copied and relocated; dependencies on TAB's global component cache removed. `text/Components.java` converts the resulting components for PacketEvents. |
| `shared/.../placeholders/PlaceholderReplacementPattern.java` | `text/PlaceholderReplacementPattern.java` | Copied and relocated, retaining exact/range/else/original-value replacement behavior. |
| TAB conditions, placeholders and animations | `text/Conditions.java`, `text/TextResolver.java` | Supporting syntax adapted for nametag text, optional PlaceholderAPI and independent caches. YAML 1.1 boolean keys accepted. |
| `api/.../nametag/NameTagManager.java`, `UnlimitedNameTagManager.java` | `api/NameTagManager.java`, `api/UnlimitedNameTagManager.java` | Interfaces ported to Bukkit `Player` arguments. `MineageNameTagAPI` provides the independent service entry point. API v1 preserves the 1.0.0 signatures and exposes no PacketEvents or engine types. The deprecated `NameTagPreview` service is a no-op for binary compatibility. An API-only developer artifact is packaged separately. |
| Shared permission, visibility and optional-plugin support | `hook/Hooks.java` | Public-method adapters for LuckPerms, Vault, LibsDisguises, vanish plugins and Floodgate. |
| TAB configuration/property manager | `config/ConfigurationFiles.java`, `config/SharedTabSettings.java`, `config/NameTagConfiguration.java`, `engine/Property.java` | A single local config with read-only inheritance from TAB and automatic migration of previous MineageNameTag companion files. Migration preserves custom local overrides and retires stock copies. Complete validation precedes staged writes, and incomplete replacements roll back using the backups. |

Names such as `NameTagX` describe TAB's old feature rather than a bundled TAB runtime. Proxy/Fabric implementations are excluded because the requested environment is a Spigot/Paper backend with TAB on that same server.

## Full option inventory

TAB 4.1.9's unlimited-mode options are handled as follows in this release:

- `scoreboard-teams.unlimited-nametag-mode.enabled`
- `scoreboard-teams.unlimited-nametag-mode.disable-on-boats`
- `scoreboard-teams.unlimited-nametag-mode.disable-condition` (nonempty custom rules remain supported; empty entries are retired)
- `scoreboard-teams.unlimited-nametag-mode.dynamic-lines`
- `scoreboard-teams.unlimited-nametag-mode.static-lines`
- `scoreboard-teams.unlimited-nametag-mode.always-visible` (now fixed to false in code and retired from existing local configs with an exact backup)

The supporting nametag settings remain supported at runtime. Shared options come from TAB when integration is enabled; custom local overrides can be kept in MineageNameTag's file set:

- Team handling: `scoreboard-teams.enabled`, `enable-collision`, `invisible-nametags`, `anti-override`, `can-see-friendly-invisibles`, `disable-condition`.
- Text properties include group/user `tagprefix`, `customtagname`, `tagsuffix`, `abovename`, `belowname` and arbitrary configured dynamic/static line names. `nametag` combines the prefix, name and suffix. `per-world` formats are selected at runtime. Existing `per-server` entries are retained as reference.
- Placeholders: `date-format`, `time-format`, `time-offset`, TAB 6 `locale`; `placeholder-output-replacements`; `placeholder-refresh-intervals.default-refresh-interval` and per-placeholder entries. The old `placeholderapi-refresh-intervals` name is normalized. MineageNameTag's expansion registers automatically when PlaceholderAPI is enabled; both previous local expansion switches are retired with backup.
- Text conditions: each named condition's `conditions`, `type`, `true` and `false` values, accepting legacy `yes` and `no` aliases. Inline condition operators are also supported.
- Animations: each selected animation's `change-interval` and `texts`.
- Group/permission support: `assign-groups-by-permissions`, `primary-group-finding-list`, `permission-refresh-interval`.
- Viewer toggle messages use `Nametag-Enable` and `Nametag-Disable`. The legacy `nametag-toggle-on` and `nametag-toggle-off` pair is supported. The five original preview and view message names migrate to that pair with exact backups.
- `debug` for startup/reload diagnostics.

Custom group/user formats, unique animations and command messages are stored under `groups:`, `users:`, `animations:` and `messages:` inside MineageNameTag's `config.yml`. TAB owns the shared prefix/suffix and animation definitions. The local toggle messages control feedback for `/mnt toggle`. If a local key is absent, TAB's matching view message supplies fallback text through the supported current or legacy keys. MineageNameTag generates one local file. See [TAB-CONFIGURATION.md](TAB-CONFIGURATION.md).

TAB integration, prefix/suffix inheritance and visibility synchronization are enabled automatically. The generated config omits `tab-compatibility`; older explicit `enabled`, `use-tab-prefix-suffix` and `respect-tab-visibility` overrides remain supported, with each defaulting to `true` when absent.

Configuration layout version 2 is hardcoded. The generated config omits `config-version` and its comments. An empty internal `.single-config` file records completed migration, preserving main-file precedence and preventing repeated stock-default cleanup. Retired MineageNameTag version keys are read once for backward migration and removed with a backup.

Every newly loaded player starts with nametag viewing enabled for other players' tags, subject to visibility checks. In game, players with `mineagenametag.toggle` or operator status can change their own viewer state with `/mnt toggle`. Reconnect and reload restore the default. Eligible nearby viewers receive tag movement for players riding vehicles.

The unlimited renderer defaults to enabled in this independent plugin. The extra unlimited disable condition is not generated because TAB's shared team disable condition already applies. Existing empty-string extra entries are retired with backup, and nonempty custom rules remain supported. The historical extra-condition value is excluded from effective defaults, including when the local renderer section is missing. Original shared defaults remain as an internal standalone fallback and as a migration reference. MineageNameTag always registers its own expansion when PlaceholderAPI is enabled. The former local `placeholderapi.register-expansion` and `placeholders.register-tab-expansion` switches are removed on load regardless of their values. TAB manages its own expansion switch.

## Deliberately excluded

Bossbars, scoreboard displays, tablist formatting, tablist objectives, below-name objectives, header/footer, tablist sorting algorithms, layout, spectator tablist handling, proxy synchronization and databases are outside this extraction. TAB's team names and entry order continue to carry its sorting when both plugins run together.

`VersionSupport` permits only 1.8 and 1.12 for server eligibility and client rendering. Versions 1.20/1.21 join the previously excluded families. Modern spawn/component metadata/position-sync paths, modern crouch offsets, Bukkit swimming pose calls and strider heights are removed from MineageNameTag's source. The intermediate metadata indexes and 1.14-specific viewer workaround remain removed. Elytra gliding is retained only for supported 1.12 servers. The source now compiles against the Spigot 1.12.2 API, with an explicit server guard around its gliding call because the 1.8 API predates that method.

This is an extracted and adapted implementation, not a byte-for-byte fork of TAB's full feature infrastructure. Removed TAB API classes are not injected into TAB 5; integrations calling that old API must update to MineageNameTag's API.

## Plugin hook comparison

The original Bukkit descriptor lists PlaceholderAPI, LuckPerms, LibsDisguises, ViaVersion, ViaRewind, floodgate and Vault as soft dependencies. PremiumVanish is detected separately at runtime. SuperVanish has no separately named adapter in that source; generic Bukkit visibility and vanished metadata can represent its visibility state.

MineageNameTag includes public-method adapters for LuckPerms groups/prefixes/suffixes, Vault permissions/chat, LibsDisguises disguise state, PremiumVanish and SuperVanish per-viewer visibility, and Floodgate Bedrock detection. PlaceholderAPI handles normal and relational nametag placeholders, with the original viewer/owner order verified by an asymmetric regression test. Additional plugins' placeholders require their corresponding PlaceholderAPI expansions rather than individual hardcoded plugin adapters.

MineageNameTag's TAB bridge is new, and privately bundled PacketEvents replaces the old internal NMS transport. No external PacketEvents plugin is required. ProtocolLib, ProtocolSupport, ViaVersion, ViaBackwards, ViaRewind and Geyser-Spigot are optional load-order dependencies for the embedded injector; external PacketEvents is optional for coexistence. Protocol detection uses the embedded instance rather than direct Via API calls. Floodgate support covers detection and conditions; broader original TAB adaptations for other features and proxy forwarding are excluded.

This inventory lists hooks implemented inside TAB and MineageNameTag. It does not identify every third-party plugin that calls TAB's unlimited nametag API; those callers are not contained in the supplied TAB archives.
