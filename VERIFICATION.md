# Warden 1.2.0-beta.7 verification

Published JAR SHA-256 `682bc5d92888022f043c6584a3c0c1e9f12e981e86cbf8dd87d1e3e31961f643`

All 55 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height, command collisions, menu ancestry, road distance, price limits, catalog materials, Bard supplies, book compatibility, island slopes and bordered inventory pages.

## Paper server checks

The same JAR was checked by SHA-256 in each isolated server. Each booted on loopback, loaded Warden, reported 76 commands, returned status and kit listings, reloaded the configuration, switched to legacy and modern combat, selected UHCF and HCF and shut down. Server Java was 21 for the 1.21 series and 25 for 26.x.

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

All 1,118 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

Two additional fresh installations on Paper 1.21.8 and 26.4.1 used a normal primary world and a separate test probe. All 19 final runs finished the command sequence and shut down without a logged exception or error.

- The probe read every road cell across 13 lanes, Z 73 to 1500 and ten vertical layers. Both fresh worlds matched the generation plan. The lighthouse reached Y 143. The probe counted 737 exposed ores, two spawners per farm and 18 entries in each of five loot pools. It built the rewards and checked the packed shulker boxes for contents. The preview image is an isometric projection of the 26.4.1 block dump using simplified materials.
- On a development upgrade from beta.6, the same checks passed on 1.21.8. The temporary full-map scanning command triggered a Paper watchdog shutdown on 1.21.9 during a synchronous chunk read. The final 1.21.9 test passed without that diagnostic plugin. That version's full-map scan remains unverified.
- Two protocol clients on 1.21.8 observed 27, nine and zero locked slots across the three tiers. A locked pane stayed in place on click. Shop purchases and resales included nine stone for $27, resale for $18 and a 75-block bulk sale for $150.
- Test clients applied both books from their inventories. One bow shot produced three arrows. A snowball exchanged both players' Z positions between 110.5 and 118.5. A grapple pulled the shooter forward to Z 126.9. The target received 80 ticks of Poison I. On successive Fireticker hits the server reported 52 and then 18 remaining fire ticks.
- An operator's attempt to mine the cave floor left the cobbled deepslate intact. A renewable redstone ore dropped into inventory, became bedrock and regrew as coal ore. A client broke a highlighted iron ore within the particle window. Client and server both reported Haste IV and Speed IV with a starting duration of 1,200 ticks.

The [beta.6 report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.6/VERIFICATION.md) records earlier claim, class and combat checks.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, third-party combination, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
