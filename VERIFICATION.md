# Warden 1.2.0-beta.6 verification

Published JAR SHA-256 `ac18bfc814b9582e27d71478ae508cc70d31a39f45e5fccddd3f9a2427803d34`

All 49 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height, command collisions, menu ancestry, road distance, price limits, catalog materials and Bard supplies.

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

All 1,024 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

Two additional fresh installations on Paper 26.4 and 26.4.1 used a normal primary world and a separate test probe. The SHA-256 of Warden.jar matched the 17 installations above. All 19 runs finished the command sequence and shut down without a logged exception or error.

- **Terrain**. Both fresh worlds produced 1,024 grass blocks in a sampled wilderness area, plus dirt, birch leaves, logs, flowers, grass and four ore types. The seven center lanes were clear at Y 77 through 79 for Z 73 through 154. The road ended with sandstone at Z 1500. A separate unit test covers lane clearance through Z 1500.
- **Haven**. The probe found the palace roof, forge, portal, lagoon and five different crate blocks. Reward generation returned a Power IV, Flame I bow and Protection III chestplate, both with Unbreaking III.
- **Market**. Two protocol clients on 1.21.8 exercised the menu routes and purchase flow. A test account bought one glass from Builder supplies for $3 and nine stone for $27, leaving $170 to deposit. On 1.21.10 a full inventory rejected a purchase, leaving the full $200 available to deposit. A second attempt after depositing all funds was also refused.
- **Claims**. Paper 1.21.8 rejected a chunk inside the road buffer. The Eye bought X −688…−673, Z 528…543 for $128, leaving $42. A repeat purchase was rejected. Both tools cleared on disconnect and the glass and stone remained. On 1.21.10 the hoe marked two corners, the buffer rejected the selection, and a direct chunk command bought X −400…−385, Z 624…639. Two ordinary Ender Eyes remained after cancellation.
- **Staff and Bard**. A regular player received the permission denial. After operator promotion the same player opened Observe, inspected another player's gold armor and sugar, froze and released them, and returned with their own items intact. Holding plain sugar granted a nearby faction member Speed II. The first activation was blocked for insufficient energy. After recharge both clients saw Speed III and the stack dropped from five to four.
- **Guard**. The test client on Paper 1.21.10 reported the hand-use flag turning on and off in both combat modes. In a development run a second client also saw those transitions. Paper 1.21 and 1.21.1 selected the display fallback. All later runtime builds selected native blocking.

The [beta.5 report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.5/VERIFICATION.md) records earlier combat, travel, mine and event checks.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, third-party combination, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
