# Warden 1.2.0-beta.5 verification

Published JAR SHA-256 `f47faacf8405ab51d5d8c00724e3cabd3d2bd4217c4c601afbf8606e72612377`

All 43 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules, JSON/YAML round trips, combat base damage, timer display, chunk seams, volume bounds, rank defaults, mode-specific kit contents, negative DTR, legacy knockback, landform distribution, road clearance, custom setting preservation, reward references, text width, particle height and command collisions.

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

All 966 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

Two protocol clients connected to an upgraded Paper 1.21.8 server. The first client used the following features with the system color set to green.

- The seven kit buttons and Diamond preview appeared. Both Diamond loadouts included a sword with two level III enchantments and three drinkable potions. UHCF granted 32 golden apples and HCF granted 20 splash potions. The HCF map kit showed one splash icon.
- The Champion daily bundle delivered the UHCF loadout and two Elite keys. The second player received Scout's HCF loadout and one Supply key.
- All five sites had the intended blocks. Right-clicks opened filled 27-slot previews, including the ender chest and beacon. The Elite block accepted a left click. The other four rewards were claimed via command. Every win sent chat and a title packet with green “You won” and white item text.
- The Alchemist showed 16 bones, eight blaze rods and six darts in slots 2, 4 and 6, with the three potion results directly below. Trading bones gave Speed.
- The updated road at Z 96 contained chiseled bricks, copper, mixed stone and a central froglight.
- In a second session the shop rejected an old UHCF offer after a switch to HCF. The player then bought one Healing II splash, 32 sugar and, after switching back, 32 golden apples. The default Provisions NPC changed its healing offer in both modes.

On a separate fresh Paper 1.21.10 installation, client chunk samples showed a hill at X 145, Z 165 with ground at Y 105 and a crater at X 530, Z 192 with ground at Y 59. Surrounding samples included grass, flowers, several log types, dirt, stone variants, deep ore veins and bedrock. A preliminary 1.21.1 protocol client reported item decoding warnings. Inventory verification used 1.21.8.

See the [beta.4 test report](https://github.com/Snesseye/Warden/blob/v1.2.0-beta.4/VERIFICATION.md) for previous combat, travel, mine and event testing.

## Limits

These tests do not establish exhaustive equivalence with Lazarus, Vapor, earlier Minecraft combat or other reference plugins. No live Tebex, production Vault or MongoDB installation, third-party combination, high-concurrency stress test, real client visual review or full command argument matrix was exercised for this build. Test the actual server stack with disposable inventories before opening it to players.
