# PvP BOT

![PvP BOT](logo.png)

A Minecraft **Fabric** mod by Rudra — built for **16 Minecraft
versions, 1.21.1–1.21.11 and 26.1–26.3** (one JAR per version). The mod is called **PvP BOT**
(mod id `pvpkit`,
kept unchanged so existing commands still work) and the AI fighting
bot inside it is named **Dock** (D O K). This is v2 — it replaces the
old 1.21.1-only PvP kit v1.

## v2.0.1 — what changed

**Fixed — `/dock spawn` did nothing (v2.0.0 bug).** Dock never
appeared because the fake connection had no Netty channel, and
vanilla's join code (`PlayerManager.onPlayerConnect` on 1.21.x,
`PlayerList.placeNewPlayer` on 26.x) ends with a
`channel.writeAndFlush(...)` — null channel, `NullPointerException`,
join aborted before Dock was added to the player list. Fixed in
`FakeConnection` (own code, no mixin): the inbound-protocol switch
is now done without touching the channel. Herobot solves the same
problem by giving its fake connection a real `EmbeddedChannel`.

**Fixed — the real player must never act automatically.** The AI
now has a hard guard in `DockBot.onServerTick`: it only ever ticks
the exact bot object created in `spawn()` (no player lookup by UUID
at all), and only if that bot's UUID is still in the bot list, his
name is "Dock", and his network handler is the one registered at
spawn and points back at him. Any failure drops the entry and logs a
warning — the entity is never acted on. **100% of the automation
belongs to Dock (pearl, wind charge, eat, shield, strafe); 0% to
the player.** Every item Dock consumes is also logged
(`[Dock] Dock used minecraft:ender_pearl`, …), so the game log
proves who used what. An audit of the whole mod found no other
code path that can make the player use an item: `/pvpkit`,
`/pvpkit save/custom/default`, `/dock shop` and the arena code only
hand out or place things — they never trigger item use.

