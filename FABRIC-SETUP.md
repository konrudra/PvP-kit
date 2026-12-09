# PvP BOT — Fabric setup (v2.0.1)

One JAR per Minecraft version — a Fabric Java JAR cannot run on every
version. **5 versions are supported in v2.0.1.** Pick the row that
matches your game version exactly.

| Minecraft | Java | Fabric Loader | Fabric API (minimum) | PvP BOT jar |
|---|---|---|---|---|
| 1.21.1 | 21 | 0.20.1 | 0.116.19+1.21.1 | `pvpkit-2.0.1-1.21.1.jar` |
| 1.21.11 | 21 | 0.20.1 | 0.141.7+1.21.11 | `pvpkit-2.0.1-1.21.11.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.2.jar` |
| 26.3 | 25 | 0.20.1 | 0.169.0+26.3 | `pvpkit-2.0.1-26.3.jar` |
| 26.4 | 25 | 0.20.1 | 0.169.2+26.4 | `pvpkit-2.0.1-26.4.jar` |

- Fabric Loader: latest stable **0.20.1** for all 5 versions.
  Installer: https://fabricmc.net/use/installer/
- Fabric API: get the exact version from the table for your game
  version — https://modrinth.com/mod/fabric-api — the API jar is
  per-Minecraft-version, so the 1.21.1 API does NOT work on 1.21.11,
  and so on.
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
  when hurt — on-foot fight only, never flies. **You** never act
  automatically: 100% of the automation belongs to the bots.
  **Dok has 20 HP (10 hearts — normal player health, same as you).**
- `/dock mode [name]` — PvP mode: `mixed` (default, best weapon per
  situation), `sword`, `axe`, `mace`, `crystal` (obsidian + end
  crystals, detonated from a safe distance), `anchor` (respawn
  anchors + glowstone). All six modes are fixed in code: mace
  smashes now land through a dedicated hit path, the axe holds
  steady, and crystal/anchor check an 8-block safety margin and
  warn in chat when too close. Crystal and anchor only work outside
  the protected arena — inside it Dok fights melee instead. No arg
  lists the modes and shows the current one.
- Potions active from the start: on Dok, Strength II + Speed II
  for 3 minutes and Fire Resistance I for 5 minutes, already
  applied before the fight and refreshed before they run out.
  Dok never places a cobweb. Exactly 1 firework rocket is in the
  player kit only, for elytra flight — bots get none and never fly.
- Your inventory restores itself: die and you respawn with the
  same kit, and kit items refill while you fight in the arena.
  Restored items stay inside your inventory only — nothing ever
  drops on the floor from you, not even when you die, and anything
  that does drop despawns instantly.
- `/dock list` — list the living bots. `/dock speed <0.2–0.6>` —
  change how fast the bots move (default 0.35).
- Click-to-spawn: after `/dock arena`, an NPC villager ("Click to
  spawn Dok") stands at the arena — right-click him to spawn a bot,
  one per click (Dok first, then random-named bots). `/dock npc`
  places him again. No arena built yet → nothing to click.
- `/dock arena` — pure-circle stadium arena (fighting floor radius
  30, outer edge radius 60, 12 seating tiers, stepped quartz roof
  with a circular sunlight opening, gate on the +X side, stairs
  on the −X side with 12 steps), with the trading hall outside
  the fighting floor. Arena protection: nothing in the arena can
  be broken — floor, walls, tiers, roof and exterior are all
  unbreakable, breaking and explosions are blocked, and the arena
  is saved to `config/pvpkit/arena.json` and restored on restart.
  `/dock arena remove` clears it.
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
