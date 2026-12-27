# Warden 1.2.0-beta.8 verification

Published JAR SHA-256 `5cd7ad0c5c561ced2245833596767f8ebf65b4d35b3a3941256c2b8af3fd99e9`

All 58 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height, command collisions, menu ancestry, road distance, price limits, catalog materials, Bard supplies, book compatibility, island slopes and bordered inventory pages.

## Paper server checks

The same JAR was checked by SHA-256 in each isolated server. Each booted on loopback, loaded Warden, reported 77 commands, returned status and kit listings, reloaded the configuration, switched to legacy and modern combat, selected UHCF and HCF and shut down. Server Java was 21 for the 1.21 series and 25 for 26.x.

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

All 1,156 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

- Fresh maps on 1.21.8 and 26.4.1 matched the road layout through Z 1800 with zero blocked lanes. Both had a 6,000-block world border, advancement broadcasts off, two spawners per farm, 395 bone blocks in the fossil, a working portal block, 629 visible mine ores and sandy coves with and without a hut. The 26.4.1 fresh scan triggered a watchdog report under concurrent load. Its isolated rerun passed. The beta.7 upgrade check also found zero road obstructions.
- On 1.21.8 two protocol clients tested the staff catalog and claims. Staff took Batty and Grappler. The non-staff client could not use the catalog. An unfunded claim retained both tools and a transfer to storage was blocked. A $128 claim reduced an EssentialsX balance from $500.75 to $372.75. Following a $150 deposit the next claim used the faction bank and left the personal account at $222.75. The EssentialsX development build reported 1.21.8 as unsupported during this separate integration test. The standalone 1.21.8 run passed without EssentialsX.
- The client reached home instantly from owned land and returned to spawn from the overworld and the End. Stone placed on the Reach was still present before the 15-second deadline and had disappeared by the next check at 16 seconds.

The [beta.7 report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.7/VERIFICATION.md) records earlier relic, shop and mine checks.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, exhaustive plugin compatibility matrix, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
