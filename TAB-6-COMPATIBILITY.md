# TAB 6 compatibility review — MineageNameTag 1.0.0

This review uses the supplied TAB source archives. It covers Spigot/Paper with TAB on the same backend server and the supported Minecraft 1.8.x and 1.12.x clients.

| Supplied archive | Archive commit | SHA-256 |
| --- | --- | --- |
| `TAB-6.2.0.zip` | `f6359d2f77d2c7b7e27342c2223e6fc66f15c520` | `edbe0c0c4f4df1e65520bb9d5920e6057954daebfcc457b0f4cdb8d18c25c664` |
| `TAB-API-6.1.2.zip` | `8a1bec4286c5e0e9d444de94e4cbfcfebaa04161` | `f716fa272271070e1ac165e330f719d1d2298f68e144c3211d2f7e28759177ce` |

The standalone API's POM identifies version 6.1.2; TAB's build identifies 6.2.0. Their `TabPlayer.java` and `nametag/NameTagManager.java` files are byte-for-byte identical. TAB 6.2.0 adds unrelated feature-manager methods to `TabAPI` and changes layout interfaces; MineageNameTag does not call those features or bundle either API.

## Findings and changes

| Area | Finding | Result |
| --- | --- | --- |
| API entry point and players | `TabAPI.getInstance`, UUID `getPlayer`, `getNameTagManager`, `TabPlayer.isLoaded`, `getGroup` and `getExpectedProfileName` retain the calls needed by the bridge. | The bridge uses the installed TAB plugin's classloader. All four original API source sets now exercise that entry point in tests. |
| Prefix/suffix | The old `getOriginalPrefix`/`getOriginalSuffix` remain available but are deprecated aliases for `getOriginalRawPrefix`/`getOriginalRawSuffix`. New replaced-value getters have different semantics. | The bridge prefers the explicit raw getters when present and falls back to the old getters on TAB 4/5. Temporary API overrides and blank overrides retain precedence; MineageNameTag continues resolving raw placeholders for each viewer. |
| API hide, view toggle, pause and collision | The public methods used by MineageNameTag retain compatible signatures. | Global and per-viewer API hiding, viewer hiding, team pause and collision override/reset remain covered. |
| TAB 6 command/condition/opaque hiding | `NameTag.hasHiddenNameTag` queries only `NameTagInvisibilityReason.API_HIDE`. Command hiding uses `HIDE_COMMAND`, configured hiding uses `MEETING_CONFIGURED_CONDITION`, and opaque mode uses `OPAQUE_OCCLUSION`. `NameTagPlayerData.getTeamVisibility` considers all reasons. API-only checks can therefore miss an original team `NEVER` visibility packet. | The renderer also respects the original per-viewer team visibility, before MineageNameTag changes the packet to suppress the vanilla name. This covers the shared packet representation of those reasons without accessing TAB's internal fields. |
| Membership and suppression | A nick/profile name can be the team entry; a player can move to a new team while the old snapshot still mentions them. MineageNameTag's own replacement `NEVER` must not hide its armor-stand text. | A per-viewer member-to-team index follows create/add/remove packets. Original visibility stays separate from modified outgoing visibility. New team assignments take precedence over stale snapshots. |
| MineageNameTag config reload | Replacing the renderer discards its team snapshot unless it is transferred. TAB need not resend static team data after another plugin reloads. | Original team snapshots and membership are copied to the replacement renderer before its packet listener is registered. Owned teams, applied changes and transient rendering state are rebuilt. |
| Shared configuration | TAB 6 uses `placeholder-refresh-intervals`, condition `true`/`false` branches, a locale and separate format/animation files. | Read-only settings inheritance removes generated shared defaults, preserves custom local overrides and normalizes legacy keys. TAB's expansion flag and tablist properties remain separate. See [TAB-CONFIGURATION.md](TAB-CONFIGURATION.md). |
| TAB team sorting and other fields | TAB 6's team protection manages membership. MineageNameTag can coexist by retaining the existing teams and changing visibility only. | Team names, members, display text, prefix/suffix, collision, color and option flags remain preserved and restoration on unload remains covered. |

The visibility issue was reproduced by a regression test against 1.0.1: an original TAB `NEVER` packet with an API hide result of `false` still left MineageNameTag's name visible. The same test passes after the fix, including its armor-stand visibility check.

## Verification

- Complete, unchanged API source sets from TAB 4.1.9 (28 files), TAB 5.0.0 (27), TAB 6.2.0 (29) and standalone TAB API 6.1.2 (27) compile with Lombok and Java 8 output in the tests. The compiled APIs load in isolated classloaders; the actual singleton entry point is exercised with mocked implementations.
- Eight team/renderer tests cover original hiding when API hiding is false, separation from MineageNameTag's own suppression, per-viewer profile entries, hide/show and membership removal, latest team assignment, opt-out/inactive TAB and reload carryover.
- The complete suite has 143 passing cases. Coverage includes nested rank settings, config migration, expansion registration, legacy packets, TAB 4/5 bridge support and the public MineageNameTag API v1 contract.
- Packaged classloading and serializer checks run without a separate PacketEvents plugin, TAB or PlaceholderAPI. The developer API JAR is checked independently.
- API source provenance is retained in `src/test/resources/tab-api/PROVENANCE.json`. Full validation details and the completed report are in `VALIDATION.md` and `TEST-RESULTS.txt`.

No live Spigot/Paper server, full TAB runtime or Minecraft client was launched. These checks establish source/API compatibility and the tested packet/renderer behavior with mocked player/network services; they do not establish live visual alignment, platform injection order, command timing or every third-party plugin combination. TAB's opaque line-of-sight calculation is performed by TAB itself and was inspected in source rather than executed in the tests.

Author remains DebuffPvP. PacketEvents 2.14.0 remains bundled. MineageNameTag API version remains 1, and its existing method signatures are preserved. Unique local options and custom overrides are kept in MineageNameTag's single `config.yml`; shared settings and view messages are read from TAB. Previous companion files migrate with full backups and are retired after validation. Minecraft eligibility remains 1.8.x and 1.12.x only. Fabric server, Folia, proxy and every other Minecraft version family remain unsupported.
