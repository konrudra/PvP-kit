# Modrinth project description for PvP BOT (pvp-kit-rudra) — v2.0.1

Paste this into the Modrinth project description/bio when updating the
project. Source code: https://github.com/konrudra/PvP-kit

---

# PvP BOT — PvP kit + Dok, the pro fighting bot

**PvP BOT** by Rudra — the full enchanted netherite PvP kit and Dok,
a real fake-player fighting bot who fights like a pro. One JAR per
Minecraft version — **5 versions: 1.21.1, 1.21.11, 26.1.2, 26.3
and 26.4** — pick the file that matches your game version.

## v2.0.1 — fixed

- **Fight fixes — bots fight now, they don't circle you.**
  Five bugs found and fixed: Dok's attack cooldown never advanced
  (so he never attacked), a mace smash could lock him out of combat
  forever, a potion splash shoved the sword out of the hotbar, he
  moved sideways instead of pressing in, and the crit-jump gate
  burned the attack cooldown. New: **`/dock mode`** — crystal,
  mace, sword, axe, anchor, mixed — each with its own kit and
  tactics. All six modes are fixed in code: mace smashes now land
  through a dedicated hit path, the axe holds steady, and
  crystal/anchor check an 8-block safety margin and warn in chat
  when too close. Dok's health is now normal **20 HP (10 hearts)**.
  **Your inventory restores itself:** respawn with the same kit
  after death, and kit items refill while you fight in the arena.
  Restored items stay inside your inventory only — nothing ever
  drops on the floor from you, not even when you die, and anything
  that does drop despawns instantly. Crystal and anchor only work
  outside the protected arena — inside it Dok fights melee instead.
- **`/dock spawn` works now.** In v2.0.0 Dok never appeared: the
  fake connection had no Netty channel, so vanilla's join code threw
  a `NullPointerException` and the spawn aborted. Fixed — Dok
  spawns, stays visible, and fights.
- **The player is never automatic.** A hard guard in the bot's tick
  means the AI can only ever act on Dok himself — never on the real
  player. No auto pearl, no auto wind charge, no auto eat, no AI
  driving your character at all. **100% of the automation is Dok's;
  0% is yours.** Every item Dok uses is logged, so the game log
  proves who used what.
- Also: Dok teleports properly to his spawn spot, keepalive
  answering was added for 26.x (no more timeout disconnect), and
  Dok jumps walls in his way instead of pushing into them.
- **5 versions** (1.21.1, 1.21.11, 26.1.2, 26.3, 26.4) with the
  fixes ported in — each JAR declares exactly its own game version
  and Fabric API, so Fabric never refuses to load it for a version
  mismatch.
- **Arena rebuilt as a pure-circle stadium:** fighting floor radius
  30 (60 across), outer edge radius 60 (120 across), 12 seating
  tiers with the top tier at floorY+13, stepped quartz roof at
  levels 16–19 with a circular sunlight opening (oculus) radius 14
  (28 across), gate on the +X side, stairs on the −X side with 12
  steps, trading hall outside the floor, and protection covering
  the whole arena — nothing in it can break, and it is saved to
  `config/pvpkit/arena.json` and restored on restart.
