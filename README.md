# Warden

A Java 21 HCF core for Bukkit-compatible servers. This beta rebuilds gameplay described by the supplied Lazarus 0.4.2 resources. It has 117 top-level commands, seven converted kits, four armor classes, faction territory, an economy, PvP timers, staff tools and timed events.

[Private release](https://github.com/Snesseye/Warden/releases/tag/v1.0.0-beta.1) · [Test matrix](VERIFICATION.md) · [Commands and aliases](src/main/resources/plugin.yml) · [Defaults](src/main/resources/config.yml)

## First boot

1. Start with a separate Paper server and a backup of your map. Use the Java runtime required by that server. Tests used Java 21 for 1.21.x and Java 25 for 26.x.
2. With the server stopped, put **Warden.jar** in `plugins/`. Keep legacy Lazarus and other faction cores off this test server. Review overlapping commands from Essentials, chat, economy, region and scoreboard plugins.
3. Start the server and run `/warden status`. Warden writes its own files in `plugins/Warden/`. Vault is optional.
4. As an operator, stand at the intended spawn and use `/setspawn world`. Create a protected spawn with `/f systemcreate Spawn`, then `/f claimfor Spawn`.
5. Left-click and right-click blocks with the wand to select opposite corners. Sneak and left-click to confirm. On this new region, run `/f safezone Spawn` and `/f deathban Spawn` once each. These commands toggle flags. A system region starts with deathbans enabled.

Claims span the full world height. The default Overworld warzone extends 1,000 blocks from the origin. Ordinary claims belong outside it, within the 3,000-block border. Adjust both settings to match your map. The warzone alone does not grant safe-zone protection.

## Play

- **Factions** — Start with `/f help`, `/f create <name>`, `/f invite <player>` and `/f join <name>`. Fund claims with `/f deposit 100`. Use `/f claim`, select two corners and confirm with a sneak-left-click or `/f claim confirm`. Right-click air to reset. Set a home inside the claim. Use `/f map` for nearby bounds.
- **Death and DTR** — A solo faction starts with 1.1 deaths till raidable. At zero DTR the claim opens to enemies. The default freeze lasts 45 minutes. Standard deathbans last 180 minutes. A banned player with a life can reconnect twice within 30 seconds to spend one. Staff can use `/deathban check|revive|rollback <player>`. A rollback needs an empty inventory and an unexpired snapshot. Check for dropped items first.
- **Combat** — New players receive PvP protection. Use `/pvp time` or `/pvp enable`. Damage cancels warmups. A combat disconnect leaves a temporary zombie wearing the player's armor. Use `/logout` outside combat.
- **Classes** — Equip full leather for Archer, golden armor for Bard, iron for Miner or chainmail for Rogue. Class warmups, limits, passive effects, Bard energy costs, clickable items and Miner rewards are configurable. Use `/minereffect` to see thresholds.
- **Kits** — Archer, Bard, Builder, Diamond, Rogue, King and Starter are defined in [kits.yml](src/main/resources/kits.yml). Slots 0–35 are storage, 36–39 run from boots to helmet, and 40 is offhand. `/kit create <name> <seconds>` and `/kit edit <name>` copy the administrator's current inventory. A negative delay is treated as a long one-time cooldown. In-game kit overrides take precedence over the file.
- **Player tools** — Try `/settings`, `/stats`, `/filter`, `/balance`, `/pay`, `/bottle`, `/lives`, `/f chat`, `/tl`, `/focus`, `/message`, `/ignore`, `/report` and `/request`.
- **Signs** — On separate lines write `[Buy]` or `[Sell]`, a modern material, quantity and dollar price. For kit signs use `[Kit]` and the kit name. Use `[Elevator]` with `up` or `down`. Attach a wall sign marked `[Subclaim]` to a chest and list names or a role such as `captains`, `coleaders` or `leader`. The faction leader always has access.

## Events

Select two corners with `/wand` before setting an event area. Event regions include the selected height. A cap zone should include players' feet. Use `/loot edit <name>` to store rewards on inventory close and `/loot setamount <name> <count>` to set the number of stacks awarded. The reward key for a KoTH is its name. Other keys include `conquest`, `dtc`, `king` and `enderdragon`.

| Event | Setup and control |
| --- | --- |
| KoTH | `/koth create Hill`, `/koth area Hill`, `/koth settime Hill 15m`, `/koth start Hill`, `/koth stop Hill` |
| Conquest | `/conquest area`, then select each zone and use `/conquest setcapzone red` with red, blue, green or yellow. Use `/conquest start`. |
| Destroy the Core | `/dtc area`, look at the core and run `/dtc set`, then `/dtc start`. |
| Kill the King | `/king start <player>` equips the King kit. Use `/king stop` to cancel. |
| Dragon | `/dragon setspawn` in the End, `/dragon sethealth 600`, `/dragon start`, `/dragon tp` |
| Mountains | `/mountain create ore` or `/mountain create glowstone`, then `/mountain time` or `/mountain respawn ore`. Each name identifies one snapshot. Select up to 32,768 blocks. Regeneration fills air. |
| Schedules | `/schedule create Hill daily 18:30`, `/schedule next`, `/schedule delete <id>`. Set TIMEZONE in config.yml. |
| Map timers | `/sotw start 2h`, `/sotw enable`, `/sotw hideplayers`. Create an EOTW KoTH first, then use `/eotw start 10m`. EOTW makes player factions raidable and disables safe zones. `/eotw stop` ends it. |

## Permissions and modes

| Permission | Grants |
| --- | --- |
| `warden.admin` | All plugin administration, including configuration reload and server controls |
| `warden.staff` | Staff mode, freeze, inventory inspection, staff chat, chat moderation, notes, spy and vanish |
| `warden.bypass` | Exemption from region and command restrictions |
| `warden.f.admin` | System factions, claim overrides, forced membership and faction value edits |
| `warden.events` or `warden.<event command>.admin` | All event management or one event command |
| `warden.kit.admin`, `warden.kit.<name>` | Kit management and individual kit access |
| `warden.sign`, `warden.mapkit.edit` | Shop and kit sign creation, map kit editing |
| `warden.deathban`, `warden.lives.admin`, `warden.economy` | Deathban administration, lives administration, economy administration |
| `warden.deathban.30`, `warden.deathban.bypass`, `warden.logout.bypass` | Shorter deathban, exemption from deathban login checks, exemption from logout NPCs |
| `warden.<command>` | Restricted utility commands such as `warden.fly`, `warden.setspawn`, `warden.give` and `warden.reboot` |

Keep privileged permissions limited to trusted operators. Staff mode stores the player's inventory and restores it on exit. The `/reboot` countdown requests a server shutdown. Automatic startup requires a server supervisor.

HCF is the default. For the UHCF-style healing rule enable `UHCF.DISABLE_NATURAL_REGEN`. Enable `KITMAP_MODE.ENABLED` for KitMap access and kill rewards. Review reward commands before enabling them. Automatic item clearing defaults to off, and the King reward omits the legacy permissions-group change.

## Configuration and persistence

- `/warden reload` rereads the configuration and kit definitions. Restart for storage, recipe or save-period changes.
- The default JSON snapshot, or optional YAML snapshot, holds UUIDs, player records, faction data, areas, event state and inventory snapshots. The save interval defaults to 30 seconds. Warden keeps the previous file as a local `.bak`. Back up the entire plugin directory and world together while stopped. Avoid downgrading saved Minecraft items across versions.
- MongoDB mode uses `DATASTORE: MONGO`, `MONGO_DATABASE`, a unique `MONGO_SERVER_ID` and the environment variable `WARDEN_MONGODB_URI`. One server owns each snapshot. A single MongoDB document holds the JSON payload and must fit the document size limit. A local JSON copy is also written. An existing remote record takes precedence at startup. Check for stale files before switching storage.
- The optional Vault bridge exposes whole-dollar accounts for players who have joined. Use the server thread for transactions. Faction banks use the faction commands.

## Scope of this beta

Warden is an independent implementation based on the provided configuration, messages and kit data. There is no automatic conversion of Lazarus player databases, factions, timer files, staff records or third-party permission layouts. Start with a fresh map or plan a separate data import. The tab display uses a header and footer, the claim map lists coordinates, and logout NPCs use Bukkit zombies. Some legacy cosmetic settings, message templates, placeholders, sign details and integration hooks differ. Full parity, concurrency under load, every combat interaction and behavior with other plugins remain unverified. Test the intended server stack before using real player inventories.

## Build and check

Use JDK 21, Maven 3.9+ and Python 3 for the optional linkage check.

```sh
mvn clean package
python tools/check_api.py
```

Use `target/Warden.jar`. The smaller `original-Warden.jar` is an intermediate artifact without the packaged MongoDB driver. The API checker downloads published Spigot API snapshots to `target/apis` unless an alternate cache path is supplied. See [third-party credits](src/main/resources/THIRD-PARTY.txt).
