# Warden 1.2.0-beta.10 verification

Published JAR SHA-256 `69d8e415356f7515fda01998171ee448b97610987e6107506331f4347c221b36`

All 66 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height, command collisions, menu ancestry, road distance, price limits, catalog materials, Bard supplies, book compatibility, island slopes bordered inventory pages, auction price bounds, single-screen crate slots and mixed cabin coordinates.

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

All 1,195 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

- Two protocol clients on 1.21.8 saw 11 and zero glass blocks respectively on the same border segment after one ran `/f show`. Repeating it cleared the glass. A new inspection cleared itself by the 31-second check.
- Five distinct reward patterns showed all 18 rewards and the key button. The client received splash, electric spark, small flame, reverse portal and end rod particles alongside colored dust. Summoning a cow and zombie inside Sunharbor left the three shopkeepers visible and neither summoned mob visible.
- A marked ore awarded the mine rush. The server reported 145 mining efficiency. The next diamond ore changed to bedrock on the first dig packet. The attribute returned to zero after spawn travel.
- An ordinary player received the name and version from plugin queries. An operator received the author and project URL. A standalone check downloaded the preceding GitHub release, validated its digest and metadata, staged it in a temporary directory, and rejected another write over that pending file. On Paper 26.4.1 the update folder replaced beta.9 with the tested beta.10 binary at boot.
- See the [beta.9 report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.9/VERIFICATION.md) for prior auction, beach and kit checks.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, exhaustive plugin compatibility matrix, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