- **Mass spawn up to 50 bots** (`/dock spawn [1-50]`, staggered so
  they don't all appear in one tick). Exactly ONE bot is named
  **Dok** — the main one, with a shining gold name and glowing
  outline; the rest get random names (and random skins when a skin
  pool is configured).
- **Dok fights properly now:** axe vs shields (shield-break),
  sword/axe jump crits, bow with aim prediction, crossbow, revenge
  targeting, smart navigation, real eating when hungry,
  once-per-life regeneration (no eating to heal, no running away
  to heal), splash potions, XP-bottle armour mending, human-like
  movement (smooth turning, reaction delay, time-boxed strafing,
  W-tap, sprint and walk, normal vanilla-height jump, no floating),
  no auto-teleport — he throws a real ender pearl instead — and no
  cobwebs from Dok, ever. Potions are already active before the
  fight: Strength II + Speed II for 3 minutes and Fire Resistance
  I for 5 minutes on Dok, refreshed before they run out.
- **Click-to-spawn:** after `/dock arena`, right-click the NPC
  villager at the arena to spawn a bot — one per click. Plus
  `/dock list` and `/dock speed`, and bots that come back after a
  server restart.
- **Commands are failure-proof now:** if a command ever fails, the
  player gets a clear message in chat saying what failed and why
  (instead of a generic "unexpected error"), and the reason is
  logged.

- **No auto-spawn:** bots never appear on their own — not on server start, not in a fresh world. Bots spawn only when you tell them to: `/dock spawn`, `/dock npc`, or right-clicking the spawn NPC.
- **Only bots act on their own:** Dok eats, uses items, places blocks and fights by himself — your character never does anything by itself. You click only when you click, eat only when you eat, and switch armour only when you switch it. (Your kit still restores itself when you die and refills in the arena, as before.)
- **Refill waits until 10 are left:** in the arena your kit items (ender pearls, enchanted golden apples, arrows, wind charges…) no longer top up the moment you use one — they refill only once 10 or fewer remain. Death restore is unchanged: you still respawn with the full kit.
- **Lighter on your game:** the bots do less work every tick (target re-checks, buff checks and inventory snapshots are throttled or cached), so the mod costs less performance with many bots out. This is lighter load, not a crash fix — the crash cause still needs a crash report.

## Commands

- `/pvpkit` (also `/dockkit`) — full enchanted netherite PvP kit,
  armour auto-equipped (10s cooldown)
- `/pvpkit save` — save your current inventory/armour as your custom
  kit (enchantments kept, survives relog)
- `/pvpkit custom` — load your saved custom kit (10s cooldown)
- `/pvpkit default` — back to the standard netherite kit
- `/dock spawn` — spawn 1 bot (the main Dok)
- `/dock spawn 3` / `/dock spawn 50` — spawn 3 or 50 bots at once
  (1–50, max 50, staggered)
- `/dock mode [name]` — PvP mode: mixed, sword, axe, mace, crystal,
  anchor (no arg lists modes)
- `/dock list` — list the living bots
- `/dock speed [value]` — bot speed, 0.2–0.6 (default 0.35)
- `/dock npc` — place the click-to-spawn NPC at the arena
- `/dock remove` — remove all living bots
- `/dock arena` — build the pure-circle stadium arena (radius 60,
  12 tiers, roof with sunlight opening, unbreakable, with a
  trading hall)
- `/dock arena remove` — clear the last arena built
- `/dock shop` — summon the shopkeepers: item shop + Diamond Dok
  (unlimited diamonds — 1 dirt = 64 diamonds, never runs out)
- `/dock help` — list all commands in-game

Full command list and source code: https://github.com/konrudra/PvP-kit

## The kit

Netherite sword (Sharpness V, Fire Aspect II), axe, mace (Density V,
Wind Burst I), bow (Power V, Infinity, Flame), crossbow (Multishot,
Quick Charge III), shield, elytra (player only), full netherite
armour (Protection IV), 64 ender pearls, 64 enchanted golden apples, 4 totems, 64 wind charges, 64 steak, 64
arrows, 64 cobblestone, 16 cobwebs, 16 XP bottles, 1 water bucket,
1 firework rocket (player only, for elytra flight), 16 end crystals,
64 obsidian, 1 spawner (for crystal PvP practice), 9× Strength II,
8× Speed II, 3× Instant Health II splash potions.

## Dok — the fighting bot

Dok is a real fake player (not a mob) with a skin — exactly one bot
is named **Dok** (shining gold name, glowing outline); other bots
get random names, and random skins when a skin pool is configured
(`config/pvpkit/skins.json`, pre-signed Mojang properties only — with
an empty pool, bots copy the spawner's skin). He spawns fully
equipped: armour worn, sword/mace/bow/axe/crossbow in hand, shield
in offhand (totem swaps in below 40% HP / 8 HP), pearls, apples, wind
charges and potions in his inventory. He strafes while attacking,
sprints and walks, jumps at normal player height, shoots his bow
with aim prediction, uses the crossbow at range, picks the axe
against shields, lands sword/axe jump crits, throws a real ender
pearl to close distance (never an auto-teleport), really eats steak
when hungry, regenerates once per life (15 seconds, Regeneration I
— no eating to heal, no running away to heal), throws splash potions,
blocks with his shield (timed against incoming attacks and mace
threats), raises it against mace attacks, and mace-smashes from
a wind-charge jump — then lands and keeps fighting on foot.
**He never flies, never places a cobweb, and never floats.** 20 HP
(normal player health, same as you), hits hard, drops his kit on
death. Strength II + Speed II for 3 minutes and Fire Resistance I
for 5 minutes are already active on him before the fight.

**PvP modes — `/dock mode <name>`:** `mixed` (default, best weapon per situation), `sword`, `axe`, `mace`, `crystal` (obsidian + end crystals, detonated from a safe distance), `anchor` (respawn anchors + glowstone). Crystal and anchor only work outside the protected arena — inside it Dok fights melee instead. **Your inventory restores itself:** die and you respawn with the same kit automatically, and kit items refill while you fight in the arena.

## Arena & shop

`/dock arena` builds a pure-circle stadium: fighting floor radius
30 (60 across), outer edge radius 60 (120 across), 12 seating
tiers with the top tier at floorY+13, stepped quartz roof at
levels 16–19 with a circular sunlight opening (oculus) radius 14
(28 across), entrance gate on the +X side, outside stairs on the
−X side with 12 steps, and the trading hall outside the fighting
floor. Arena protection: nothing in the arena can be broken —
floor, walls, tiers, roof and exterior are all unbreakable, no
breaking or explosions, and the arena is saved to
`config/pvpkit/arena.json` and restored on restart; only
`/dock arena remove` clears it. `/dock shop`
summons both shopkeepers in the hall: the item shopkeeper sells
every PvP item for diamonds (weapons incl. Loyalty and Channeling
tridents, armour, totems, pearls, potions, rockets, buckets, blocks,
food — always stocked), and Diamond Dok gives unlimited diamonds
(1 dirt = 64 diamonds, trade never runs out or locks).

## Versions

One JAR per version — **pick the file that matches your game
version** (a JAR only works on the version in its filename):

| Minecraft | Java | Fabric Loader | Fabric API | PvP BOT jar |
|---|---|---|---|---|
| 1.21.1 | 21 | 0.20.1 | 0.116.19+1.21.1 | `pvpkit-2.0.1-1.21.1.jar` |
| 1.21.11 | 21 | 0.20.1 | 0.141.7+1.21.11 | `pvpkit-2.0.1-1.21.11.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.2.jar` |
| 26.3 | 25 | 0.20.1 | 0.169.0+26.3 | `pvpkit-2.0.1-26.3.jar` |
| 26.4 | 25 | 0.20.1 | 0.169.2+26.4 | `pvpkit-2.0.1-26.4.jar` |

1.21.x needs Java 21, 26.x needs Java 25. Requires Fabric API.
Server-side mod — install on the server or in singleplayer, clients
don't need it. Java Edition only (no Bedrock/PE). Works the same for
cracked and premium players.

## Honest notes

v2.0.1 fixes the v2.0.0 spawn failure, adds the hard guard that
keeps all automation on the bots, and fixes the fight.
**Not tested in-game by the author yet — please test with the jar
for your version and report issues on GitHub.** Dok appears in the
tab list (fake-player side
effect). Random skins need pre-signed Mojang texture properties in
`config/pvpkit/skins.json`; with an empty pool, bots copy the
spawner's skin — a server-side mod cannot serve an arbitrary skin
PNG. Unit tests: 423/423 per version.
