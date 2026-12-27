# Warden 1.2.0-beta.9 verification

Published JAR SHA-256 `8c5f8c53f31b738bfffb5f42345265d873c5ec0f18e2c7bf83548ed4e36358b5`

All 61 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height, command collisions, menu ancestry, road distance, price limits, catalog materials, Bard supplies, book compatibility, island slopes bordered inventory pages, auction price bounds, single-screen crate slots and mixed cabin coordinates.

## Paper server checks

The same JAR was checked by SHA-256 in each isolated server. Each booted on loopback, loaded Warden, reported 78 commands, returned status and kit listings, reloaded the configuration, switched to legacy and modern combat, selected UHCF and HCF and shut down. Server Java was 21 for the 1.21 series and 25 for 26.x.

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

All 1,176 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

- A temporary test plugin on 26.4.1 generated pre-beach columns on one side of a cabin and current columns on the other. The roof changed from air on the old side to matching copper stairs. Water returned to the pool. A planted diamond block survived. Within the sampled 19-block radius and 11 layers, the repaired side matched the new generator outside that edited column.
- Two protocol clients on 1.21.8 exercised the 18-reward Royal preview in a 45-slot menu. An operator created an Essentials warp, traveled via the menu and removed it. Native Tools and Warden UHCF Diamond both worked via the kit command. A non-operator with limited Essentials permissions traveled to the test warp and received Bard. The same account was denied Archer.
- A seller listed five diamonds for $125. The buyer's balance fell from $1,000 to $875. A stale cancellation failed. The seller collected $125 exactly once. A second sale completed while the seller was offline. After restart the seller collected $70, reaching $195, and the other player could still retrieve a separate unsold five-diamond stack.
- The EssentialsX development build used for the integration checks reported 1.21.8 as unsupported. The standalone 1.21.8 server check ran separately. Claims, combat and End cleanup are covered in the [beta.8 report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.8/VERIFICATION.md).

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, exhaustive plugin compatibility matrix, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
