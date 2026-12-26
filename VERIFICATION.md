# Warden 1.1.0-beta.3 verification

Published JAR SHA-256 `46cb279c559feed01eca91ba7887a4f22cabcb3f7f329377b0bd52c1d0f6530d`

All 36 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback and command collisions.

## Paper server checks

The same JAR was checked by SHA-256 in each isolated server. Each booted on loopback, loaded Warden, reported 72 commands, returned status and kit listings, reloaded the configuration, switched to legacy and modern combat, selected UHCF and HCF and shut down. Server Java was 21 for the 1.21 series and 25 for 26.x.

| Game | Paper build | Startup and reload |
| --- | --- | --- |
| 1.21 | 130 | Passed |
| 1.21.1 | 133 | Passed |
| 1.21.3 | 83 | Passed |
| 1.21.4 | 232 | Passed |
| 1.21.5 | 114 | Passed |
| 1.21.6 | 48 | Passed |
| 1.21.7 | 32 | Passed |
| 1.21.8 | 60 | Passed |
| 1.21.9 | 59 | Passed |
| 1.21.10 | 130 | Passed |
| 1.21.11 | 133 | Passed |
| 26.1.1 | 29 alpha | Passed |
| 26.1.2 | 74 | Passed |
| 26.2 | 135 | Passed |
| 26.3 | 278 | Passed |
| 26.4 | 71 alpha | Passed |
| 26.4.1 | 91 beta | Passed |

## API coverage

All 819 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

These observations use the release JAR, isolated Paper servers and two protocol clients. Earlier checks of other workflows are recorded in [the beta.2 report](https://github.com/Snesseye/Warden/blob/v1.1.0-beta.2/VERIFICATION.md).

### Territory on Paper 1.21.9

A member bought a 5 × 5 claim with a wand for $13. After the purchase both players saw stone. When the member ran `/f show`, their client saw lime glass at both selected corners and light-blue glass on the edge. The second player saw stone until independently using `/f show <faction>`. Clearing the claim restored stone to both. The member could open a chest after putting away the wand.

| Owner DTR | Outsider opens chest | Outsider places cobblestone | Outsider breaks dirt |
| ---: | --- | --- | --- |
| 1.0 | Denied | Denied | Denied |
| 0.0 | Denied | Denied | Denied |
| −0.1 | Allowed | Allowed | Allowed |
| 0.1 | Denied | Denied | Denied |

### Kits and menus on Paper 1.21.10

- Diamond in HCF granted 33 potions. Switching to UHCF preserved that inventory. After a reload, all seven UHCF grants contained zero potions. Starter had two apples, Builder four, Archer, Bard and Rogue six each, Diamond eight and King twelve. Champion daily rewards included four. Switching back restored the HCF Diamond grant.
- The admin panel exposed nine configuration files, both kit profiles and the legacy knockback menu. Switching to UHCF by GUI, right-clicking Diamond for preview and left-clicking to equip granted eight golden apples, the expected tools and no potions. The operator switched back to HCF.
- Neither participant saw a Warden timestamp on chat, mode messages or kit grants.

### Combat on Paper 1.21.11

- On the PvP road, three successive grounded hits each sent about 0.36 horizontal velocity and 0.35 vertical velocity. Target health fell from 20 to 17. A sprint hit sent 0.58 horizontal and 0.37 vertical. A subsequent ordinary hit returned to the lower values. Switching to modern combat restored the server's observed 0.40 horizontal and 0.361 vertical values.
- The test measured outgoing velocities. The protocol client did not simulate the target's full movement, so these results cannot establish real player combo distances or identical Minecraft 1.7 physics.
- Territory transitions and CombatTag messages arrived without timestamps. Paper still reports that plugins using the legacy login event limit its reconfiguration API.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, third-party combination, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
