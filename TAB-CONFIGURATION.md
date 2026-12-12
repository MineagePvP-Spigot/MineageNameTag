# TAB 6.2.0 configuration comparison — MineageNameTag 1.0.0

This comparison uses the default YAML in the supplied `TAB-6.2.0.zip`, under `shared/src/main/resources/config/`. The original files and hashes are included as test fixtures. The selected policy is to use TAB's shared values, preserve custom local overrides, and keep only one active MineageNameTag configuration file.

## File layout

TAB 6.2.0 has `config.yml`, `groups.yml`, `users.yml`, `animations.yml` and `messages.yml`. MineageNameTag generates and packages only its own `config.yml`; the four companion files are read from TAB's installed data folder where relevant.

| TAB file | Used by MineageNameTag | Settings kept in MineageNameTag `config.yml` |
| --- | --- | --- |
| `groups.yml` | Group/default and per-world tag prefix/suffix, with current TAB API values preferred. | `Unlimited-Name-Tag-Mode.Groups` for custom names, extra line text and intentional prefix/suffix overrides. |
| `users.yml` | Player-name/UUID tag prefix/suffix, through TAB settings/API. | `users:` for unlimited names, extra lines and player overrides. |
| `animations.yml` | Shared named animations, including `ServerName`. | `animations:` only for unique local definitions or intentional overrides. |
| `messages.yml` | TAB 6 `nametag.view-shown` / `nametag.view-hidden` as shared on/off fallback text, with legacy message keys accepted. | `messages.Nametag-Enable` / `messages.Nametag-Disable` for the viewer toggle. |

TAB's `customtabname`, `tabprefix` and `tabsuffix` belong to its tablist feature. Custom armor stand lines are defined in MineageNameTag's main config.

The bundled config keeps the default health line under `Unlimited-Name-Tag-Mode.Groups.Default`. Add rank names alongside `Default` to customize their lines. Existing custom group, user, animation and message values remain embedded after migration.

## Shared settings

These shared defaults are omitted from MineageNameTag's generated main file. They are read automatically from an enabled same-server TAB installation at startup and `/mnt reload`. No `tab-compatibility` section is generated; older explicit overrides remain supported, with all three options defaulting to `true` when absent.

| Setting | Source | Local override |
| --- | --- | --- |
| `scoreboard-teams.enabled` | TAB `config.yml` | Same path in MineageNameTag `config.yml` |
| `scoreboard-teams.enable-collision` | TAB `config.yml` | Same path; with an active bridge, TAB still owns its actual team collision field |
| `scoreboard-teams.invisible-nametags` | TAB `config.yml` | Same path |
| `scoreboard-teams.can-see-friendly-invisibles` | TAB `config.yml` | Same path; TAB retains its actual team option flags |
| `scoreboard-teams.disable-condition` | TAB `config.yml` | Same path |
| `placeholders.date-format`, `time-format`, `time-offset`, `locale` | TAB `config.yml` | Same paths |
| `placeholder-output-replacements` | TAB `config.yml` | Per-placeholder local definition |
| `conditions` | TAB `config.yml` | Per-condition local definition |
| `placeholder-refresh-intervals` | TAB `config.yml` | Per-placeholder interval or default interval |
| `assign-groups-by-permissions`, `primary-group-finding-list` | TAB `config.yml` | Same paths; TAB's loaded-player group takes precedence at runtime |
| `permission-refresh-interval` | TAB `config.yml` | Same path |
| `debug` | TAB `config.yml` | Same path |
| Group/player `tagprefix`, `tagsuffix` | TAB API and its group/user files | `groups:`/`users:` entries in MineageNameTag `config.yml` |
| Named animations | TAB `animations.yml` | `animations:` definitions in MineageNameTag `config.yml` |
| Shared on/off message fallback | TAB `messages.yml` view-shown/view-hidden | `messages.Nametag-Enable` / `messages.Nametag-Disable` in MineageNameTag `config.yml` |

The loader reads only the nametag paths listed above. TAB continues to manage its own scoreboard displays, bossbars, headers and footers, sorting, layout, databases, proxy settings and tablist formatting.

The effective value order is internal fallback, shared TAB settings, then local overrides. Named local conditions, output replacement maps and animations override a same-named definition as a whole. With TAB active, its definition sets replace the internal examples, so deleting a shared animation or condition keeps it deleted. Unique local definitions remain available.

The bridge uses TAB's loaded-player group and current raw/API prefix/suffix. An explicit local prefix/suffix, including a blank value, takes precedence until removed. `use-tab-prefix-suffix: false` disables TAB prefix/suffix inheritance; `enabled: false` disables all shared TAB inheritance. Without an enabled TAB installation and its config file, internal fallback values keep the extracted feature usable without generating repeated settings or companion files.

## Settings that remain local

