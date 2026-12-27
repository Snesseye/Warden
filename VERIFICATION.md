# Warden 1.2.0-beta.11 verification

Published JAR SHA-256 `1f211b71cece757c251b20323e5940a591abbb5ed40cc6fbd2c0b51e1d0587d4`

All 68 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height, command collisions, menu ancestry, road distance, price limits, catalog materials, Bard supplies, book compatibility, island slopes, bordered inventory pages, auction price bounds, single-screen crate slots, mixed cabin coordinates, MOTD alignment and line length limits.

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

All 1,197 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Multiplayer server list

All 34 status requests passed. Each Paper server returned two lines in UHCF and again in HCF. The title had ten leading spaces in UHCF and eleven in HCF. The second line retained its seven spaces, all three features and the server address. The alignment tests allow up to two pixels of center offset for whole-space padding.

The [beta.10 report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.10/VERIFICATION.md) covers earlier gameplay and update checks.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, exhaustive plugin compatibility matrix, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
