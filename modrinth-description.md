# Modrinth project description for PvP BOT (pvp-kit-rudra) — v2.0.1

Paste this into the Modrinth project description/bio when updating the
project. Source code: https://github.com/konrudra/PvP-kit

---

# PvP BOT — PvP kit + Dock, the pro fighting bot

**PvP BOT** by Rudra — the full enchanted netherite PvP kit and Dock,
a real fake-player fighting bot who fights like a pro. One JAR per
Minecraft version — **16 versions: 1.21.1–1.21.11 and 26.1–26.3** —
pick the file that matches your game version.

## v2.0.1 — fixed

- **`/dock spawn` works now.** In v2.0.0 Dock never appeared: the
  fake connection had no Netty channel, so vanilla's join code threw
  a `NullPointerException` and the spawn aborted. Fixed — Dock
  spawns, stays visible, and fights.
- **The player is never automatic.** A hard guard in the bot's tick
  means the AI can only ever act on Dock himself — never on the real
  player. No auto pearl, no auto wind charge, no auto eat, no AI
  driving your character at all. **100% of the automation is Dock's;
  0% is yours.** Every item Dock uses is logged, so the game log
  proves who used what.
- Also: Dock teleports properly to his spawn spot, keepalive
  answering was added for 26.x (no more timeout disconnect), and
  Dock jumps walls in his way instead of pushing into them.
- **All 16 versions** (1.21.1–1.21.11, 26.1, 26.1.1, 26.1.2, 26.2,
  26.3) with the fixes ported in — each JAR declares exactly its
  own game version and Fabric API, so Fabric never refuses to load
  it for a version mismatch.
- **Arena resized to ~110×90** (from the reference photos): a much
  bigger colosseum — 56×46 fighting floor, 5 tiers of red seating,
  12 torch pillars, green gate banner, trading hall, protection
  covering the whole arena.
- **Commands are failure-proof now:** if a command ever fails, the
  player gets a clear message in chat saying what failed and why
  (instead of a generic "unexpected error"), and the reason is
  logged.

## Commands

- `/pvpkit` (also `/dockkit`) — full enchanted netherite PvP kit,
  armour auto-equipped (10s cooldown)
- `/pvpkit save` — save your current inventory/armour as your custom
  kit (enchantments kept, survives relog)
- `/pvpkit custom` — load your saved custom kit (10s cooldown)
- `/pvpkit default` — back to the standard netherite kit
- `/dock spawn` — spawn 1 Dock bot
- `/dock spawn 3` / `/dock spawn 4` — spawn 3 or 4 Dock bots at once
  (1–5, max 5)
- `/dock remove` — remove all living Dock bots
- `/dock arena` — build the big Roman colosseum arena (110x90,
  protected, with a trading hall)
- `/dock arena remove` — clear the last arena built
- `/dock shop` — summon the shopkeepers: item shop + Diamond Dock
  (unlimited diamonds — 1 dirt = 64 diamonds, never runs out)
- `/dock help` — list all commands in-game

Full command list and source code: https://github.com/konrudra/PvP-kit

## The kit

Netherite sword (Sharpness V, Fire Aspect II), axe, mace (Density V,
Wind Burst I), bow (Power V, Infinity, Flame), shield, elytra (player
only), full netherite armour (Protection IV), 64 ender pearls, 64
golden apples, 1 enchanted golden apple, 4 totems, 64 wind charges,
64 steak, 64 arrows, 64 cobblestone, 1 water bucket, 9× Strength II,
8× Speed II, 3× Instant Health II splash potions.

## Dock — the fighting bot

Dock is a real fake player (not a mob) with a skin — he wears the
skin of the player who spawned him. He spawns fully equipped:
armour worn, sword/mace/bow/axe in hand, shield in offhand (totem
swaps in below 10% HP), pearls, apples, wind charges and potions in
his inventory. He strafes, sprints, shoots his bow at range, ender
pearls to close distance, heals with golden apples when low, blocks
with his shield, and mace-smashes from a wind-charge jump — then
lands and keeps fighting on the ground. **He never flies.** 80 HP,
hits hard, drops his kit on death.

## Arena & shop

`/dock arena` builds a big Roman colosseum: 110x90 oval dirt/stone
floor (56x46 fighting floor), 6-high stone-brick walls with an
oak-plank rim and 12 torch pillars, 5 tiers of red seating, an
entrance gate with a green banner, centre/player/Dock/shop markers,
and a small trading hall at the shop spot. Arena protection: nothing
inside can be broken — no mining, no TNT, no creeper damage; only
`/dock arena remove` clears it. `/dock shop`
summons both shopkeepers in the hall: the item shopkeeper sells
every PvP item for diamonds (weapons incl. Loyalty and Channeling
tridents, armour, totems, pearls, potions, rockets, buckets, blocks,
food — always stocked), and Diamond Dock gives unlimited diamonds
(1 dirt = 64 diamonds, trade never runs out or locks).

## Versions

One JAR per version — **pick the file that matches your game
version** (a JAR only works on the version in its filename):

| Minecraft | Java | Fabric Loader | Fabric API | PvP BOT jar |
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

1.21.x needs Java 21, 26.x needs Java 25. Requires Fabric API.
Server-side mod — install on the server or in singleplayer, clients
don't need it. Java Edition only (no Bedrock/PE). Works the same for
cracked and premium players.

## Honest notes

v2.0.1 fixes the v2.0.0 spawn failure and adds the hard guard that
keeps all automation on Dock. **Tested in-game by the author —
fully working.** Dock appears in the tab list (fake-player side
effect). His skin is copied from the spawner; a server-side mod
cannot serve an arbitrary skin PNG.
