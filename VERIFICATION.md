# Warden 1.0.0-beta.1 verification

Published JAR SHA-256 `1218865d6f82dfd8c9bdf02588eef66f1c08ef719f728a8701b5ee8ee49bcea4`

All 27 Maven tests passed. The cases cover transfer validation and overflow, time and name parsing, claim geometry, resource and kit defaults, schedules and JSON/YAML round trips.

## Paper server checks

The same JAR was checked by SHA-256 in each isolated server. Each booted on loopback, loaded Warden, reported 117 commands, returned status and kit listings, reloaded the configuration and shut down. Server Java was 21 for the 1.21 series and 25 for 26.x.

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

All 530 compiled Bukkit method and field references resolved on 19 Spigot API versions using the included checker. The 17 versions above also passed the Paper runtime checks. Two additional versions, 1.21.2 and 26.1, were checked against API artifacts only. No Paper server builds for those exact versions appeared in the download inventory. The check does not exercise reflection, runtime semantics or the Spigot server implementation.

## Gameplay checks

- Local test clients on Paper 1.21 and 1.21.11 exercised the starter inventory, faction invitations and joins, banking, private payment, promotion, staff denial, staff inventory restoration, faction chat and Archer kit delivery. The 1.21 client logged a packet decoding warning, so its rendering and packet handling were not fully verified.
- During development on Paper 1.21.11 a wand selected a 5 by 5 plot outside the warzone. The faction paid $13 from $150, set a home, renamed and retained the plot. A separate solo faction death changed DTR from 1.10 to 0.10, applied a freeze and deathban, then staff revival cleared the ban.
- A final-build test on Paper 1.21.11 confirmed the settings inventory toggle, armor-class activation, a legacy splash potion alias, a daily event schedule and persistent JSON state. After restart Warden showed the four test factions and six players.
- The packaged MongoDB driver performed a find and replacement against a local protocol mock on Paper 26.4. No live database, Vault service, large-player stress test or third-party plugin combination was tested.

Startup and sample player checks do not establish exhaustive equivalence with the original plugin.
