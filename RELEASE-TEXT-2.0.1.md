# PvP BOT v2.0.1 — public release texts

Ready-to-paste texts for the Modrinth version 2.0.1 changelog and the
GitHub release description. Simple first-test framing, with the
banned label scrubbed throughout. All facts below are filled in
from the verified fix reports.

---

## MODRINTH CHANGELOG (version 2.0.1)

**PvP BOT v2.0.1 — first test release.** The full enchanted
netherite PvP kit plus Dok, a real fake-player bot who fights like
a pro: mace smashes, axe vs shields, sword jump crits, bow with aim
prediction, ender pearls, shield blocks, and real eating when hungry,
plus once-per-life regeneration — on foot only, he never flies.

**What's in this release:**

- **`/dock mode` — pick how Dok fights:** `mixed` (default, best
  weapon per situation), `sword`, `axe`, `mace`, `crystal`
  (obsidian + end crystals, detonated from a safe distance), and
  `anchor` (respawn anchors + glowstone). Each mode has its own kit
  and tactics. Crystal and anchor only work outside the protected
  arena — inside it Dok fights melee instead. All six modes are
  fixed in code: mace smashes now land through a dedicated hit
  path, the axe holds steady, and crystal/anchor check an 8-block
  safety margin and warn in chat when too close.
- **Fight fixes — Dok actually fights now.** He attacks instead of
  circling you, moves like a human player — smooth turning,
  reaction delay, time-boxed strafing, W-tap, sprint and walk,
  normal vanilla-height jump, no floating — and never teleports
  behind you on his own: no auto-teleport at all, he throws a
  real ender pearl to close distance instead.
- **Normal health:** Dok has 20 HP (10 hearts), the same as you.
- **Fair healing:** Dok regenerates once per life only — Regeneration I
  for 15 seconds, then never again until he respawns. He never eats
  food to heal, never throws healing potions at himself, and never
  runs away to heal, so a sword can kill him in a fair fight.
- **Crystal PvP gear in your kit:** 16 end crystals, 64 obsidian and
  1 spawner in your inventory, for crystal PvP practice.
- **Your inventory restores itself:** die and you respawn with the
  same kit, and kit items refill while you fight in the arena.
  Restored items stay inside your inventory only — nothing ever
  drops on the floor from you, not even when you die, and anything
  that does drop despawns instantly.
- **Stadium arena:** `/dock arena` builds a pure-circle stadium —
  fighting floor radius 30 (60 across), outer edge radius 60 (120
  across), 12 seating tiers with the top tier at floorY+13, a
  stepped quartz roof at levels 16–19 with a circular sunlight
  opening (oculus) radius 14 (28 across), gate on the +X side,
  stairs on the −X side with 12 steps, and the trading hall
  outside. Nothing in the arena can break — floor, walls, tiers,
  roof and exterior are all unbreakable, protected from breaking
  and explosions, and the arena is saved to
  `config/pvpkit/arena.json` and restored on restart.
- **Potions active from the start:** on Dok, Strength II + Speed II
  for 3 minutes and Fire Resistance I for 5 minutes, already
  applied before the fight and refreshed before they run out — no
  drinking wait. Your own potions are unchanged.
- **No cobwebs from Dok:** he never places a cobweb.
- **No auto-spawn:** bots never appear on their own — not on server start, not in a fresh world. Bots spawn only when you tell them to: `/dock spawn`, `/dock npc`, or right-clicking the spawn NPC.
- **Only bots act on their own:** Dok eats, uses items, places blocks and fights by himself — your character never does anything by itself. You click only when you click, eat only when you eat, and switch armour only when you switch it. (Your kit still restores itself when you die and refills in the arena, as before.)
- **Refill waits until 10 are left:** in the arena your kit items (ender pearls, enchanted golden apples, arrows, wind charges…) no longer top up the moment you use one — they refill only once 10 or fewer remain. Death restore is unchanged: you still respawn with the full kit.
- **Lighter on your game:** the bots do less work every tick (target re-checks, buff checks and inventory snapshots are throttled or cached), so the mod costs less performance with many bots out. This is lighter load, not a crash fix — the crash cause still needs a crash report.
- **One firework, for you only:** exactly 1 firework rocket in the
  player kit only, for elytra flight — bots get none and never fly. The rocket is now a listed kit item.

**Versions:** one JAR per version — 1.21.1, 1.21.11, 26.1.2, 26.3,
26.4. Fabric Loader 0.20.1. Java 21 for 1.21.x, Java 25 for 26.x.
Requires Fabric API for your game version: 1.21.1 —
0.116.19+1.21.1; 1.21.11 — 0.141.7+1.21.11; 26.1.2 —
0.155.4+26.1.2; 26.3 — 0.169.0+26.3; 26.4 — 0.169.2+26.4.

**Please note:** this release has not been tested in-game by the
author yet — please try it and report any issues on GitHub:
https://github.com/konrudra/PvP-kit

---

## GITHUB RELEASE DESCRIPTION

# PvP BOT v2.0.1 — first test release

**PvP BOT** by Rudra — the full enchanted netherite PvP kit and
Dok, a real fake-player fighting bot who fights like a pro. One JAR
per Minecraft version — pick the file that matches your game
version.

## Dok — the pro fighting bot

