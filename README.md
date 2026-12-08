# PvP BOT

![PvP BOT](logo.png)

A Minecraft **Fabric** mod by Rudra — built for **16 Minecraft
versions, 1.21.1–1.21.11 and 26.1–26.3** (one JAR per version). The mod is called **PvP BOT**
(mod id `pvpkit`,
kept unchanged so existing commands still work) and the AI fighting
bot inside it is named **Dok** (D O K). This is v2 — it replaces the
old 1.21.1-only PvP kit v1.

## v2.0.1 — what changed

**Fixed — `/dock spawn` did nothing (v2.0.0 bug).** Dok never
appeared because the fake connection had no Netty channel, and
vanilla's join code (`PlayerManager.onPlayerConnect` on 1.21.x,
`PlayerList.placeNewPlayer` on 26.x) ends with a
`channel.writeAndFlush(...)` — null channel, `NullPointerException`,
join aborted before Dok was added to the player list. Fixed in
`FakeConnection` (own code, no mixin): the inbound-protocol switch
is now done without touching the channel. Herobot solves the same
problem by giving its fake connection a real `EmbeddedChannel`.

**Fixed — the real player must never act automatically.** The AI
now has a hard guard in `DockBot.onServerTick`: it only ever ticks
the exact bot object created in `spawn()` (no player lookup by UUID
at all), identified by his stored UUID in the bot list plus the
network handler registered at spawn pointing back at him — never
by name alone (only the main Dok bot is additionally name-checked).
Any failure drops the entry and logs a warning — the entity is
never acted on. **100% of the automation
belongs to the bots (pearl, wind charge, eat, shield, strafe); 0% to
the player.** Every item a bot consumes is also logged
(`[Dok] Dok used minecraft:ender_pearl`, …), so the game log
proves who used what. An audit of the whole mod found no other
code path that can make the player use an item: `/pvpkit`,
`/pvpkit save/custom/default`, `/dock shop` and the arena code only
hand out or place things — they never trigger item use.

