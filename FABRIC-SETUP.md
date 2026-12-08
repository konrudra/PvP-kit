# PvP BOT — Fabric setup (v2.0.0)

One JAR per Minecraft version — a Fabric Java JAR cannot run on every
version. **Only these 3 versions are supported in v2.0.0.** Pick the
row that matches your game version exactly.

| Minecraft | Java | Fabric Loader | Fabric API (latest release) | PvP BOT jar |
|---|---|---|---|---|
| 1.21.1 | 21 | 0.20.1 | 0.116.19+1.21.1 | `pvpkit-2.0.0-1.21.1.jar` |
| 1.21.11 | 21 | 0.20.1 | 0.141.7+1.21.11 | `pvpkit-2.0.0-1.21.11.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.0-26.1.2.jar` |

- Fabric Loader: latest stable **0.20.1** for all three versions.
  Installer: https://fabricmc.net/use/installer/
- Fabric API: get the exact version from the table for your game
  version — https://modrinth.com/mod/fabric-api
- Java: **21** for 1.21.1 / 1.21.11, **25** for 26.1.2.
- Put the PvP BOT jar **and** the matching Fabric API jar in the
  `mods` folder. The mod is server-side: it must be installed on the
  server (or in singleplayer, on the integrated server); clients do
  not need it.

## Common Fabric errors

1. **"requires fabric-api >= ..."** — Fabric API is missing, or it
   is the wrong game version. Install the Fabric API jar from the
   table row for your exact Minecraft version.
2. **Loader too old** — reinstall Fabric with **Loader 0.20.1**
   (https://fabricmc.net/use/installer/). Every v2.0.0 jar requires
   `fabricloader >= 0.20.1`.
3. **Wrong Java** — use Java **21** for 1.21.1 / 1.21.11 and Java
   **25** for 26.1.2. A Java-version crash at launch means the wrong
   JDK is running the game.
4. **Wrong mod jar for the game version** — the jar filename must
   match your game version (`pvpkit-2.0.0-1.21.1.jar` only works on
   1.21.1, and so on). There is no universal jar.

## What v2.0.0 has

- `/pvpkit` — full enchanted netherite kit, armour auto-equipped
  (10s cooldown). `/pvpkit save` saves your current inventory/armour
  as your own custom kit (enchantments kept); `/pvpkit custom` loads
  it back; `/pvpkit default` gives the standard netherite kit again.
- `/dock spawn [1-5]` — Dock, the pro fighting bot (mace, strafe,
  shield, bow, ender pearl — ground fight only, never flies).
- `/dock arena` — big Roman colosseum arena (68×52 oval floor,
  stone-brick walls, red seating tiers, wood trim, torches) with a
  small trading hall at the shop spot. Arena protection: nothing
  inside can be broken — no mining, no TNT, no creeper damage.
  `/dock arena remove` clears it.
- `/dock shop` — summons both shopkeepers inside the trading hall:
  the item shopkeeper (every PvP item for diamonds, always stocked,
  incl. trident with Loyalty and Channeling) and **Diamond Dock**,
  who gives unlimited diamonds — 1 dirt = 64 diamonds, trade never
  runs out or locks.
