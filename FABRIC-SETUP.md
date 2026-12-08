# PvP BOT — Fabric setup (v2.0.1)

One JAR per Minecraft version — a Fabric Java JAR cannot run on every
version. **16 versions are supported in v2.0.1.** Pick the row that
matches your game version exactly.

| Minecraft | Java | Fabric Loader | Fabric API (minimum) | PvP BOT jar |
|---|---|---|---|---|
| 1.21.1 | 21 | 0.20.1 | 0.116.19+1.21.1 | `pvpkit-2.0.1-1.21.1.jar` |
| 1.21.2 | 21 | 0.20.1 | 0.106.1+1.21.2 | `pvpkit-2.0.1-1.21.2.jar` |
| 1.21.3 | 21 | 0.20.1 | 0.114.1+1.21.3 | `pvpkit-2.0.1-1.21.3.jar` |
| 1.21.4 | 21 | 0.20.1 | 0.119.4+1.21.4 | `pvpkit-2.0.1-1.21.4.jar` |
| 1.21.5 | 21 | 0.20.1 | 0.128.2+1.21.5 | `pvpkit-2.0.1-1.21.5.jar` |
| 1.21.6 | 21 | 0.20.1 | 0.128.2+1.21.6 | `pvpkit-2.0.1-1.21.6.jar` |
| 1.21.7 | 21 | 0.20.1 | 0.129.0+1.21.7 | `pvpkit-2.0.1-1.21.7.jar` |
| 1.21.8 | 21 | 0.20.1 | 0.136.1+1.21.8 | `pvpkit-2.0.1-1.21.8.jar` |
| 1.21.9 | 21 | 0.20.1 | 0.134.1+1.21.9 | `pvpkit-2.0.1-1.21.9.jar` |
| 1.21.10 | 21 | 0.20.1 | 0.138.4+1.21.10 | `pvpkit-2.0.1-1.21.10.jar` |
| 1.21.11 | 21 | 0.20.1 | 0.141.7+1.21.11 | `pvpkit-2.0.1-1.21.11.jar` |
| 26.1 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.jar` |
| 26.1.1 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.1.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.2.jar` |
| 26.2 | 25 | 0.20.1 | 0.161.1+26.2 | `pvpkit-2.0.1-26.2.jar` |
| 26.3 | 25 | 0.20.1 | 0.169.0+26.3 | `pvpkit-2.0.1-26.3.jar` |

- Fabric Loader: latest stable **0.20.1** for all 16 versions.
  Installer: https://fabricmc.net/use/installer/
- Fabric API: get the exact version from the table for your game
  version — https://modrinth.com/mod/fabric-api — the API jar is
  per-Minecraft-version, so the 1.21.1 API does NOT work on 1.21.11,
  and so on. (For 26.1 / 26.1.1 the 0.155.4+26.1.2 API release also
  covers those versions.)
- Java: **21** for all 1.21.x, **25** for all 26.x.
- Put the PvP BOT jar **and** the matching Fabric API jar in the
  `mods` folder. The mod is server-side: it must be installed on the
  server (or in singleplayer, on the integrated server); clients do
  not need it.

## Before you launch — read this

- **Delete old jars.** Remove every `pvpkit-2.0.0-*.jar` from your
  `mods` folder, and keep only the ONE `pvpkit-2.0.1-<version>.jar`
  that matches your game version. Old and new jars side by side is
  the most common way to load the wrong one.
- **Remove non-matching mods.** Other mods that need a different
  Minecraft version will block the whole launch even when PvP BOT is
  fine — for example "Hotwire for 26.4" (needs MC 26.4+) and "MacOS
  Input Fixes" (needs MC before 26.1) must not sit in a 26.1.2
  instance. If Fabric says "Incompatible mods found!", read the
  whole error: it names the mod that is actually wrong.
- **Loader must be 0.20.1.** Every v2.0.1 jar requires
  `fabricloader >= 0.20.1`. On Loader 0.19.5 the 1.21.x jars and the
  26.1.2 jar refuse to load while the other 26.x jars load — that
  "some versions work, some don't" pattern is a too-old Loader.

## Common Fabric errors

1. **"requires fabric-api >= ..."** — Fabric API is missing, or it
   is the wrong game version. Install the Fabric API jar from the
   table row for your exact Minecraft version.
2. **Loader too old** — reinstall Fabric with **Loader 0.20.1**
   (https://fabricmc.net/use/installer/). Every v2.0.1 jar requires
   `fabricloader >= 0.20.1`.
3. **Wrong Java** — use Java **21** for 1.21.x and Java **25** for
   26.x. A Java-version crash at launch means the wrong JDK is
   running the game.
4. **Wrong mod jar for the game version** — the jar filename must
   match your game version (`pvpkit-2.0.1-1.21.1.jar` only works on
   1.21.1, and so on). There is no universal jar.
5. **"Incompatible mods found!" naming a different mod** — that mod
   is the problem, not PvP BOT. Remove or update it (see above).

## What v2.0.1 has

- `/pvpkit` — full enchanted netherite kit, armour auto-equipped
  (10s cooldown). `/pvpkit save` saves your current inventory/armour
  as your own custom kit (enchantments kept); `/pvpkit custom` loads
  it back; `/pvpkit default` gives the standard netherite kit again.
- `/dock spawn [n]` — spawn **1–50** bots at once (default 1),
  staggered so they don't all appear in one tick, spread out in a
  ring. Exactly ONE bot is named **Dok** — the main one, with a
  shining gold name and glowing outline. The other bots get random
  names (and random skins when a skin pool is configured). Dok
  fights like a pro: mace smashes, axe vs shields, sword/axe jump
  crits, bow with aim prediction, crossbow, ender pearls, wind
  charges, shield blocks, potions, real eating and healing, retreat
  when hurt — ground fight only, never flies. **You** never act
  automatically: 100% of the automation belongs to the bots.
  **Dok has 20 HP (10 hearts — normal player health, same as you).**
- `/dock mode [name]` — PvP mode: `mixed` (default, best weapon per
  situation), `sword`, `axe`, `mace`, `crystal` (obsidian + end
  crystals, detonated from a safe distance), `anchor` (respawn
  anchors + glowstone). Crystal and anchor only work outside the
  protected arena — inside it Dok fights melee instead. No arg
  lists the modes and shows the current one.
- `/dock list` — list the living bots. `/dock speed <0.2–0.6>` —
  change how fast the bots move (default 0.35).
- Click-to-spawn: after `/dock arena`, an NPC villager ("Click to
  spawn Dok") stands at the arena — right-click him to spawn a bot,
  one per click (Dok first, then random-named bots). `/dock npc`
  places him again. No arena built yet → nothing to click.
- `/dock arena` — big Roman colosseum arena (110×90 oval, sand
  floor, 8 red/white seating tiers, quartz-column facade with
  glowing windows, red roof rim, torches, outside stairs, green
  gate), with the trading hall moved outside the fighting floor.
  Arena protection: nothing inside can be broken — no mining, no
  TNT, no creeper damage. `/dock arena remove` clears it.
- `/dock shop` — summons both shopkeepers in the trading hall:
  the item shopkeeper (every PvP item for diamonds, always stocked,
  incl. trident with Loyalty and Channeling) and **Diamond Dok**,
  who gives unlimited diamonds — 1 dirt = 64 diamonds, trade never
  runs out or locks.
- Bots come back after a server restart (saved in
  `config/pvpkit/bots.json`). Random skins come from
  `config/pvpkit/skins.json` — pre-signed Mojang texture properties
  only (see `skins.json.example`); with an empty pool, bots copy the
  spawner's skin instead.