| Setting | Reason |
| --- | --- |
| Renderer options under `scoreboard-teams.Unlimited-Name-Tag-Mode` | MineageNameTag's renderer controls its own name, health and custom lines. |
| `scoreboard-teams.Anti-Override` | Protects MineageNameTag's visibility packets. |
| Older explicit `tab-compatibility` overrides | Remain supported for compatibility. Not generated; integration, prefix/suffix inheritance and visibility synchronization default to enabled. |
| `customtagname` and other line text under `Groups` or `users:` | Configure group and per-player text. Legacy top-level `groups:` also works. |
| `messages.Nametag-Enable`, `messages.Nametag-Disable` | On/off feedback for the viewer toggle. Local values override TAB's view-message fallbacks. |
| `messages.Reload` | Text sent after a successful `/mnt reload`. |
| `messages.NoPermissions` | Text sent when the sender lacks the required permission. Defaults to `&cInsufficient Permission`. |
| `messages.IncorrectUsage` | Text sent for missing, unknown or extra arguments. The bundled template is `&cUSAGE: %usage%`, and `%usage%` contains just the slash-command syntax. An older config without the key shows that syntax by itself. |

The extra unlimited `disable-condition` is omitted because TAB's shared team disable condition already applies. Existing empty-string entries are retired on load with a backup; omission means no additional disable rule. Nonempty custom additional rules remain supported. The historical stock reference is used for migration comparison and does not reintroduce the extra condition as an effective default.

Normal visibility checks are always active because the former `always-visible` option is hardcoded to `false`. Its setting and comments are omitted from the generated config. Existing true/false entries are removed with an exact backup, while other renderer settings remain intact.

MineageNameTag automatically registers the expansion that provides `%mineagenametag_hidden%` when PlaceholderAPI is enabled. TAB manages its own expansion setting.

## Migration and reload

Existing MineageNameTag `groups.yml`, `users.yml`, `animations.yml` and `messages.yml` are parsed before any changes. Their entries are merged under matching sections in `config.yml`. In the previous five-file layout, standalone entries take precedence over embedded values, including intentional blanks. After migration, main-file entries take precedence if an old companion file is reintroduced; missing entries still migrate. Layout version 2 is hardcoded, and an empty internal `.single-config` marker records completed migration without exposing a configuration setting. Older `config-version` values are read once for compatibility and removed with a backup. The marker controls later reloads even if someone adds an obsolete version key again.

All existing configuration files and any existing internal marker are backed up byte for byte under `backups/before-single-config-<timestamp>-<id>/`. The combined config and shared TAB inputs must validate before writing. The main config and internal marker are staged and committed before the four old files are retired. Incomplete replacements are rolled back on I/O failure. The backup remains available. Future starts/reloads generate and use only the main configuration file.

When restoring a backup, restore its complete file set, including `.single-config` when present. A backup from an older unmigrated release has no marker and must be restored without a leftover marker from a later installation.

Old embedded configs are also supported. Original stock shared copies are recognized from the internal legacy reference and removed once. Custom values stay as local overrides, even when they currently match TAB. For pre-layout-2 messages, stock copies are recognized before normalizing names, so custom preview/view text can become the shared toggle pair. There is no way to distinguish an untouched stock value from an intentional old-layout override containing exactly the same value. Backups preserve the original set, and adding an explicit override after migration keeps it. Retain the internal `.single-config` file when copying the plugin's data folder.

Legacy `placeholderapi-refresh-intervals` becomes `placeholder-refresh-intervals`; modern entries win when both exist. Conditions normalize `yes`/`no` to `true`/`false`. Both local expansion switches, `placeholderapi.register-expansion` and `placeholders.register-tab-expansion`, are retired with an exact original backup, including stored `false` values. Other settings in those sections remain intact. TAB's own expansion switch is not changed.

The current message names are `Nametag-Enable` and `Nametag-Disable`. Legacy `nametag-toggle-on` and `nametag-toggle-off` still work, including blanks. Earlier MineageNameTag preview and view message keys migrate to the legacy pair with an exact backup.

Every fresh player state starts with viewing enabled for other players' nametags, subject to TAB hides, normal visibility checks and the supported-client allowlist. The default applies to everyone and is restored on reconnect or renderer reload. A player with `mineagenametag.toggle` or server operator status can switch their own viewing off or on in game.

Shared file values are read at startup and `/mnt reload`. After editing TAB files, run `/tab reload` and `/mnt reload`. TAB API prefix/suffix and visibility values continue updating during renderer refreshes. Invalid input is rejected before the current renderer is removed or a migration is committed.

## Verification

The complete suite has 143 passing cases, including four cases for the nested rank layout. Tests use the actual TAB 6.2.0 defaults and previous MineageNameTag 1.0.3/1.0.5 configurations. They cover rank fallback, deliberate blanks, local precedence, reload, legacy migration and malformed YAML.

Complete API source sets from TAB 4.1.9, 5.0.0, 6.2.0 and standalone API 6.1.2 continue to pass the bridge tests. See [VALIDATION.md](VALIDATION.md) for the scope of verification. The build targets Minecraft 1.8.x and 1.12.x and provides public API version 1.
