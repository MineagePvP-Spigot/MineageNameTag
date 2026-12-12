# Validation record

MineageNameTag 1.0.0 was built on 2026-12-11 using JDK 21.0.10 and Maven 3.9.9 on macOS. The runtime descriptor names **DebuffPvP** as author. Main source compiles against Spigot 1.12.2 and targets Java 8 bytecode. The build embeds PacketEvents 2.14.0 in private relocated packages and supports Minecraft 1.8.x and 1.12.x.

## Automated tests

The test JVM loads the Byte Buddy agent at startup, avoiding reliance on Mockito attaching it after launch. The agent is a test dependency only and is not included in the runtime JAR.

The Maven package build ran 143 tests.

| Test class | Cases | Evidence covered |
| --- | ---: | --- |
| `CommandPermissionsTest` | 14 | Reload access through `mineage.admin`, self-only in-game toggle permission, operator bypass, configured permission and usage messages, legacy config fallbacks, role-specific command syntax through the command name and alias, and permission-filtered completion. |
| `ConfigMigrationTest` | 3 | Renderer defaults, username, UUID and scoped group precedence, and local migration validation and backups. |
| `ConfigurationDiagnosticsTest` | 8 | YAML source and position, invalid settings with original paths, warnings for unused group lines, and read-only shared TAB input. |
| `NestedGroupConfigTest` | 4 | Case-insensitive group lookup, per-line fallback and explicit blanks, legacy and nested group precedence, YAML validation, changing health values and reloads. |
| `ConfigurationFilesTest` | 34 | Exact one-file default generation; absence of bundled companion templates; actual 1.0.3 embedded config and 1.0.5 five-file migrations; exact original backups, retirement and idempotence; custom/scoped/list values and blank overrides; old standalone precedence and modern main-file precedence; edits/deletion; invalid legacy height, malformed YAML in all five old files, invalid embedded mappings and non-file legacy paths rejected without changes; removal of old empty extra disable rules with exact backup/idempotence and no historical condition resurrection when the renderer section is absent; retired expansion flags and always-visible removed for true/false while preserving other settings; internal migration marker and invalid-marker rejection; migration of all five old message keys, canonical/blank precedence, exact conflict backups, stock alias cleanup preserving custom wording and idempotent reloads. |
| `SharedTabSettingsTest` | 27 | Actual TAB 6.2.0 defaults, shared team/text/animation/message inheritance, one local file, read-only TAB inputs, local custom/blank/API precedence, legacy MineageNameTag config migration, modern/legacy refresh and condition/message keys, retired local PAPI switches with TAB's own flag unchanged, first upgrade of old layout 2, ignored later version edits with companion precedence retained, cache behavior, definition and renderer-line deletion, TAB group precedence and malformed YAML in all five shared files. |
| `PlaceholderExpansionLifecycleTest` | 7 | Automatic expansion registration and unregistration, hidden state, removal of the preview placeholder, and the deprecated no-op preview service. |
| `NameTagDefaultStateTest` | 6 | Real engine joins and ticks on 1.8.8 and 1.12.2, viewing enabled by default, tags sent to eligible other players, self-tag suppression, TAB hides, viewer toggling, and enabled state restored after reconnect or reload. |
| `VehicleRefresherTest` | 3 | Vehicle movement to eligible nearby viewers, repeated polling and vehicle switching, and boat setting transitions on the same vehicle. |
| `TextCompatibilityTest` | 3 | Legacy exact/range/else/value replacements, YAML boolean keys, conditional comparisons, nested animations, permission refresh caching, and TAB-compatible relational PlaceholderAPI viewer/owner order with separate viewer caches. |
| `ArmorStandBehaviorTest` | 7 | Normal/sneaking/sleeping offsets for 1.8/1.12 clients, color-only empty text, per-viewer hiding, spectator visibility with invisibility, untracked movement safeguards and spawn prevention for 1.16, 1.20 and 1.21 clients. |
| `PacketTransportTest` | 7 | String-name metadata, long name text, 1.8 byte/1.12 boolean visibility and marker indexes; legacy spawn/teleport on both supported schemas; rejection of every armor-stand transport operation on 1.20/1.21 servers; preservation and restoration of TAB team prefix, suffix, collision, flags, color and name. |
| `TabApiCompatibilityTest` | 4 | Complete, unchanged API sources compiled with Lombok and Java 8 output from TAB 4.1.9, 5.0.0, 6.2.0 and standalone API 6.1.2. Isolated classloaders exercise the real `TabAPI.getInstance` entry point, UUID lookup, group/profile, custom/raw/legacy prefix/suffix, load state, global/per-viewer hiding, viewer toggle, pause, collision, disabled bridge/manager and unloaded singleton behavior. |
| `VersionSupportTest` | 3 | Only 1.8/1.12 allowed, rejection of other/unknown families including 1.20/1.21 patch releases, both complete PacketEvents server/client catalogs, the two supported marker indexes, and preservation of existing visibility for excluded clients. |
| `EmbeddedPacketRuntimeTest` | 3 | Load/init/terminate order, idempotence, disabled update checks, shutdown cleanup, and uninjecting after failed load or initialization while preserving another API instance. |
| `PublicApiContractTest` | 2 | Public method descriptors from the original 1.0.0 JAR, API type isolation from the engine and PacketEvents, and compatibility of the manager and deprecated no-op preview service. |
| `TabTeamVisibilityTest` | 8 | Real MineageNameTag engine and team controller with packet wrappers: TAB original `NEVER` hides when API hide is false, armor-stand metadata visibility, isolation from Mineage's own suppression, per-viewer profile membership and hide/show, latest-team membership, opt-out/inactive bridge and state carryover across renderer reload; stale true/false always-visible entries cannot bypass normal disguise/boat/spectator/hiding checks or TAB hide/show. |

