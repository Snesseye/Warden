# Vapor comparison

Compared the supplied Vapor 2.7.4-HOTFIX plugin descriptor, packaged settings and class inventory with Warden 1.1.0-beta.2. This was a static comparison. A documented command or setting does not establish how it behaves on a live server.

| Area | Warden coverage | Vapor features still separate or missing |
| --- | --- | --- |
| Factions | Ranks, home, ally chat, claim wand, map, bank, lives, DTR, raid state, territory messages | Rally and recruitment tooling, advanced friendly-fire controls, point multipliers and fine-grained regeneration management |
| Combat | HCF/UHCF, legacy/modern switch, class gear, pearls, cooldowns, combat logout NPCs, arrow HP | Soup mode, Archer upgrades, Bomber, Ghost, Mage and Jumper classes, potion counter |
| Power items | Class-specific abilities, XP bottles, limited-use crowbar, envoy flare | Grappling hook, switcher, pocket Bard, freeze gun, fast pearl, pre-pearl, fall protection and raid invisibility variants |
| Events | KoTH, Conquest, DTC, King, dragon, mountain, scheduled captures, SOTW and EOTW | Tournaments, Gulag, dedicated end-of-map FFA, custom timer editor |
| Duels | One protected arena with a pending challenge, countdown, exit controls and gear retention | Full fight queues, multiple arena selection, spectator and bracket systems |
| Rewards | Crates, envoys, rank kits, daily claims and a store | Dedicated giveaway, bounty, package and block-shop systems, external voting and partner workflows |
| Staff | Freeze, reports, staff chat, staff mode, notes, permissioned settings and event tools | Panic, troll, freeze-all, staff module suite, copy-inventory and broader moderation automation |
| Client and community | Sidebar, chat badges, tab header and footer | Lunar waypoints, Discord synchronization, creator commands and other network-specific integrations |

The new world pair, renewing bedrock quarry, rank storage, shopkeepers and guarded two-party trade are Warden implementations. Third-party plugins are not packaged. Installing other HCF cores or multiple chest, combat and scoreboard managers together can create conflicts.

The command comparison covered the supplied EssentialsX descriptor, [EssentialsX 2.x](https://raw.githubusercontent.com/EssentialsX/Essentials/2.x/Essentials/src/main/resources/plugin.yml) and the spawn commands. The requested `/spawn` now overlaps EssentialsSpawn. Use `/warden spawn` to reach Warden's timed teleport directly. Warden provides no other standalone general teleport, economy, private message, moderation punishment, generic kit or Ender Chest command under those names. Class kits live under `/warden kits`. Use `/storage` for the extra rows. Custom server aliases and add-ons still need checking on the target server.
