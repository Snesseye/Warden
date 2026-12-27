# Sunharbor

The JAR builds both worlds at first boot. There is no separate map import. Map coordinates assume the defaults, with X increasing east and Z increasing south. The plaza floor is at Y 76.

| Area | World | X, Z | Rules |
| --- | --- | --- | --- |
| New arrivals | warden_haven | 0, 29 | Arrive at Y 84. Safe from damage. First join grants the starter kit with a diamond pickaxe. |
| Supply and Elite crates | warden_haven | −6, −12 and 6, −12 | Left-click to open with a matching key. Right-click for chances. |
| Forge and Mystic crates | warden_haven | −6, −19 and 6, −19 | Trapped chest for tools and buckets, purple shulker for potions and supplies. |
| Royal crate | warden_haven | 0, −22 | Beacon with armor and weapons. |
| Outfitter and Provisions | warden_haven | −23, −17 and −17, −17 | Left-click an offer to buy, right-click to sell a matching quantity, shift-right-click to sell all complete lots. Ender Chest between the merchants. |
| Alchemist | warden_haven | −13, −17 | Trade 16 bones for Speed, eight blaze rods for Fire Resistance or six Wither Darts for Invisibility. |
| End portal | warden_haven | 20, −17 | Step into the portal to visit The Reach. |
| Crystal Mine | warden_haven | −20, 11 | Descend the timber stairs to Y 64. Use a suitable pickaxe with at least one free slot in Survival. Drops enter inventory and bedrock becomes ore again after five seconds. |
| Duel cage | warden_haven | 20, 17 | Open the chest to choose an opponent at spawn. |
| South Road | warden_haven | −6…6, 73…1800 | Construction protected. PvP allowed after personal protection ends. Eight default envoy points. |
| The Reach | warden_reach | 192, −4 | The central landing is safe within nine blocks of 192, 0. Outside it PvP is enabled. Two spawners per landmark. Blazes at 142, 50. Skeletons at 242, 50. Wither skeletons at 142, −50. Return portal at 192, 15. |
| Arena | warden_reach | −192, 0 | Separate from the farm island. Entry restricted to the active pair. |

The spawn claim covers X and Z from −72 through 72. The road begins at the south gate. Wilderness starts beyond these claims, including on both sides of the road. The entire footprint of each new player claim must stay at least 100 blocks from the nearest road block. This applies to both the chunk and hoe methods. For example, alongside the road a chunk starting at X 112 clears the buffer, while the one starting at X 96 does not. Faction size, adjacency, price and border limits still apply. Warden draws nearby sections of red glass only for tagged players. Movement and teleport checks enforce the boundary.

![Overview from generated blocks with simplified colors](Sunharbor.png)

Face north from the terrace toward the resort and its striped lighthouse. Follow the center path down to the five crates. The smithy, pantry and apothecary are west of the palace. The amethyst shrine is to the east. Palm trees and moored boats line the lagoon. The road generates with its chunks. The eleven middle lanes remain clear. Copper inlays, low curbs and lamps frame sandstone and timber paving. Beyond the road, rolling grassland gives way to occasional large hills and rimmed craters. Oak, dark oak, birch, spruce, acacia, jungle and cherry trees grow in patches. Dig through dirt and varied stone into deepslate and bedrock. Three cave levels intersect ore veins. Coal and copper favor upper levels, while diamonds and redstone favor deeper ground. At spawn, the game blocks new mobs, including animals, spawn eggs and summoned mobs. Warden shopkeepers remain available. In the wilderness, monsters require spawners by default. Passive animals can spawn, ordinary villagers and wandering traders are disabled, and Warden merchants and logout NPCs remain active. Edit **Mobs** under **All settings → Config**. End spawners require a difficulty that permits monsters. The Alchemist checks for the special Wither Dart item from The Reach.

The default world border is centered at 0, 0 with a radius of 3,000 blocks. Change `BORDER_SIZE.OVERWORLD` and run `/admin reload` to adjust it. New wilderness chunks include sandy coves, some with small timber huts. Try X 432, Z 426 for a beach and X 423, Z 676 for a hut on a fresh default map.

## The Reach

Ordinary player blocks in the End disappear after 300 ticks, about 15 seconds at normal server speed. A replacement gets its own timer. A clean shutdown clears outstanding blocks. The island terrain, landing, portal, farms and duel arena remain protected. Containers, other block entities, beds, TNT, pistons, saplings and bucket pours are restricted to keep temporary construction safe.

The farm previews and Sunharbor overview are simplified projections of generated blocks. Colors and textures differ in Minecraft.

| Skeletons · Fossil | Blazes · Caldera | Wither skeletons · Soul shrine |
| --- | --- | --- |
| ![Fossil](Fossil.png) | ![Caldera](Blaze.png) | ![Shrine](Wither.png) |