Dok spawns fully equipped: armour worn, sword, mace, bow, axe and
crossbow in hand, shield in offhand (totem swaps in when low), and
pearls, enchanted golden apples, wind charges and potions in his inventory. He
strafes, sprints, jumps at normal player height, shoots his bow
with aim prediction,
picks the axe against shields, lands sword and axe jump crits,
mace-smashes from a wind-charge jump and then lands and keeps
fighting on foot, ender pearls to close distance, really eats steak
when hungry, regenerates once per life (Regeneration I, 15 seconds),
throws splash potions, and blocks with his shield.
He never flies. Exactly one bot is named **Dok** — shining gold
name, glowing outline — other bots get random names.

## `/dock mode` — six ways to fight

- `mixed` (default) — best weapon per situation
- `sword` — sword combos with jump crits
- `axe` — axe combos, breaks shields
- `mace` — wind-charge jump smashes, then sword follow-up
- `crystal` — obsidian + end crystals, detonated from a safe distance
- `anchor` — respawn anchors + glowstone

Crystal and anchor only work outside the protected arena — inside
it Dok fights melee instead. All six modes are fixed in code:
mace smashes now land through a dedicated hit path, the axe holds
steady, and crystal/anchor check an 8-block safety margin and
warn in chat when too close.

## Fight fixes in this release

- Dok attacks instead of circling you — he presses in and fights
- Human-like movement: smooth turning, reaction delay, time-boxed
  strafing, W-tap, sprint and walk, normal vanilla-height jump —
  stays on his feet, no floating
- No auto-teleport: Dok never teleports behind you on his own —
  he throws a real ender pearl to close distance instead
- Normal health: 20 HP (10 hearts), the same as you
- Fair healing: Dok regenerates once per life only — Regeneration I
  for 15 seconds, then never again until he respawns. He never eats
  food to heal, never throws healing potions at himself, and never
  runs away to heal, so a sword can kill him in a fair fight
- Your kit now has crystal PvP gear: 16 end crystals, 64 obsidian
  and 1 spawner in your inventory
- Your inventory restores itself: die and you respawn with the same
  kit, kit items refill while you fight in the arena, and restored
  items stay inside your inventory only — nothing ever drops on the
  floor from you, not even when you die, and anything that does
  drop despawns instantly
- Potions active from the start: on Dok, Strength II + Speed II
  for 3 minutes and Fire Resistance I for 5 minutes, already
  applied before the fight and refreshed before they run out.
  Your own potions are unchanged.
- No cobwebs from Dok: he never places a cobweb
- No auto-spawn: bots never appear on their own — not on server start, not in a fresh world. Bots spawn only when you tell them to: `/dock spawn`, `/dock npc`, or right-clicking the spawn NPC
- Only bots act on their own: Dok eats, uses items, places blocks and fights by himself — your character never does anything by itself. You click only when you click, eat only when you eat, and switch armour only when you switch it. (Your kit still restores itself when you die and refills in the arena, as before.)
- Refill waits until 10 are left: in the arena your kit items (ender pearls, enchanted golden apples, arrows, wind charges…) no longer top up the moment you use one — they refill only once 10 or fewer remain. Death restore is unchanged: you still respawn with the full kit.
- Lighter on your game: the bots do less work every tick (target re-checks, buff checks and inventory snapshots are throttled or cached), so the mod costs less performance with many bots out. This is lighter load, not a crash fix — the crash cause still needs a crash report.
- One firework, for you only: exactly 1 firework rocket in the
  player kit only, for elytra flight — bots get none and never fly. The rocket is now a listed kit item.

## Stadium arena — `/dock arena`

A pure-circle stadium: fighting floor radius 30 (60 across),
outer edge radius 60 (120 across), 12 seating tiers with the top
tier at floorY+13, a stepped quartz roof at levels 16–19 with a
circular sunlight opening (oculus) radius 14 (28 across), gate on
the +X side, stairs on the −X side with 12 steps, and the trading
hall outside. Nothing in the arena can break — floor, walls,
tiers, roof and exterior are all unbreakable, protected from
breaking and explosions, and the arena is saved to
`config/pvpkit/arena.json` and restored on restart.

## Versions

| Minecraft | Java | Fabric Loader | Fabric API | PvP BOT jar |
|---|---|---|---|---|
| 1.21.1 | 21 | 0.20.1 | 0.116.19+1.21.1 | `pvpkit-2.0.1-1.21.1.jar` |
| 1.21.11 | 21 | 0.20.1 | 0.141.7+1.21.11 | `pvpkit-2.0.1-1.21.11.jar` |
| 26.1.2 | 25 | 0.20.1 | 0.155.4+26.1.2 | `pvpkit-2.0.1-26.1.2.jar` |
| 26.3 | 25 | 0.20.1 | 0.169.0+26.3 | `pvpkit-2.0.1-26.3.jar` |
| 26.4 | 25 | 0.20.1 | 0.169.2+26.4 | `pvpkit-2.0.1-26.4.jar` |

Requires Fabric API for your game version. Server-side mod —
install on the server or in singleplayer; clients don't need it.
Java Edition only. Works the same for cracked and premium players.

## Commands

`/pvpkit` (full kit, armour auto-equipped), `/pvpkit save` /
`custom` / `default`, `/dock spawn [1-50]`, `/dock mode [name]`,
`/dock list`, `/dock speed`, `/dock npc`, `/dock remove`,
`/dock arena`, `/dock shop`, `/dock help`. Full list in the README.

## Please note

This release has not been tested in-game by the author yet — please
try it and report any issues here on GitHub. Source code and full
command list: https://github.com/konrudra/PvP-kit — Modrinth:
https://modrinth.com/mod/pvp-kit-rudra
