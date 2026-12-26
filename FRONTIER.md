# The Crown

The JAR builds both worlds at first boot. There is no separate map import. Map coordinates assume the defaults, with X increasing east and Z increasing south. Stand at Y 77.

| Area | World | X, Z | Rules |
| --- | --- | --- | --- |
| New arrivals | warden_crown | 0, −4 | Safe from damage. First join grants the starter kit and an iron pickaxe. |
| Supply and Elite crates | warden_crown | −7, −6 and 7, −6 | Left-click to open with a matching key. Right-click for chances. |
| Outfitter and Provisions | warden_crown | −23, −17 and −17, −17 | Left-click an offer to buy, right-click to sell a matching quantity. Ender Chest between the merchants. |
| Alchemist | warden_crown | −13, −17 | Trade 16 bones for Speed, eight blaze rods for Fire Resistance or six Wither Darts for Invisibility. |
| End portal | warden_crown | 20, −17 | Step into the portal to visit The Reach. |
| Crystal Mine | warden_crown | −20, 11 | Descend the timber stairs to Y 64. Use a suitable pickaxe with at least one free slot in Survival. Drops enter inventory and bedrock becomes ore again after five seconds. |
| Duel cage | warden_crown | 20, 17 | Open the chest to choose an opponent at spawn. |
| South Road | warden_crown | −4…4, 73…1500 | Construction protected. PvP allowed after personal protection ends. Eight default envoy points. |
| The Reach | warden_reach | 192, −4 | Blazes to the west, skeletons to the east and wither skeletons to the north. Return portal at 192, 15. |
| Arena | warden_reach | −192, 0 | Separate from the farm island. Entry restricted to the active pair. |

The spawn claim covers X and Z from −72 through 72. The road begins at the south gate. Wilderness starts beyond these claims, including on both sides of the road. Regular faction size, buffer, price and world border rules apply. Warden draws nearby sections of red glass only for tagged players. Movement and teleport checks enforce the boundary.

![Crown spawn map](crown.svg)

The road generates with its chunks. Wilderness has rolling terrain, occasional trees and underground resources. By default monsters require spawners. Passive animals can spawn, ordinary villagers and wandering traders are disabled, and Warden merchants and logout NPCs remain active. Edit **Mobs** under **All settings → Config**. End spawners require a difficulty that permits monsters. The Alchemist checks for the special Wither Dart item from The Reach.

## Playing

- Use `/warden` for the main menu. The compass returns you to spawn after eight seconds without moving or taking damage. `/exit` uses the recorded exit for the current dimension. Use `/warden spawn` if another plugin owns `/spawn`.
- Challenge someone with `/duel <name>` or the cage chest. Both players must be untagged Survival players inside spawn. The recipient can use `/duel accept` or `/duel deny`. The two players enter separate gatehouses with their current inventories.
- Right-click either floating exit icon or chest, or use `/duel leave` during countdown. The oak portcullises lift in five steps. On death both players return, inventory and levels are retained, and normal faction DTR loss and deathbans are skipped. Consumables and durability spent during play stay spent. Disconnecting during a live fight forfeits it. Default timeout is ten minutes.
- Use `/trade <name>` or sneak-right-click a nearby player. Accept with `/trade accept`. Select stacks in your own inventory and click the gold nugget to increase your offer. Right-click decreases it. Both parties must ready up and wait five seconds. Changing an offer resets readiness. Close to cancel.
- `/shopkeeper create` opens a player shop in your claim. Click a stack to list it and type a price. Restock with matching items. Right-click to withdraw unsold stock. Collect proceeds before removal.
- `/mine` opens the staff mine editor. Select opposite corners with the wand. Stand clear, name the mine and confirm. These additional mines fill empty cells on a schedule, skipping occupied blocks. Their weighted palette and reset timer are per mine. The built-in Crystal Mine has separate settings under Frontier.

## Server settings

Use `/warden admin` as an operator. **All settings** opens the nine bundled files. Search by setting name. Left-click a scalar to edit it, right-click to restore its default, and use the list editor for weighted rewards. Text and numeric values are entered in chat. Type `cancel` to go back or `<empty>` to clear a string. Validated changes create a backup before replacing the file.

The system color changes the primary accent, including the sidebar, plugin prefix, rank and timer headings. Distinct status, faction, pearl and event colors stay readable. Set the footer and map name under Sidebar. The default footer matches the supplied example. Replace it with your own host before opening the server.

**Installation settings** apply on startup. To skip map creation on a fresh install, set `FRONTIER.ENABLED` to false before the first run. Once Warden owns the worlds, it restores them at boot so saved player locations and claims remain readable. Preserve the marker files, all Warden worlds and state together. Do not copy state without matching worlds. The feature makes Warden's new spawn the destination for first joins and respawns, including when upgrading an existing Warden installation.

## Upgrading from the Frontier

Back up all server worlds and Warden data before replacing the JAR. Existing `warden_frontier` and `warden_gardens` worlds stay loaded when their ownership files are present. The upgrade creates a new pair of worlds, repoints Warden spawn and dimension exits, replaces the original road's default envoy points, and leaves saved faction land and homes in their original worlds. Players can use `/warden spawn` to reach the new citadel. Existing claims do not move. A faction may need a new claim plan if it uses the connected-claims rule. The new mining and farm mechanics apply to the new worlds.

## Store

`/buy` starts in **FREE** mode. Scout and Champion have prefixes, five or six chest rows, kill effects and different daily bundles via `/daily`. Base storage defaults to four rows. The first 27 slots mirror the vanilla chest. Extra slots are saved per UUID. Reducing the row count hides higher slots until the rows are restored. Basic and Rare loot keys are free on a cooldown. The Patron badge and Style key are also free in this mode. A Style key unlocks one selected kill effect permanently.

For a real shop use a verified online-mode server or correctly authenticated proxy, and the official Tebex delivery plugin. Configure one-off packages, limit each to one per payment and use [Tebex package commands](https://docs.tebex.io/creators/command-management/an-introduction-to-commands) after the buyer has joined at least once.

| Product | Console command |
| --- | --- |
| Patron chat badge | `warden fulfill {name} patron {transaction}` |
| One Style key | `warden fulfill {name} style_key {transaction}` |

Set the two HTTPS product links under **Store**, then set the mode to **TEBEX**. Missing links in paid mode block checkout. Warden opens a link and relies on Tebex to verify payment and issue the console command. It accepts a transaction once per product. It never collects payment details. Existing free unlocks persist when changing modes. Use a separate test server before launch. Refunds, chargebacks and revocation require operator handling.

Gameplay ranks, equipment and randomized loot remain free. Only the badge and deterministic effect selection have paid delivery paths. Review the [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines) and your storefront terms before enabling sales.