Unmodified TAB 6.2.0 default YAML fixtures and their hashes are retained in `src/test/resources/tab-config-6.2.0/PROVENANCE.txt`. The actual previous five-file templates and hashes are retained in `src/test/resources/mineagenametag-1.0.5-files/PROVENANCE.txt`. The internal legacy reference is used for stock-default detection and standalone fallback; it is not a generated configuration file.

All 143 tests passed. The accompanying `TEST-RESULTS.txt` summarizes the Maven reports. The API baseline is in `src/test/resources/mineagenametag-api-v1.signatures`. Archive hashes, commits and API source counts are recorded in `src/test/resources/tab-api/PROVENANCE.json`. The bridge review is in [TAB-6-COMPATIBILITY.md](TAB-6-COMPATIBILITY.md).

## Packaged JAR smoke check

A separate Java process uses an isolated classloader with only:

1. The shaded MineageNameTag JAR.
2. A legacy Spigot API JAR (separate runs with 1.8.8 and 1.12.2).

No external PacketEvents, TAB, PlaceholderAPI, Gson or Adventure library is on that classloader's path. It loads the plugin entry class, resolves renderer methods without modern Bukkit pose classes, loads the private Spigot PacketEvents builder and bStats metrics class, parses a gradient with the bundled formatting helpers, serializes gradient/plain components through PacketEvents' patched JSON serializer, checks legacy formatting and color-only empty text, and confirms `plugin.yml` is present. The packaged allowlist accepts 1.8/1.12 and rejects 1.20/1.21 and all other sampled families.

The engine tests cover default viewing of other players' tags on both supported version families, the viewer toggle, ordinary hide rules and suppression of a player's own nametag. Vehicle movement continues to reach eligible nearby viewers.

Package inspection verifies the descriptor author, absence of hard plugin dependencies, Java 8 class-file versions, private dependency namespaces, retained packet mappings, the single main config template, absence of the four companion templates, presence of license notices, and absence of TAB classes and unrelated MineageNameTag display implementations. Owned renderer bytecode has no modern server constants, component-name metadata, position-sync packets, swimming pose APIs or strider branches. PacketEvents' general protocol catalog remains inside the bundled dependency; it is separate from the plugin's supported renderer paths. Netty is supplied by the server rather than bundled.

The packaged configuration generator was also invoked in fresh folders, both standalone and with the original TAB 6.2.0 configuration files. Each generated one configuration file, `config.yml`, plus an empty internal `.single-config` migration marker. The generated config omitted always-visible, the expansion switch, configuration-version key, their comments, `tab-compatibility` and the extra unlimited disable condition. All three effective integration flags remained true. Retired expansion and always-visible keys were removed for true/false with exact original backups, unrelated-key preservation and idempotent reloads. Later version-key edits could not change migrated behavior and were removed with backups. A stored empty-string extra condition was retired with its exact original backed up, while nonempty custom rules and TAB's shared team condition remained effective. Legacy integration overrides remained supported, and the TAB input files retained their hashes.

The MineageNameTag descriptor declares `mineagenametag.toggle`. Reload and admin usage check the shared `mineage.admin` node declared by MineageCore. Command execution, usage and completion honor operator access. Usage inserts `/mineagenametag <toggle,reload>` for administrators and operators or `/mnt toggle` for toggle-only players into the configured `messages.IncorrectUsage` template. Permission denials use `messages.NoPermissions`. Older configs use the bare command syntax for usage and red `Insufficient Permission` for denials.

A second isolated process loads the API-only JAR with only Bukkit definitions, checks API version 1 and resolves its interfaces. The API artifact contains four public API classes, no concrete engine or PacketEvents types, and no plugin descriptor. These checks validate packaging and API boundaries; the embedded injector's real network behavior is not exercised by these processes.

The bundled config uses `Line-Height: 0.0` for the default nametag offset. Tests validate first startup config generation, file reload, the default health text, case-insensitive rank overrides, and legacy migration with exact backups. The comment-preservation fix guards missing legacy settings before attempting to remove them. Older Bukkit builds can create empty parent sections when asked to remove an absent nested key.

Config diagnostics check malformed YAML, invalid types for renderer settings and messages, and shared refresh intervals. YAML errors report the file and parser location. Invalid values report the full setting path. An unused group line produces a warning, and a fatal reload error reaches the sender before renderer teardown.

## Checks still requiring a server/client session

An isolated WineSpigot 1.8.8 launch stopped during the fork's external IP check before loading plugins. Group matching, health resolution and config reload were tested with Bukkit API definitions and mocked players. Visual placement in a Minecraft client remains unverified.

Before installing on a production server, check on a staging backend:

- Startup and joins on your exact allowed server/client patch versions.
- Dynamic and static line alignment when another player moves, sneaks, sleeps, glides on 1.12 or mounts a supported vehicle.
- World changes, respawn, reconnect, reload and clean tag removal when disabling the plugin.
- TAB sorting/prefix/suffix/visibility/collision with the actual installed TAB version, including TAB 6 nametag hide/show and opaque commands. The supplied 4.1.9, 5.0.0, 6.2.0 and standalone API 6.1.2 API sources are covered. The API and packet tests do not launch TAB's full runtime or its platform NMS modules.
- Your particular PlaceholderAPI expansions, permission/vanish/disguise plugins and ViaVersion/ViaRewind combinations. Their adapters are included but no full third-party runtime combination was started.

The policy accepts only the 1.8 and 1.12 server/client families rather than claiming a live test on every patch. Versions 1.20/1.21 are rejected; packet tests cover 1.8.8 and 1.12.2. Bedrock/Geyser client rendering is unverified, and Fabric server, Folia and proxy runtimes are outside the supported scope.