**Also in v2.0.1:** Dok now teleports to his spawn spot (proper
teleport, like Herobot) instead of just moving his position, so
other players see him where he is; keepalive answering was added
for 26.x (1.21.x already had it), so Dok no longer risks a
`disconnect.timeout` after ~15–30 seconds; and Dok jumps walls in
his way instead of pushing into them (simple pathing help, own
code, inspired by PVP Bot's BotNavigation). Not adopted from the
references: factions, crystal PvP, anchor PvP, elytra flight,
action packs — out of scope for a pro-fighter bot.

**Tested in-game by the author — fully working.** `/dock spawn`
works, Dok fights, kit/arena/shop work.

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

**Arena rebuilt to ~110×90** (from the reference photos the author
sent): the colosseum now has a solid sand floor, 8 tiers of
alternating red/white seating, a quartz-column facade with glowing
windows, a red-wool roof rim, torches, outside stairs and a green
gate — and the trading hall moved outside the fighting floor so the
floor is fully clear; arena protection covers the whole enlarged
bounds, stairs and hall included.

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
| `/dock spawn` | Spawn 1 bot — the main **Dok** (shining gold name) |
| `/dock spawn 3` / `/dock spawn 50` | Spawn 3 or 50 bots at once (1–50, max 50, staggered) — first is Dok, the rest get random names |
| `/dock mode [name]` | PvP mode: `mixed` (default), `sword`, `axe`, `mace`, `crystal`, `anchor` — no arg lists the modes |
| `/dock list` | List the living bots |
| `/dock speed [value]` | Bot speed, 0.2–0.6 (default 0.35) |
| `/dock npc` | Place the click-to-spawn NPC at the arena (right-click him to spawn a bot) |
| `/dock remove` | Remove **all** living bots |
| `/dock arena` | Build the big Roman colosseum arena (110×90, protected) with a trading hall |
| `/dock arena remove` | Clear the last arena built in this session |
| `/dock shop` | Summon the shopkeepers — item shop + Diamond Dok (unlimited diamonds) |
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
- **Crossbow:** Multishot, Quick Charge III, Unbreaking III, Mending
- **Shield:** Unbreaking III, Mending
- **Elytra:** Unbreaking III, Mending — **for the player only**
  (see the Dok section: Dok never flies and never gets one)
- **Armour:** full netherite — Protection IV, Unbreaking III, Mending on
  all pieces, Respiration III on the helmet, Thorns III on the
  chestplate, Feather Falling IV on the boots
- **Consumables:** 64 ender pearls, 64 golden apples, 1 enchanted golden
  apple, 4 totems of undying, 64 wind charges, 64 steak, 64 arrows,
  64 cobblestone, 16 cobwebs, 16 XP bottles, 1 water bucket
- **Splash potions:** 9× Strength II, 8× Speed II, 3× Instant Health II

## 2. Dok — the fighting bot

Dok is a **real fake player**, not a mob: he is a `ServerPlayerEntity`
with a `GameProfile`, registered through a fake connection (the same
trick the Carpet mod uses), so he renders as a player with a skin, not
a husk. Exactly ONE bot is named **Dok** — the main one, with a
shining gold name and glowing outline. Other mass-spawned bots get
random names from the mod's own name pool. Skins are random too when
a skin pool is configured (`config/pvpkit/skins.json` — pre-signed
Mojang texture properties only); with an empty pool, bots copy the
skin of the player who spawned them (a server-side mod cannot serve
an arbitrary PNG as a skin: clients download skins from Mojang's
texture server using the texture URL in the profile, so no skin PNG
is embedded in the mod).

**Dok's loadout — he spawns fully equipped and ready to fight
immediately, no empty hands, no unequipped gear:**

- Netherite armour **worn** (same enchants as the kit)
- Hotbar: sword slot 1, mace slot 2, bow slot 3, axe slot 4,
  crossbow slot 5 — he switches between them as he fights
- **Shield in offhand** by default; a **totem swaps into the offhand**
  when his HP drops below 10%
- Inventory stocked and actually used by his AI: ender pearls, golden
  apples, wind charges, splash potions, arrows, steak, totems,
  cobwebs, XP bottles

**How he fights (pro-player behaviour):**

- **Strafes** around you, flipping direction every ~30 ticks, and
  **sprints** to close gaps; **bunny-hops** while sprinting and
  **wanders** when he has no target
- **Bow at range** (over ~14 blocks): draws the bow, aims with
  target prediction, and shoots; **crossbow** at range when charged;
  swaps to melee inside ~10 blocks
- **Axe vs shields:** he picks the axe against a blocking target and
  can break shields; **sword/axe jump crits** from a falling hit
- **Mace smash:** when close and the smash is ready, he uses a wind
  charge to jump, then smashes down with the mace on the way down —
  then **lands and keeps fighting on the ground**; he raises his
  shield when he sees you winding up a mace
- **Ender pearl** to close the distance when far away (over ~18 blocks)
- **Really eats a golden apple** (with retreat) when his HP drops
  below 30%, **really eats steak** when hungry, and **throws splash
  potions** (strength, speed, healing) and **XP bottles** to mend his
  armour — no faked instant heals
- **Cobwebs** to slow a fleeing target, and he breaks out when stuck
  in one
- **Targeting with revenge:** he remembers who hit him last and
  retargets when his target dies or gets out of range
- **Shield block** between swings; **critical hits** on the way down
  from a jump
- **No flying, ever.** Dok does not use an elytra, does not hover, and
  does not fly away to escape. His mace use is a ground-based
  wind-charge jump + smash, exactly the way a normal player does it.
  The elytra in the kit is for the player only.

**Stats:** 20 HP (10 hearts — normal player health, same as you),
movement speed 0.35, attack damage 10. He drops his equipped kit
when killed (100% drop chance).

**PvP modes — `/dock mode <name>`:** pick how Dok fights. `mixed`
(default) scores every weapon and picks the best one per situation.
`sword` fights sword combos with W-tap and jump crits (bow only to
pressure a far target). `axe` fights axe combos and breaks shields.
`mace` smashes from a wind-charge jump, then follows up with the
sword. `crystal` places obsidian + end crystals and detonates them
from a safe distance (retreats before the blast, re-places, repeats).
`anchor` places and charges respawn anchors with glowstone, then
detonates after retreating. Crystal and anchor only work **outside**
the protected arena — a blast would crater the arena floor, so
inside the arena Dok fights melee instead and tells you why.

**Your inventory restores itself:** die and you respawn with the
same kit automatically — no need to re-run `/pvpkit`. And while
you fight in/near the arena, consumed kit items (pearls, apples,
potions, totems…) refill automatically, so practice never stops.
Outside the arena your own inventory is never touched.

**Multi-spawn:** `/dock spawn 3` or `/dock spawn 50` spawns that many
bots at once (max 50 per command, staggered 2 per tick so they don't
all appear at once, spread in a ring so they don't cram). The first
bot spawned is always the main **Dok**; the rest get random names.
Repeated `/dock spawn` calls stack — each call adds bots instead of
replacing the existing ones, up to 50 living bots. `/dock remove`
removes every living bot. Bots come back after a server restart
(saved in `config/pvpkit/bots.json`).

**Click-to-spawn:** after `/dock arena`, an NPC villager ("Click to
spawn Dok") stands at the arena — right-click him to spawn a bot,
one per click (Dok first if none is alive, then random-named bots).
`/dock npc` places him again. No arena built yet → nothing to click.

## 3. Arena — `/dock arena`

Builds a **big Roman colosseum** (king-practice arena) centred on
you — not a plain square:

- **Wide oval floor, 110×90 blocks total** (fighting floor 56×46,
  half-length 28, half-width 23), solid **sand** floor, flat
  and even
- **Stone-brick walls, 6 blocks high**, with a red-wool rim on top
  and 8 quartz pillars with torches — no roof
- **8 tiers of raised spectator seating** in alternating red/white
  wool on solid stone-brick steps around the outside of the wall,
  with orange-wool walkway rings
- **Two-storey quartz facade** outside the seating: quartz columns
  with arch openings and glowing windows, capped by a 3-wide
  red-wool roof rim with torch poles
- **Entrance gate** on the +X side, quartz gate posts, 3 blocks wide,
  with a green-wool banner above it and a stone-brick arch frame;
  an outside staircase climbs the −X side
- **Same blocks as the reference images:** sand, stone bricks, red /
  white wool seating, quartz, torches and glowstone — no
  obsidian-only look, no cobblestone
- **Floor markers:** gold block = centre, emerald block = player
  spawn side, redstone block = Dok spawn side (opposite), diamond
  block = shop spot
- **Trading hall outside the arena:** a small stone-brick shop (7×5,
  oak posts, plank roof, red-wool trim and carpet, torches) just
  beyond the +X gate, housing both shopkeeper villagers — the
  fighting floor stays fully clear
- **Arena protection:** nothing inside the arena can be broken —
  mining, TNT, creepers and explosions are all blocked, stairs and
  hall included. Only `/dock arena remove` can clear it

The floor is placed at your feet level and only the space inside the
arena is cleared, so your existing builds outside the arena are
untouched. `/dock arena remove` clears the last arena built in this
session — it only removes arena blocks (stone bricks, red/white/
orange wool, quartz, sand, oak logs/planks/fence, torches,
glowstone, stone-brick stairs, gold, emerald, redstone,
diamond, red carpet), so it never deletes your own builds. It also
clears the trading hall. If you built more than one arena, only the
last one is tracked.

## 4. Shop — `/dock shop`

Summons **two shopkeeper villagers** inside the arena's trading
hall (or next to you if no arena is built). Both stand still (AI
disabled) and never despawn:

- **Dok Shop** (item shopkeeper) — trades **every useful PvP item**
  for diamonds, always stocked, never locks out:
  - Weapons: enchanted netherite sword, axe, mace, bow, crossbow,
    **trident with Loyalty III** and **trident with Channeling**
  - Armour: full enchanted netherite set, shield, elytra
  - Consumables: ender pearls, golden/enchanted apples, totems,
    wind charges, potions (Strength, Speed, Instant Health),
    arrows, firework rockets, water/lava buckets, obsidian,
    oak planks, golden carrots, steak, cobblestone, netherite ingots
- **Diamond Dok** (unlimited-diamond villager) — **1 dirt → 64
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
| 26.1 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.jar` |
| 26.1.1 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.1.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.2.jar` |
| 26.2 | 25 | 0.20.1 | 0.161.1+26.2 | `pvpkit-2.0.1-26.2.jar` |
| 26.3 | 25 | 0.20.1 | 0.169.0+26.3 | `pvpkit-2.0.1-26.3.jar` |

Full install steps and the 4 common Fabric errors are in
**[FABRIC-SETUP.md](FABRIC-SETUP.md)** — read it before installing.

- **1.21.x builds:** Yarn mappings, Java 21, Fabric Loader 0.20.1,
  Fabric API for that version.
- **26.x builds:** the game is unobfuscated — Mojang names directly,
  Java 25, Fabric Loader 0.20.1, no Yarn, no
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
   above — 0.20.1 for all 16 versions) with the right Java (21 for 1.21.x, 25 for 26.x).
2. Put `pvpkit-2.0.1-<your version>.jar` **and** the matching Fabric
   API into the `mods` folder.
3. Launch (singleplayer or a Fabric server). The log should say:
   `[PvP BOT] loaded — /dockkit, /pvpkit, /dock spawn | /dock remove | /dock help`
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
counts, the elytra), the 10-second cooldown logic, Dok's fight
decisions (weapon choice and scoring, bow prediction, jump crits,
pearl, heal, totem, food, potions, cobweb, XP bottles, targeting and
revenge, navigation, shield-break, realism toggles, speed and
wander), and the v2 features (max 50 bots per spawn, colosseum arena,
shop name). Run by every build script; they need no game.

## Tested in-game / notes

- **Tested in-game by the author (Rudra) — fully working.**
  `/dock spawn` works, Dok fights like a pro, and the kit,
  arena and shop work. The code also compiles and the unit tests
  pass (201/201 per version; 204/204 for 26.3).
- **Dok's skin:** with an empty skin pool he wears the spawner's skin
  (copied from their profile). If the spawner has no skin (default
  Steve), Dok is Steve. Random skins need pre-signed Mojang texture
  properties in `config/pvpkit/skins.json` — see
  `skins.json.example`. The user's skin PNG is not embedded in the
  mod — a server-side mod cannot serve an arbitrary PNG as a skin.
- **Dok in the tab list / join messages:** because Dok is a real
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