## Sunharbor loot

Five stock crates each have 18 weighted rewards. Right-click a crate to see every reward and its chance. The 18 default rewards form a different pattern for each crate inside a six-row menu. Custom pools through 28 items retain the full border. Larger pools use the side and top slots as needed, up to 45 items. Left-click the crate to spend a matching key. In free mode, open `/buy` to collect keys and choose a rank. Use `/daily` for the rank bundle.

Choose **/admin → All settings → Config → Crates → Types → [crate] → Style**. Changing the style keeps the reward weights and keys. Each style also has its own sound and opening animation.

| Crate | Style | Appearance |
| --- | --- | --- |
| Supply | Tide | Turquoise waves and splashes |
| Elite | Rift | Blue electric ring |
| Forge | Anvil | Rising orange sparks and an anvil layout |
| Mystic | Vortex | Violet portal spiral |
| Royal | Crown | Gold peaks and white light |

| Crate | Special reward | Use |
| --- | --- | --- |
| Supply and Royal | Switchers ×4 | Hit a Survival enemy with a snowball to exchange positions. Safe zones, allies with friendly fire off and protected players are excluded. |
| Elite | Poison I | In your own inventory, pick up the book and left-click an ordinary sword or axe. A damaging hit poisons a player for four seconds. |
| Elite | Triple Shot I | Left-click an ordinary bow with the book. Each shot launches three arrows. The two side arrows cannot be picked up. |
| Elite | Fireticker | A Flame I blaze rod. Strike a player to ignite them for three seconds. Five-second cooldown. |
| Forge | Batty | A rare Sharpness IV, Unbreaking III diamond axe. |
| Mystic | Grappler | In Survival, shoot a block within 96 blocks to launch toward the impact. A white trail and a nearby sound mark the pull. The arrow is spent. |

Keep a free inventory slot in the mine. A white spiral marks a bonus ore for six seconds. Mine it in time to receive Haste IV, Speed IV and an Efficiency XII mining bonus for one minute. Use a suitable pickaxe for instant breaks on marked mine cells. The efficiency boost ends when you leave the underground mine area, die or disconnect. The tool itself stays unchanged. Adjust the bonus under `FRONTIER.RUSH_EFFICIENCY`. Only the registered ore cells are breakable. Staff are also subject to this protection.

## Playing

- Use `/warden` for the main menu. The compass and `/spawn` return you instantly when eligible and outside combat. `/exit` uses the recorded exit for the current dimension. Use `/warden spawn` if another plugin owns `/spawn`.
- Challenge someone with `/duel <name>` or the cage chest. Both players must be untagged Survival players inside spawn. The recipient can use `/duel accept` or `/duel deny`. The two players enter separate gatehouses with their current inventories.
- Right-click either floating exit icon or chest, or use `/duel leave` during countdown. The oak portcullises lift in five steps. On death both players return, inventory and levels are retained, and normal faction DTR loss and deathbans are skipped. Consumables and durability spent during play stay spent. Disconnecting during a live fight forfeits it. Default timeout is ten minutes.
- Open **/shop → Kit items** for individual purchases. The left group contains combat gear and supplies. The right group contains armor sold one piece at a time. Use **Class supplies** for the Archer bow, Bard materials, Rogue sword and building supplies. The Alchemist shows each payment above the potion it buys. Click the potion to exchange.
- Use `/trade <name>` or sneak-right-click a nearby player. Accept with `/trade accept`. Select stacks in your own inventory and click the gold nugget to increase your offer. Right-click decreases it. Both parties must ready up and wait five seconds. Changing an offer resets readiness. Close to cancel.
- `/shopkeeper create` opens a player shop in your claim. Click a stack to list it and type a price. Restock with matching items. Right-click to withdraw unsold stock. Collect proceeds before removal.
- **/staff → Mines** opens the mine editor. Point at each corner in turn and choose **Mark region** to set it. Stand clear, name the mine and confirm. These additional mines fill empty cells on a schedule, skipping occupied blocks. Their weighted palette and reset timer are per mine. The built-in Crystal Mine has separate settings under Frontier.

## Server settings

Use **/admin** as an operator. The aliases are `/adminmenu` and `/wardenadmin`. **All settings** opens the nine bundled files. Search by setting name. Left-click a scalar to edit it, right-click to restore its default, and use the list editor for weighted rewards. Text and numeric values are entered in chat. Type `cancel` to go back or `<empty>` to clear a string. Validated changes create a backup before replacing the file.

The system color changes the primary accent, including the sidebar, plugin prefix, rank and timer headings. Distinct status, faction, pearl and event colors stay readable. Set the footer and map name under Sidebar. The default footer matches the supplied example. Replace it with your own host before opening the server.

