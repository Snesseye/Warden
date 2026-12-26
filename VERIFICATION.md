# Warden 1.1.0-beta.2 verification

Published JAR SHA-256 `d25d103bb2ea58d9619341887f29609b4cec30e425ccd6484c12bb84a4855794`

All 33 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults and command collisions.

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

All 792 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

Tests during development and release verification used isolated, loopback-only Paper servers. Test clients operated at the protocol level. These checks cover selected workflows, without comparing screenshots pixel by pixel.

| Build | Observations |
| --- | --- |
| 1.21.1 | Two clients spawned at the citadel, selected Champion, received daily keys and kit, opened a 54-slot chest and a Rare crate, and completed a trade. A floating control cancelled one challenge. The second showed a dark oak fence, the gold fight title and an open passage. A console-induced death returned both players to spawn. |
| 1.21.1 | The End pad and return route worked. A non-operator broke lapis ore, observed bedrock and saw iron ore after the reset. A tagged player saw red glass and remained outside after a teleport attempt. The glass reverted to air on expiry. Observed attack speed was 104 in legacy mode and 4 after restoring modern mode. |
| 1.21.8 | A non-operator submitted at least one request for every one of the 72 registered commands. This includes read-only checks, menu openings, input validation and expected denials of restricted commands. An operator opened the settings browser and all eight configuration files appeared. |
| 1.21.10 | On the release JAR the two-client run repeated the daily bundle, 54-slot chest, Rare crate, trade, exit control, gate opening, death return, portal loop, quarry and combat barrier checks. Gold became bedrock and then coal. |
| 1.21.10 | Staff selected two corners and confirmed creation of a separate public mine, opened its editor and requested a reset. During setup, a fixed test teleport had put a bot inside solid blocks. Repeating from surveyed clear ground kept the bot at 20 HP. |
| 1.21.10 | An operator set an exit and a non-operator was denied. A pearl teleported the player, consumed one item, and the next throw was refused while the remaining count stayed at three. |
| 1.21.11 | One client saw lime glass at the corner while the other saw grass and air. A 7×7 claim cost $25. A legacy diamond sword hit took an unarmored target from 20 to 12 HP on the PvP road. An invisible target generated an arrow message with the obfuscated placeholder and an HP value. A villager sold an iron pickaxe. Envoy registration, start, listing and stop were exercised. |
| 1.21.11 | A console test delivery applied the Patron prefix. Repeating the transaction returned an already delivered message. An ordinary player could not invoke fulfillment. No payment was made. |

The Mineflayer 1.21.1 client reported a registry decoding warning involving armor trim materials during login. Both clients continued through the tests. No Warden exception was observed in the server logs. Paper also reports that plugins using the legacy login event limit its reconfiguration API.

The check against the two EssentialsX descriptors and spawn commands found no registered name or alias collisions. See [the comparison](VAPOR.md).

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, third-party combination, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
