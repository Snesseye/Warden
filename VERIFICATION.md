# Warden 1.2.0-beta.4 verification

Published JAR SHA-256 `65bd65207d1e42e97efa59fe5d8466bef73e99a823572ae8cd269958273389bc`

All 40 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, terrain height, text width, particle height and command collisions.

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

All 910 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

The gameplay runs used isolated loopback servers with two protocol clients. See the [previous verification](https://github.com/Snesseye/Warden/blob/v1.1.0-beta.3/VERIFICATION.md) for kit switching and claim protection checks.

### Combat and ranks on Paper 1.21.8

- On the level PvP road, measured Z changed from 95.50 to 97.98 after a normal hit and from 95.50 to 99.29 after a fresh sprint hit. The player was reset to the same position before each hit. Holding forward toward the attacker reduced the observed peak outward displacement to around 0.7–1.0 blocks. Modern mode kept its native attack cooldown and used the configured melee impulse.
- A legacy rod cast on the road reduced the target from 20 to 19 HP, displaced it about 1.81 blocks and left no hook. Both players entered combat. The target's attempt to use `/spawn` was denied.
- An operator selected Scout through the player rank menu and the recipient opened the 27-slot perk GUI. Removing the rank blocked access. A subsequent Champion assignment appeared in the two-client LFF broadcast above the optional skills line.
- Distances are observations from Mineflayer on flat ground. Terrain, input, server settings and latency can change results. No private server settings were used.

### Travel, PvP deaths and drops on Paper 1.21.6

- A player bought a claim, set home and returned to spawn. The eight-second spawn countdown emitted dust and end rods. Faction home returned the player after ten seconds. The client received dust and green villager particles. Walking interrupted a subsequent countdown.
- The player collected an envoy barrel and received a title and item receipt. A sword kill then produced a weapon and HP broadcast, a direct health message and a faction notice with +0.10/1.10 DTR. A server entity check during testing found a named player head. The ordinary deathban kicked the victim.
- The Alchemist exchanged eight blaze rods for Fire Resistance.

### Economy, mine and End on 1.21.8 and 1.21.1

- A crate preview occupied 27 slots. Opening a physical crate spent one Rare key, awarded five diamonds and sent a title and a chat line. The player sold 69 diamonds for $4,485, then purchased four diamond armor pieces.
- A mined iron ore yielded raw iron in inventory. The block became bedrock and then gold ore. The Alchemist exchanged 16 bones for Speed, six tagged darts for Invisibility and eight rods for Fire Resistance.
- The End portal and return route worked. All three chambers produced their intended mobs. A server-side kill of farm wither skeletons generated tagged Wither Darts. Six traded for Invisibility. The 1.21.1 protocol client reported item decoding warnings during the development run, so inventory and crate behavior were checked again on 1.21.8. The 1.21.8 run also completed all three exchanges.
- During development an automatic envoy caused a server watchdog warning when it generated distant chunks synchronously. The release reserves distant drops and places them only in loaded chunks. A fresh 1.21.1 server started an event, served a barrel after the player travelled to the road and cleared it on stop.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, third-party combination, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
