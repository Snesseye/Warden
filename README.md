# Warden

I started Warden out of boredom. It’s the HCF plugin I wish I’d had when I was younger. Now I’m sharing it so you can build your own.

— **OofJoa**

Warden is an open-source Java 21 HCF and UHCF plugin for Bukkit-compatible servers. It has 78 top-level commands, seven kits per mode, four armor classes, faction territory, an economy, PvP timers, staff tools and timed events.

[Latest beta](https://github.com/Snesseye/Warden/releases/tag/v1.2.0-beta.11) · [Test matrix](VERIFICATION.md) · [Commands and aliases](src/main/resources/plugin.yml) · [Defaults](src/main/resources/config.yml)

[Map and store setup](FRONTIER.md) · [Vapor comparison](VAPOR.md)

## First boot

1. Stop the server and back up your worlds and plugins. Use a staging server first. Tests used Java 21 for Paper 1.21.x and Java 25 for Paper 26.x.
2. Place **Warden.jar** in `plugins/`. Keep other faction, sidebar, pearl, trade and chest managers off the test server. Vault and EssentialsX are optional. Warden uses EssentialsX directly when enabled, then a registered Vault provider if EssentialsX is absent, then its own balance. Switching providers does not copy or merge balances. Faction banks remain separate.
3. Allow extra startup time for terrain generation. Warden creates `warden_haven` and `warden_reach` and records its regions in `plugins/Warden/`. A new player arrives in the safe citadel. Existing players can use the compass in `/warden` to return there. Read the [map guide](FRONTIER.md) before upgrading an existing server.
4. Check `/admin status`. Open **/admin** to select combat, game mode, color, regional tools and rewards. Configure your footer under Sidebar. Use All settings or search for individual settings. Some install-time values require a restart.
5. The store starts free. Test ranks and keys with `/buy`, then use `/daily`. Read the [store guide](FRONTIER.md#store) before setting up Tebex. Keep gameplay rewards free.

## About and updates

- Ordinary players see the Warden name and version on `/about`, `/warden about`, `/plugins`, `/version` and their common aliases. Staff with `warden.about` or `warden.admin` see OofJoa and the [GitHub link](https://github.com/Snesseye/Warden) on `/about`. Their normal plugin and version commands still use server permissions. This changes command output only. Plugins may still identify themselves through commands, messages or network behavior.
- Administrators can use **/admin → GitHub updates** or `/admin update`. Warden contacts the public GitHub releases API 30 seconds after startup and then every six hours. Manual checks share a one-minute cooldown. **NOTIFY** is the default. **OFF** disables checks. **AUTO** stages a verified JAR for the next regular restart. Set **Include betas** to false for stable releases only.
- Automatic installation trusts maintainers of [Snesseye/Warden](https://github.com/Snesseye/Warden/releases). The checker compares numeric versions, ignores drafts and requires a GitHub SHA-256 digest for the exact `Warden.jar` asset. It checks the download size, digest, plugin name, main class and version. Keep the installed file named `Warden.jar`. Check the server update folder if a pending file already exists. Warden never restarts the server to apply an update. Keep backups before restarting.

## Server list

Warden centers the two lines of the multiplayer message of the day (MOTD) independently. The default title shows **SNSY UHCF | Map 1**. The second line lists Duels, KoTH, Auctions and the scoreboard address. Switching modes updates the title on the next server-list refresh.

Open **/admin → Server MOTD** to edit each line, preview the text in chat or turn the override off to use the server default. Right-click either line to restore its default. In `config.yml`, the same settings are `MOTD.ENABLED`, `MOTD.TITLE` and `MOTD.SUBTITLE`. Use `<mode>`, `<map>` and `<ip>` for live values, `&c` for the system accent and `&l` for bold. Long lines are trimmed to fit. Spacing targets the default Minecraft font and can vary with resource packs.

## Mode switches

- `/servermode hcf` uses normal food healing. `/servermode uhcf` disables natural regeneration when `UHCF.DISABLE_NATURAL_REGEN` is enabled. Both share the faction and event systems. KitMap is a separate setting.
- `/combatstyle legacy` enables rapid attacks, adjusts old tool and weapon damage, Sharpness, Strength, armor reduction, food healing and knockback, and disables sweeping and shields. Native hurt immunity remains. Modern clients have different animations, movement, collision and hit processing, so this is a server-side approximation of 1.7.
- `/combatstyle modern` removes the Warden attack speed modifier and restores native attack cooldowns. Both modes retain the separate HCF rules for timers, abilities and PvP protection.
- Right-click your main-hand sword to guard in either combat style. Paper builds with the supported item components use the native blocking pose while held. Older builds use a brief display in front of the player. The startup log identifies the selected implementation. The fallback cannot reproduce the original first-person animation.

Staff can tune both styles from **/admin → PvP knockback**. Grounded melee against a stationary target starts at 0.48 horizontal velocity and 0.395 lift. A fresh sprint adds 0.23 forward and 0.025 up. Reset sprint for another sprint bonus. Airborne lift is capped at 0.345 and reduced further high above the attacker. The two toggles independently restore the previous legacy calculation or the server's modern knockback. No external knockback plugin is needed.

In legacy mode, rod hits release the player immediately and use the same faction, immunity and combat rules as melee. `LEGACY.ROD_DAMAGE` defaults to one HP before mitigation. Fishing and modern hooking retain their regular behavior.

## Sunharbor

![Sunharbor, reconstructed from the generated world with simplified materials](Sunharbor.png)

New worlds start on the seaside terrace. Existing Haven servers need the [one-time rebuild procedure](FRONTIER.md#upgrading-from-haven) to replace the old spawn and expand the Road and Reach. Default branding is gold (`&6`), Map 1 and `play.snsy.cloud`.

- `/spawn` teleports instantly outside combat. Use `/warden spawn` if another plugin owns the short command. `/f home` is instant within your faction's claim. Outside it, watch for the green spiral and stay still until the countdown ends. Combat restrictions apply to both commands.
- `/warden` opens the player menu. Use `/admin` for staff controls or `/admin items` to take special gear, books, keys and crate rewards. Item grants are logged. Leave Observe, combat and duels first.
- In the End, player blocks expire after 300 ticks (15 seconds at 20 TPS). See [The Reach](FRONTIER.md#the-reach) for the protected areas.
- `/shop` opens 12 buying categories with 260 products, including timber, concrete, glass, redstone and base defenses. Click a product, choose one or a full stack, or adjust by 1, 8 or 16. The emerald confirms the total. Builder supplies also support partial stacks, with their configured bundle price prorated and rounded up. Purchases check funds and space. **Kit items** sells individual pieces of gear. The gold nugget sells the selected quantity. The ingot sells all matching plain items in inventory. Named gear and custom items stay with you.
- Use **/admin → Shop prices** for the catalog. Set a product price to zero to hide it. Submenus have a Back arrow. Press Escape at the first menu.
- `/perks` lets ranked players pick Lightning, Soul, Hearts, Frost, Phoenix, Void or Blossom and toggle kill effects, chat prefix and the spawn aura. `/lff [skills]` shows the player's visible badge and optional skills.
- **Player ranks** in `/admin` and `/rank` open the assignment menu. Select a known player or run `/rank <player> scout|champion|patron|remove|reset`. Scout and Champion assign a tier. Patron toggles the badge. Remove clears local ranks and locks self-selection. Reset releases the tier override to permissions and the store. A downgrade hides extra chest rows without deleting their contents. Set `STORE.FREE_RANK_SELECTION` to false for staff-controlled ranks across the server.
- Regular PvP deaths drop a skull by default. Broadcasts include the killer's remaining HP, the weapon when available, kill counts and underlined teammates. Faction members receive their updated DTR. Practice duels retain their own rules.
- The sidebar centers its address using estimated Minecraft font widths. The tab list and sidebar use small-cap Unicode characters. Resource packs, language and client settings can change their appearance. Change the IP in Sidebar. Unmodified older tab templates upgrade automatically.

## Auctions

- Open `/ah` or **/warden → Auction house** to browse. A price buys the entire displayed stack. Click an offer to review it, then confirm. Make room for one stack first.
- Hold the item and use **Sell held stack** or `/ah sell 125` to list the entire stack for $125. The stack leaves your hand immediately. Use `/ah mine` to review and cancel unsold listings.
- Sales work while you are offline. Use **Collect** or `/ah collect` to transfer proceeds to your account. Any excess over your balance limit stays available for later collection.
- Open **/admin → Auction house** for listing limits and whole-dollar price bounds. Defaults allow ten active listings and $1 to $1,000,000 per stack, subject to the server balance limit. Pausing sales leaves cancellations and collection available. Listings and proceeds use Warden's snapshot storage. Back up the worlds and economy together. Avoid installing a second plugin that owns `/ah`. There is no import of third-party auction data.

## EssentialsX menus

Warden extends the EssentialsX commands when EssentialsX is enabled. It keeps its own kit data in the selected mode. No Essentials files are rewritten.

- Stand at the destination and use EssentialsX `/setwarp <name>`. Use `/warp` to see accessible destinations. Clicking one uses EssentialsX travel checks, costs and delays. Direct `/warp <name>` and `/delwarp <name>` stay with EssentialsX. Grant `essentials.warp`, `essentials.warp.list` and, with per-warp permissions, `essentials.warps.<name>`.
- Use `/kit` or `/kits` to browse class loadouts and open **Essentials kits** for native kits. Use `/kit diamond` for the current Diamond loadout, or `/kit tools` for the standard Essentials kit. A visible native kit takes precedence on a name collision. Use `/warden kits <name>` to select the Warden version directly. The commands share the same Warden class cooldowns.
- Grant `essentials.kit` to use the Essentials command and either `warden.kit.<name>` or `essentials.kits.<name>` for a Warden class. KitMap rules still apply. Without EssentialsX, use `/warden kits`.

## Kits and healing

Use `/warden kits` to right-click a preview or left-click to equip a kit. Players need the associated permission unless KitMap grants access. `/mapkit` shows the current map preview. `/daily` grants the rank bundle and keys. Staff can open **/admin → Kit settings** to edit either profile or change the UHCF apple cooldown.

All seven stock loadouts share a Sharpness III, Unbreaking III diamond sword, rod, enchanted bow, 32 arrows, diamond pickaxe, axe and shovel, 64 steak, one water bucket, one lava bucket, 16 pearls and one each of Speed, Fire Resistance and Invisibility. Class armor and ability items vary by role. Starter gets the common loadout without armor.

- **UHCF** gives 32 golden apples. The default cooldown is five seconds.
- **HCF** provides individual splash potions of Healing II. The Diamond loadout has 20. Class equipment takes priority over extra splashes. Repeated items share one preview icon with a count.
- **Daily rewards** give Scout the Archer loadout and one Supply key. Champion receives Diamond and two Elite keys. Make space first. The timer only starts when the full bundle fits.
- **Mode changes** affect new grants, previews, shop offers, default crate and envoy pools, and killstreak supplies. Issued gear and cooldowns stay in place.

After stopping the server and backing it up, replace the JAR. Stock beta.4 profiles upgrade in place with `*.before-v5.yml` copies. Warden preserves modified kit sections and saved inventory overrides. Compare these with the defaults before applying custom changes. Read the [map upgrade notes](FRONTIER.md) for existing terrain.

## Play

- **Factions** — Start with `/f help`, `/f create <name>`, `/f invite <player>` and `/f join <name>`. At default prices, use `/f claim chunk` for $128 to buy the 16×16 chunk underfoot. A captain or leader can also use `/f claim` with two empty slots. Right-click the Eye to buy this chunk or left- and right-click corners with the hoe, then sneak-left-click or run `/f claim confirm`. Right-click air with the hoe to reset the corners. Every block must be at least 100 blocks from the road. Claims use the faction bank first. If that cannot cover the full price, your personal account pays the full amount. If neither can pay, you keep the tools to retry. The tools cannot enter containers. Both tools clear on successful purchase, cancellation with `/f claim cancel`, drop, death, world change, disconnect or five-minute timeout. Set a home inside the claim. Use `/f map` for nearby bounds. Use `/f show` for your faction or `/f show <faction>` for another. Unaffiliated players can stand inside a claim and use `/f show`. Claim glass is private. Repeat `/f show` to hide it or wait 30 seconds. Set `CLAIM_PREVIEW.SHOW_SECONDS` separately from the wand selection duration. Light blue marks edges, lime marks corners and yellow marks chunk seams. The outline follows the viewer and never edits terrain. The saved claim covers the full height of its X/Z footprint.
- **Death and DTR** — A solo faction starts with 1.1 deaths till raidable. At zero or positive DTR, members retain control of the claim. Outsiders, including allies, cannot build, break blocks or use containers. Only negative DTR opens a player claim to raiding. Protection returns at zero. Independent restrictions such as PvP timers, public regions and server explosion rules still apply. The default freeze lasts 45 minutes. Standard deathbans last 180 minutes. A banned player with a life can reconnect twice within 30 seconds to spend one. Staff can use `/deathban check|revive|rollback <player>`. A rollback needs an empty inventory and an unexpired snapshot. Check for dropped items first.
- **Combat** — New players receive PvP protection. Use `/pvp time` or `/pvp enable`. Damage cancels warmups. A combat disconnect leaves a temporary zombie wearing the player's armor. Use `/logout` outside combat.
- **Classes** — Equip full leather for Archer, golden armor for Bard, iron for Miner or chainmail for Rogue. Class warmups, limits, passive effects, Bard energy costs, clickable items and Miner rewards are configurable. Use `/minereffect` to see thresholds.
- **Bard** — Equip all four gold pieces and wait 10 seconds. With PvP active outside spawn, hold ordinary sugar near faction members for Speed II, then right-click at 25 energy for Speed III. Energy regenerates by one per second. Iron grants resistance, feathers grant jump boost, ghast tears grant regeneration and magma cream grants fire resistance. Right-click blaze powder to strengthen teammates or spider eyes to wither enemies. Open **/shop → Class supplies** for effect levels and costs. No special name or lore is required.
- **Staff** — Open `/staff` to toggle Observe, vanish, staff chat, sidebar or chat controls. **Players** opens read-only inspection, freeze, notes and travel. Enable Observe for travel. The dashboard links to administration screens according to permissions. The older command aliases remain available.
- **Kits** — Archer, Bard, Builder, Diamond, Rogue, King and Starter are defined in [kits.yml](src/main/resources/kits.yml) and [uhcf-kits.yml](src/main/resources/uhcf-kits.yml). Slots 0–35 are storage, 36–39 run from boots to helmet, and 40 is offhand. `/admin kits create <name> <seconds>` and `/admin kits edit <name>` copy the administrator's current inventory. A negative delay is treated as a long one-time cooldown. In-game kit overrides take precedence over the file for the active mode. Extra HCF kit names carry over to UHCF unless removed or overridden there. When converting an extra kit, Warden replaces its healing potions with 32 apples if the kit has no regular apples.
- **Player tools** — Try `/settings`, `/stats`, `/filter`, `/trade`, `/storage`, `/bottle`, `/lives`, `/f chat`, `/tl`, `/focus`, `/report`, `/shopkeeper`, `/duel`, `/crate` and `/envoy`.
- **Signs** — On separate lines write `[Buy]` or `[Sell]`, a modern material, quantity and dollar price. For kit signs use `[Kit]` and the kit name. Use `[Elevator]` with `up` or `down`. Attach a wall sign marked `[Subclaim]` to a chest and list names or a role such as `captains`, `coleaders` or `leader`. The faction leader always has access.

## Events

Aim at each corner and use **/staff → Claims & events → Mark region** before setting an event area. Event regions include the selected height. A cap zone should include players' feet. Use `/loot edit <name>` to store rewards on inventory close and `/loot setamount <name> <count>` to set the number of stacks awarded. The reward key for a KoTH is its name. Other keys include `conquest`, `dtc`, `king` and `enderdragon`.

| Event | Setup and control |
| --- | --- |
| KoTH | `/koth create Hill`, `/koth area Hill`, `/koth settime Hill 15m`, `/koth start Hill`, `/koth stop Hill` |
| Conquest | `/conquest area`, then select each zone and use `/conquest setcapzone red` with red, blue, green or yellow. Use `/conquest start`. |
| Destroy the Core | `/dtc area`, look at the core and run `/dtc set`, then `/dtc start`. |
| Kill the King | `/king start <player>` equips the King kit. Use `/king stop` to cancel. |
| Dragon | `/dragon setspawn` in the End, `/dragon sethealth 600`, `/dragon start`, `/dragon tp` |
| Mountains | `/mountain create ore` or `/mountain create glowstone`, then `/mountain time` or `/mountain respawn ore`. Each name identifies one snapshot. Select up to 32,768 blocks. Regeneration fills air. |
| Schedules | `/schedule create Hill daily 18:30`, `/schedule next`, `/schedule delete <id>`. Set TIMEZONE in config.yml. |
| Map timers | `/sotw start 2h`, `/sotw enable`, `/sotw hideplayers`. Create an EOTW KoTH first, then use `/eotw start 10m`. EOTW disables ordinary safe zones and retains the negative DTR rule. The Crown and the original Frontier spawn stay protected. `/eotw stop` ends it. |

## New tools

- **Mines** — Use **/staff → Mines → Mark region** on each corner, choose **Create mine** and confirm. Use `/mine edit <name>` to set the palette and timer.
- **Crates** — Use `/buy` to claim keys, `/crate` to see the five crates, or `/crate key <player> <type> <amount>` to distribute keys as staff. Left-click a block to spend a key, right-click for a single preview that expands with the reward pool. Types are `basic`, `rare`, `forge`, `mystic` and `royal`. Bind an empty chest, trapped chest, ender chest, shulker box, barrel or beacon with `/crate bind <type>`. The [Sunharbor loot guide](FRONTIER.md#sunharbor-loot) lists the special items and book controls. Stock Elite and Royal pools include higher-tier Protection III armor and a Power IV, Flame I bow. Edit blocks, particles, labels and reward weights in **Crates**. A reward such as `@HEAL 1 25` grants one mode-specific healing supply at weight 25. `@SWORD 1 20` grants the enchanted sword. Plain entries like `DIAMOND 3 10` still work. Envoy pickups and crate wins give both a title and a chat receipt.
- **Menus** — Use Escape or your inventory key to close a screen. Decorative panes follow the system color and have no tooltip. Editable containers, personal storage and real inventories keep their available slots.
- **Envoys** — Look at a solid floor block and use `/envoy add` or `/envoy remove`. Staff can start or stop an event manually. The default map includes eight points on the protected PvP road.
- **Markets** — Staff can create unlimited-stock merchants via Shopkeepers in the settings menu. Player stock is finite. A listing represents one whole stack. See [the map guide](FRONTIER.md) for buying, selling and trading.

## Permissions

| Permission | Grants |
| --- | --- |
| `warden.about` | See author and project details on the about screen |
| `warden.admin` | All plugin administration, including configuration reload and server controls |
| `warden.configure` | Trusted settings editor, including executable reward commands. Some world actions need the corresponding additional permission. |
| `warden.mine.admin`, `warden.crate.admin`, `warden.envoy.admin` | Manage individual resource systems |
| `warden.rank.admin` | Assign or revoke local ranks, including for previously joined offline players |
| `warden.rank.scout`, `warden.rank.champion` | External rank assignments |
| `warden.storage.5`, `warden.storage.6`, `warden.death.lightning` | Additional rows or permission-based kill effect |
| `auctionhouse.use`, `auctionhouse.sell` | Browse, purchase and collect, or create a listing. Both default to true. |
| `warden.staff` | Special item grants, staff mode, freeze, inventory inspection, staff chat, chat moderation, notes and staff-mode visibility |
| `warden.bypass` | Bypass system region and command restrictions. Player claims still require membership or negative DTR. |
| `warden.f.admin` | System factions, claim overrides, forced membership and faction value edits |
| `warden.events` or `warden.<event command>.admin` | All event management or one event command |
| `warden.kit.admin`, `warden.kit.<name>` | Kit management and individual kit access |
| `warden.sign`, `warden.mapkit.edit` | Shop and kit sign creation, map kit editing |
| `warden.deathban`, `warden.lives.admin` | Deathban administration, lives administration |
| `warden.deathban.30`, `warden.deathban.bypass`, `warden.logout.bypass` | Shorter deathban, exemption from deathban login checks, exemption from logout NPCs |
| `warden.<command>` | Restricted utility commands such as `warden.viewdistance`, `warden.setslots` and `warden.setexit` |

Keep privileged permissions limited to trusted operators. Observe mode leaves gear in place and locks interaction. Warden still restores saved inventories from older staff sessions. The `/reboot` countdown requests a server shutdown. Automatic startup requires a server supervisor.

## Configuration and persistence

- Warden turns off advancement broadcasts on startup and world load. Players can still earn advancements. Warden chat uses rank colors and account names, ignoring Essentials operator colors.
- Chat, territory and combat messages omit timestamps, including on upgrades with the old timestamp setting. The sidebar retains its timers. Identical unsafe pearl landing alerts are limited to one every two seconds per player.
- `/admin reload` rereads the configuration and kit definitions. Restart for storage, recipe or save-period changes.
- The default JSON snapshot, or optional YAML snapshot, holds UUIDs, player records, faction data, areas, event state and inventory snapshots. The save interval defaults to 30 seconds. Warden keeps the previous file as a local `.bak`. Back up the entire plugin directory and world together while stopped. Avoid downgrading saved Minecraft items across versions.
- MongoDB mode uses `DATASTORE: MONGO`, `MONGO_DATABASE`, a unique `MONGO_SERVER_ID` and the environment variable `WARDEN_MONGODB_URI`. One server owns each snapshot. A single MongoDB document holds the JSON payload and must fit the document size limit. A local JSON copy is also written. An existing remote record takes precedence at startup. Check for stale files before switching storage.
- When Vault has no provider, the optional bridge exposes whole-dollar accounts for players who have joined. Use the server thread for transactions. Faction banks use the faction commands.

## Scope of this beta

Warden is an independent implementation based on the provided configuration, messages and kit data. There is no automatic conversion of Lazarus player databases, factions, timer files, staff records or third-party permission layouts. Start with a fresh map or plan a separate data import. The tab display uses a header and footer, the claim map lists coordinates, and logout NPCs use Bukkit zombies. Some legacy cosmetic settings, message templates, placeholders, sign details and integration hooks differ. Full parity, concurrency under load, every combat interaction and behavior with other plugins remain unverified. Test the intended server stack before using real player inventories.

## Build and check

Use JDK 21, Maven 3.9+ and Python 3 for the optional linkage check.

```sh
mvn clean package
python tools/check_api.py
```

Use `target/Warden.jar`. The smaller `original-Warden.jar` is an intermediate artifact without the packaged MongoDB driver. The API checker downloads published Spigot API snapshots to `target/apis` unless an alternate cache path is supplied. See [third-party credits](src/main/resources/THIRD-PARTY.txt).

## License

OofJoa’s original Warden code is available under the [MIT License](LICENSE). Third-party libraries and adapted resources retain their existing terms. See the [credits](src/main/resources/THIRD-PARTY.txt).