**Installation settings** apply on startup. To skip map creation on a fresh install, set `FRONTIER.ENABLED` to false before the first run. Once Warden owns the worlds, it restores them at boot so saved player locations and claims remain readable. Preserve the marker files, all Warden worlds and state together. Do not copy state without matching worlds. The feature makes Warden's new spawn the destination for first joins and respawns, including when upgrading an existing Warden installation.

## Mixed beach terrain

Haven checks for seams when pre-beach and beach chunks load together. It compares old surface columns against both generators, skips claimed columns and leaves mismatched blocks alone. This is a conservative repair. It cannot distinguish player edits identical to natural blocks. Entirely grassland sites stay unchanged until a neighboring beach is generated.

To revisit a known split site on startup, back up the map and put the exact cove center X and Z on a line in `plugins/Warden/repair-coves.txt`, separated by a space. The plugin checks up to 16 sites, saves the world and removes the request. This does not require the spawn rebuild flag.

## Upgrading from Haven

For a beta.6 or beta.7 world, stop the server and back up the entire world directory, Warden.jar and plugins/Warden together. For the one-time Sunharbor rebuild, copy `plugins/Warden/warden_haven.owned` to `plugins/Warden/rebuild-haven.flag` without changing the contents. Install the new JAR and start the server. Warden checks the world identifier and checks for conflicting claims, then rebuilds the protected spawn, expanded road and Reach island. Custom builds there will be replaced. The duel arena and existing wilderness remain. New coves and tree changes appear in newly generated terrain. The flag is consumed after the rebuild. Omit the flag to keep the existing map.

Stock loot, branding and storage defaults migrate automatically. Review custom pools and prices if you changed the defaults. Restore the entire backup together to roll back.

## Upgrading from the Crown

Stop the server, back up all worlds and the Warden folder together, replace Warden.jar and restart. Keep the existing worlds and ownership markers. Warden creates `warden_haven` with new terrain settings, moves the Warden spawn and road envoy points, and reuses `warden_reach`. It keeps `warden_crown` loaded with its original blocks, builds, homes and claims. Existing terrain stays unchanged. Use `/spawn` or `/warden spawn` to get to Haven.

Factions with Crown land may start a disconnected first claim in Haven. Existing claims still count toward the claim limit. Administrators can adjust the limit in **Server settings → All settings → Config → Faction claim**. The upgrade backs up migrated stock configurations as `*.before-v11.yml`. Review custom crate pools and prices after upgrading. On a fresh Haven, try X 145, Z 165 for a hill and X 530, Z 192 for a crater.

## Upgrading from the Frontier

Back up all server worlds and Warden data before replacing the JAR. Existing `warden_frontier` and `warden_gardens` worlds stay loaded when their ownership files are present. The upgrade creates a new pair of worlds, repoints Warden spawn and dimension exits, replaces the original road's default envoy points, and leaves saved faction land and homes in their original worlds. Players can use `/warden spawn` to reach the new citadel. Existing claims do not move. A faction may need a new claim plan if it uses the connected-claims rule. The new mining and farm mechanics apply to the new worlds.

## Store

`/buy` starts in **FREE** mode. Scout and Champion have prefixes, five or six chest rows, kill effects and different daily bundles via `/daily`. Base storage defaults to three rows. The remaining rows show glowing glass with the rank needed to open each one. The first 27 slots mirror the vanilla chest. Extra slots are saved per UUID. Reducing the row count hides higher slots until the rows are restored. Each of the five loot keys is free on its own cooldown. The Patron badge and Style key are also free in this mode. A Style key unlocks one selected kill effect permanently.

For a real shop use a verified online-mode server or correctly authenticated proxy, and the official Tebex delivery plugin. Configure one-off packages, limit each to one per payment and use [Tebex package commands](https://docs.tebex.io/creators/command-management/an-introduction-to-commands) after the buyer has joined at least once.

| Product | Console command |
| --- | --- |
| Patron chat badge | `warden fulfill {name} patron {transaction}` |
| One Style key | `warden fulfill {name} style_key {transaction}` |

Set the two HTTPS product links under **Store**, then set the mode to **TEBEX**. Missing links in paid mode block checkout. Warden opens a link and relies on Tebex to verify payment and issue the console command. It accepts a transaction once per product. It never collects payment details. Existing free unlocks persist when changing modes. Use a separate test server before launch. Refunds, chargebacks and revocation require operator handling.

Gameplay ranks, equipment and randomized loot remain free. Only the badge and deterministic effect selection have paid delivery paths. Review the [Minecraft Usage Guidelines](https://www.minecraft.net/en-us/usage-guidelines) and your storefront terms before enabling sales.