**Also in v2.0.1:** Dock now teleports to his spawn spot (proper
teleport, like Herobot) instead of just moving his position, so
other players see him where he is; keepalive answering was added
for 26.x (1.21.x already had it), so Dock no longer risks a
`disconnect.timeout` after ~15–30 seconds; and Dock jumps walls in
his way instead of pushing into them (simple pathing help, own
code, inspired by PVP Bot's BotNavigation). Not adopted from the
references: factions, crystal PvP, anchor PvP, elytra flight,
action packs — out of scope for a pro-fighter bot.

**Tested in-game by the author — fully working.** `/dock spawn`
works, Dock fights, kit/arena/shop work.

**v2.0.1 now covers all 16 versions** (1.21.1–1.21.11, 26.1,
26.1.1, 26.1.2, 26.2, 26.3) — the spawn fix, hard guard, custom
kit, shop, arena and all commands are ported to every version, each
with its own JAR that declares exactly its own game version and
Fabric API, so Fabric never refuses to load it for a version
mismatch. **1.21.5 needed its own tree** (`src-1215`): in 1.21.5
`NetworkState` moved to `net.minecraft.network.state`, the
inventory `selectedSlot` field became private (use
`getSelectedSlot()`/`setSelectedSlot()`), and `VillagerData` takes
`RegistryEntry` villager type/profession. **26.2/26.3** use the new
coloured-block API (`Blocks.WOOL.red()` etc. — per-colour fields
like `Blocks.RED_WOOL` no longer exist there), so 26.2 has its own
tree (`src-262`).

**Arena resized to ~110×90** (from the reference photos the author
sent): the colosseum is now much bigger than the old 68×52 — a
56×46 fighting floor, 5 tiers of red seating, 12 torch pillars,
green gate banner, oak-plank rim ring, and the same trading hall;
arena protection covers the whole enlarged bounds.

**Commands are failure-proof now.** Every command handler is
wrapped so a bug can never again show up as Brigadier's generic
"unexpected error": if anything throws, the player gets a clear
red chat message naming what failed and why, and the full stack
trace goes into `latest.log`. A corrupt saved custom-kit line is
skipped (with a warning) instead of failing the whole
`/pvpkit custom`.

## Commands — the full list

| Command | What it does |
|---|---|
| `/pvpkit` (also `/dockkit`) | Full enchanted netherite PvP kit, armour auto-equipped (10s cooldown) |
| `/pvpkit save` | Save your current inventory/armour as your custom kit (enchantments kept) |
| `/pvpkit custom` | Load your saved custom kit (10s cooldown) |
| `/pvpkit default` | Back to the standard netherite kit |
| `/dock spawn` | Spawn 1 Dock bot |
| `/dock spawn 3` / `/dock spawn 4` | Spawn 3 or 4 Dock bots at once (1–5, max 5) |
| `/dock remove` | Remove **all** living Dock bots |
| `/dock arena` | Build the big Roman colosseum arena (110×90, protected) with a trading hall |
| `/dock arena remove` | Clear the last arena built in this session |
| `/dock shop` | Summon the shopkeepers — item shop + Diamond Dock (unlimited diamonds) |
| `/dock help` (or just `/dock`) | List all commands in-game |

All commands are permission level 0, so they work in singleplayer
without cheats enabled and on small servers.

## 1. Enchanted netherite PvP kit — `/pvpkit` (also `/dockkit`)

Gives you the full kit (10-second cooldown, excess items drop at your
feet, armour is **equipped on you automatically** — whatever you were
wearing moves into your inventory first, never deleted — and a totem
moves into your offhand if it is free):

- **Sword:** netherite, Sharpness V, Fire Aspect II, Unbreaking III,
  Mending, Sweeping Edge III
- **Axe:** netherite, Sharpness V, Efficiency V, Unbreaking III, Mending
- **Mace:** Density V, Wind Burst I, Unbreaking III, Mending
- **Bow:** Power V, Infinity, Flame, Punch II, Unbreaking III
- **Shield:** Unbreaking III, Mending
- **Elytra:** Unbreaking III, Mending — **for the player only**
  (see the Dock section: Dock never flies and never gets one)
- **Armour:** full netherite — Protection IV, Unbreaking III, Mending on
  all pieces, Respiration III on the helmet, Thorns III on the
  chestplate, Feather Falling IV on the boots
- **Consumables:** 64 ender pearls, 64 golden apples, 1 enchanted golden
  apple, 4 totems of undying, 64 wind charges, 64 steak, 64 arrows,
  64 cobblestone, 1 water bucket
- **Splash potions:** 9× Strength II, 8× Speed II, 3× Instant Health II

## 2. Dock — the fighting bot

Dock is a **real fake player**, not a mob: he is a `ServerPlayerEntity`
with a `GameProfile`, registered through a fake connection (the same
trick the Carpet mod uses), so he renders as a player with a skin, not
a husk. His skin is copied from the player who spawned him — if you
spawn Dock while wearing your own skin, Dock wears it too (a
server-side mod cannot serve an arbitrary PNG as a skin: clients
download skins from Mojang's texture server using the texture URL in
the profile, so your skin PNG is not embedded in the mod).

**Dock's loadout — he spawns fully equipped and ready to fight
immediately, no empty hands, no unequipped gear:**

- Netherite armour **worn** (same enchants as the kit)
- Hotbar: sword slot 1, mace slot 2, bow slot 3, axe slot 4 — he
  switches between them as he fights
- **Shield in offhand** by default; a **totem swaps into the offhand**
  when his HP drops below 10%
- Inventory stocked and actually used by his AI: ender pearls, golden
  apples, wind charges, splash potions, arrows, steak, totems

**How he fights (pro-player behaviour):**

- **Strafes** around you, flipping direction every ~30 ticks, and
  **sprints** to close gaps
- **Bow at range** (over ~14 blocks): draws the bow, aims, and shoots
- **Mace smash:** when close and the smash is ready, he uses a wind
  charge to jump, then smashes down with the mace on the way down —
  then **lands and keeps fighting on the ground**
- **Ender pearl** to close the distance when far away (over ~18 blocks)
- **Golden apple** when his HP drops below 30%
- **Shield block** between swings; **critical hits** on the way down
  from a jump
- **No flying, ever.** Dock does not use an elytra, does not hover, and
  does not fly away to escape. His mace use is a ground-based
  wind-charge jump + smash, exactly the way a normal player does it.
  The elytra in the kit is for the player only.

**Stats (same as v1):** 80 HP (40 hearts), movement speed 0.35,
attack damage 10. He drops his equipped kit when killed (100% drop
chance).

**Multi-spawn:** `/dock spawn 3` or `/dock spawn 4` spawns that many
Dock bots at once (max 5 per command, so it can't lag the game).
Repeated `/dock spawn` calls stack — each call adds bots instead of
replacing the existing ones. `/dock remove` removes every living Dock
bot.

## 3. Arena — `/dock arena`

Builds a **big Roman colosseum** (king-practice arena) centred on
you — not a plain square:

- **Wide oval floor, 110×90 blocks total** (fighting floor 56×46,
  half-length 28, half-width 23), dirt/stone checker floor, flat
  and even
- **Stone-brick walls, 6 blocks high**, with an oak-plank rim on top
  and 12 oak-log pillars with torches — no roof
- **5 tiers of raised red-wool spectator seating** on solid
  stone-brick steps around the outside of the wall, with an
  oak-plank rim ring at the outer edge
- **Entrance gate** on the +X side, oak gate posts, 3 blocks wide,
  with a green-wool banner above it
- **Same blocks as the reference images:** stone bricks, red wool /
  red concrete seating, oak wood trim, torches and glowstone — no
  obsidian-only look, no cobblestone
- **Floor markers:** gold block = centre, emerald block = player
  spawn side, redstone block = Dock spawn side (opposite), diamond
  block = shop spot at the edge
- **Trading hall:** a small stone-brick shop (7×5, oak posts, plank
  roof, red-wool trim and carpet, torches) right next to the shop
  spot, housing both shopkeeper villagers
- **Arena protection:** nothing inside the arena can be broken —
  mining, TNT, creepers and explosions are all blocked. Only
  `/dock arena remove` can clear it

The floor is placed at your feet level and only the space inside the
arena is cleared, so your existing builds outside the arena are
untouched. `/dock arena remove` clears the last arena built in this
session — it only removes arena blocks (stone bricks, red wool,
oak logs/planks, torches, dirt, stone, gold, emerald, redstone,
diamond, red carpet), so it never deletes your own builds. It also
clears the trading hall. If you built more than one arena, only the
last one is tracked.

## 4. Shop — `/dock shop`

Summons **two shopkeeper villagers** inside the arena's trading
hall (or next to you if no arena is built). Both stand still (AI
disabled) and never despawn:

- **Dock Shop** (item shopkeeper) — trades **every useful PvP item**
  for diamonds, always stocked, never locks out:
  - Weapons: enchanted netherite sword, axe, mace, bow, crossbow,
    **trident with Loyalty III** and **trident with Channeling**
  - Armour: full enchanted netherite set, shield, elytra
  - Consumables: ender pearls, golden/enchanted apples, totems,
    wind charges, potions (Strength, Speed, Instant Health),
    arrows, firework rockets, water/lava buckets, obsidian,
    oak planks, golden carrots, steak, cobblestone, netherite ingots
- **Diamond Dock** (unlimited-diamond villager) — **1 dirt → 64
  diamonds**, and the trade never runs out or locks, so he keeps
  giving diamonds again and again, forever. It is a villager trade
  in-game, not a chat command. No restock needed.

## Versions — read this first

One JAR per Minecraft version (one Fabric Java JAR cannot run on every
version). Pick the JAR that matches your game version:

<!-- Per-version setup table: see FABRIC-SETUP.md -->

| Minecraft | Java | Fabric Loader | Fabric API (latest release) | PvP BOT jar |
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
| 26.1 | 25 | 0.19.5 | 0.145.1+26.1 | `pvpkit-2.0.1-26.1.jar` |
| 26.1.1 | 25 | 0.19.5 | 0.145.4+26.1.1 | `pvpkit-2.0.1-26.1.1.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.2.jar` |
| 26.2 | 25 | 0.19.5 | 0.161.1+26.2 | `pvpkit-2.0.1-26.2.jar` |
| 26.3 | 25 | 0.19.5 | 0.169.0+26.3 | `pvpkit-2.0.1-26.3.jar` |

Full install steps and the 4 common Fabric errors are in
**[FABRIC-SETUP.md](FABRIC-SETUP.md)** — read it before installing.

- **1.21.x builds:** Yarn mappings, Java 21, Fabric Loader 0.20.1,
  Fabric API for that version.
- **26.x builds:** the game is unobfuscated — Mojang names directly,
  Java 25, Fabric Loader 0.19.5 (0.20.1 for 26.1.2), no Yarn, no
  intermediary, no remap.
- **Requires Fabric API** (the version matching your game) in the
  `mods` folder alongside this mod.
- **NOT all versions in one JAR.** Do not list any single JAR as
  all-versions on any upload page — each JAR works only on the
  Minecraft version in its filename.
- **Server-side mod:** install it on the server (or in singleplayer);
  clients don't need it.

## Cracked / premium

This mod **does not check account type at all** — there is no login or
auth code in it. It works exactly the same for cracked and premium
players, because mods don't do login authentication; the server decides
who can join.

## Bedrock / PE

**Not supported by this Java mod.** Fabric mods run on Minecraft:
Java Edition only. Bedrock / Pocket Edition is a different game with
different code, and a Fabric Java JAR cannot run on it. A Bedrock
version would need a separate Bedrock addon (`.mcaddon`) — that is a
different project, not this mod.

## Install

**Read [FABRIC-SETUP.md](FABRIC-SETUP.md) first** — it has the
per-version table (Java, Loader 0.20.1, exact Fabric API file) and
the fix for every common Fabric error.

1. Install Fabric Loader for your Minecraft version (see the table
   above — 0.20.1 for 1.21.x and 26.1.2, 0.19.5 for 26.1, 26.1.1,
   26.2 and 26.3) with the right Java (21 for 1.21.x, 25 for 26.x).
2. Put `pvpkit-2.0.1-<your version>.jar` **and** the matching Fabric
   API into the `mods` folder.
3. Launch (singleplayer or a Fabric server). The log should say:
   `[PvP BOT] loaded v2.0.1 — /dockkit, /pvpkit, /dock spawn [1-5] | /dock remove | /dock arena | /dock shop | /dock help`
4. In game: `/pvpkit`, then `/dock arena`, `/dock spawn 3`, and fight.

## Build

In this sandbox the Gradle daemon can't use loopback TCP, so the
builds use the manual approach (`./build_all.sh` builds all 16
versions; `./build_121.sh <ver> <yarn> <api> [loader]` for one 1.21.x
version; `./build_26.sh <ver> <api> [loader]` for one 26.x version).
Each build runs the unit tests, compiles against the named client jar
+ Fabric API, packages the jar, and (1.21.x only) remaps it
Yarn-named → intermediary (the names a real client runs with).
Full output is in `build/<version>-final.log`.

On a normal machine, Gradle + Fabric Loom (`build.gradle`,
`gradle.properties`) does the same.

## Tests

`src/test/java/com/rudra/pvpkit/DockTest.java` — plain-Java unit tests
for the kit spec data (every item, every enchantment level, potion
counts, the elytra), the 10-second cooldown logic, Dock's fight
decisions (bow range, mace smash, pearl, heal, totem, strafe, sprint),
and the v2 features (max 5 bots per spawn, colosseum arena, shop
name). Run by every build script; they need no game.

## Tested in-game / notes

- **Tested in-game by the author (Rudra) — fully working.**
  `/dock spawn` works, Dock fights like a pro, and the kit,
  arena and shop work. The code also compiles and the unit tests
  pass (134/134 per version; 137/137 for 26.3).
- **Dock's skin:** he wears the spawner's skin (copied from their
  profile). If the spawner has no skin (default Steve), Dock is
  Steve. The user's skin PNG is not embedded in the mod — a
  server-side mod cannot serve an arbitrary PNG as a skin.
- **Dock in the tab list / join messages:** because Dock is a real
  fake player registered through the player list, he appears in the
  tab list and a join message may show when he spawns. That is a
  side effect of the fake-player approach, not a bug.
- **Modrinth / GitHub:** the v1 listings (Modrinth `pvp-kit-rudra`,
  GitHub `konrudra/PvP-kit`) are the old 1.21.1-only v1. The v2
  source and JARs here replace them only after the owner uploads
  them — nothing in this repo deletes or replaces those listings by
  itself.

## Source

- GitHub: https://github.com/konrudra/PvP-kit
- Modrinth: https://modrinth.com/mod/pvp-kit-rudra
