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

