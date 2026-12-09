# PvP BOT v2.0.1 — Rebuild Plan (scoping, 2026-12-08)

**Status gate:** user said "Phirse bana padega ruk jaa" (2026-12-08 21:58 IST) — **do NOT build, do NOT touch Modrinth until he approves this plan.** Version stays **2.0.1 — never v2.0.2.** Standing rules: player 0% automation (hard guard), Dok fully automatic, ground fight only, never flies, `/dock` commands keep working, all 16 versions.

**USER DECISION 2026-12-08 22:19 IST: MASS SPAWN APPROVED** ("Mass bot rhe yrr") — raise `/dock spawn` cap from 5 to 50. Staggered spawning (not all 50 in one tick), spread positions so they don't cram, keep per-tick AI cost in mind. All 50 named "Dok" (UUIDs differ); random skins tell them apart. Update MAX_SPAWN in DockCommands/DockBot, README, modrinth-description.md, FABRIC-SETUP.md (was "max 5", now "up to 50").

**USER CORRECTION 2026-12-08 22:20 IST — PARTIALLY REVERSES the "name is only Dok" rule:** "random name, sirf 1 bot ka naam Dok hona chaiye, aur uska naam shining karna chaiye." Mass-spawned bots get RANDOM names (each a different random name from our OWN name pool — write a simple list ourselves, do NOT copy the reference's BotNameGenerator). Exactly ONE bot is named "Dok" — the main one (first spawned). `/dock spawn 1` → that one is Dok; `/dock spawn 50` → first is Dok, other 49 random-named. Dok's name must SHINE: gold + bold name formatting AND the Glowing status effect (outline) or the vanilla-client equivalent. Random-named bots get plain names. KNOCK-ON: the hard guard currently checks profile name == "Dok" — that no longer identifies all bots; update the guard to identify bots by stored UUID in BOTS + the network handler registered at spawn (name check only as an extra check for the Dok one, never the sole identifier). BOT_NAME "Dok" is now the MAIN bot's name, not every bot's name. Docs must say: one Dok (shining name) + other bots with random names.

**Verified Modrinth state:** version 2.0.1 `rmT6bVDs`, status `listed`, **15 files, NO file flagged primary** (old 26.1.2 deleted via API, new one not uploaded). Inferred primary is currently `pvpkit-2.0.1-1.21.1.jar`. GitHub release v2.0.1 has all 16 rebuilt jars.

**Reference pack re-supply:** new `PvP_BOT_0.0.15-EXTRACT_ME_3_uib0.zip` is byte-identical to the earlier extract — nothing new. Reference jars All-Rights-Reserved: behavior inspected only, nothing copied.

## 1. Arena spec (3 images = 3 different arenas; synthesis below)

Oval, footprint stays **110×90** (FLOOR_RX 28, FLOOR_RZ 23, floor 56×46; OUTER_RX 55, OUTER_RZ 45). User already rejected ~1000 blocks.
- Floor: **sand**, solid, no checker. Keep 4 marker blocks (gold centre, emerald +X / redstone −X at ±22, diamond at shop spot).
- Inner wall: stone-brick ring r 0.93–1.0, height 6. Top rim oak → **red wool**.
- Seating: **8 tiers** (was 5), SEAT_BAND **0.12** (was 0.19), tiers at floorY+2+t, top floorY+9. Colours **alternate RED_WOOL / WHITE_WOOL**. **Orange-wool walkway rings** at r≈1.48 and r≈1.96.
- Exterior facade (NEW): two-storey arcade at r≈1.96–2.0. Ground storey ~26 quartz pillars (1×1, 4 high, ~every 12 blocks), 2-wide×3-high arch openings. Upper storey quartz-block/white-concrete band 3 high + stone-brick string course between storeys. Facade total ≈ floorY+10.
- Lava windows (NEW): **12 niches**, every second arch bay, 1×2 recess 1 block behind arch face, lava (or glowstone if lava rejected).
- Red rim (NEW): **red-wool band 3 wide** (r 1.96–2.08) capping facade at floorY+10.
- Lighting: 12 oak pillars → **8 quartz pillars + torches** inside at r≈0.96. **Plus 16 torch poles** on red roof rim (fence+torch, floorY+11–12, ~every 20 blocks).
- Gate: keep 3-wide on +X, green-wool banner. Add stone-brick arch frame (2 wider, 2 higher) + 2 quartz columns. Gate posts oak → quartz.
- Stairs (NEW): external staircase on −X side, stone-brick, **5 wide, 10 steps** (floorY → floorY+10), run 10 blocks outward, side walls 1 high.
- Trading hall: **MOVE OUTSIDE** — same 7×5 hall centred at (cx + OUTER_RX + 6, cz), beyond +X gate. `shopSpot()` moves with it; `DockShop` follows automatically.
- Protection: PROT_RX **66** (was 63), PROT_RZ **53**, ARENA_TOP **14** (was 12). `isArenaBlock()` +9 types (SAND, WHITE_WOOL, ORANGE_WOOL, QUARTZ_BLOCK, QUARTZ_PILLAR, WHITE_CONCRETE, STONE_BRICK_STAIRS, LAVA/GLOWSTONE, OAK_FENCE) or `/dock arena remove` leaves blocks behind.
- ~30k blocks placed (was ~20k). Estimate only.
- Source: `DockArena.java` (362 lines) is canonical. `src-1212`/`src-1215` byte-identical to main; `src-1219`/`src-1216` differ by one API-name line; 26.x trees differ only in mappings. **EXCEPTION: `src-12111` is STALE** (old circular obsidian disc, RADIUS 15, no seating/hall) — replace wholesale from new main tree, do not patch.

## 2. Bot fight gaps (Dok today vs reference)

Dok today: 80 HP, speed 0.35, attack 10; straight-line movement only, no pathfinding/stuck detection; sword only ≤3.2 (axe carried, never selected); bow >14 dist, 20-tick draw, no prediction; shield default offhand; pearl = direct teleport (no throw); healing FAKED (instant heal, no eat anim, beef never eaten, splash potions never used); totem swap <10% HP; mace smash 2–7 dist; targeting nearest player ≤48, no revenge/memory; no target → stands still; fully deterministic, no config.
Reference gaps to add (P0): targeting + revenge + retarget; axe + weapon scoring; bow prediction + optimal band (melee inside ~8–10); smart navigation (stuck detection, water, cliffs); retreat + REAL healing; auto-potions (throw/drink); auto-food (real eat); shield-break + mace-defence prediction; sword/axe jump-crits (6-tick fall window).
P1: crossbow, cobweb offence/escape, auto-mend (XP bottles in kit), bunny-hop (not during smash), adjustable speed, wander when idle, realism toggles (default off), click-to-spawn NPC, random-skin pool, bot persistence (restore across restarts).
P2 (only if approved): named kits + give-kit, path system, stats + `/dock stats`, embedded dashboard, mass spawn to 50.
NOT built unless user overrules: random names (rejected), Crystal/Anchor PvP, factions, elytra-mace/flying, DuckDB, Velocity backend, bundled-PNG skins.

### Feature verdicts (pasted list)
- Random names: APPROVED in modified form (user correction 22:20 IST) — exactly ONE bot named "Dok" (first spawned, shining gold+bold name + Glowing effect); all other mass-spawned bots get random names from our OWN name pool (write it ourselves, do NOT copy reference BotNameGenerator). Hard guard must switch from name-check to stored-UUID + network-handler identification.

### Rename Dock → Dok (P0, first)
One constant per tree: `DockBot.java:71` `BOT_NAME = "Dock"` → `"Dok"`, all 9 trees (src:71, src-1219:71, src-26old:60, src-12111:70, src-1212:71, src-1215:71, src-1216:71, src-262:60, src-26x:61). Feeds GameProfile + hard guard. `FakeConnection.java` has no name literal. Also: `DockTest.java:109,143`; user strings in `DockBot.java:148,149,257,302,357`, `DockCommands.java:52-54,134,144,149,155,190,195-196,199`, `DockArena.java:309-311,313,349`, `DockShop.java:39,101,102,107,132` (SHOP_NAME "Dock Shop", DIAMOND_SHOP_NAME "Diamond Dock"). Docs: README ~30 mentions, modrinth-description ~15, FABRIC-SETUP:44,53, every fabric.mod.json description. Leave class/file names, commands, BUILD-REPORT.md. Open: brand names → "Dok Shop" / "Diamond Dok" / "Dok Arena"? Recommend rename for consistency. CORRECTED 22:20 IST: exactly ONE bot is named "Dok" (first spawned, shining name); other mass-spawned bots get random names from our own pool. The hard guard must NOT rely on the name — identify bots by stored UUID + network handler.

### Click-to-spawn (ADD S/M)
No click handling today (no UseEntityCallback anywhere). Recommended: NPC villager at arena (named "Click to spawn Dok"), `UseEntityCallback` in DockMod (server-side, vanilla client, no client mod needed; return SUCCESS/CONSUME so trade UI never opens). Identify by stored UUID, not name. Click calls same `DockBot.spawn(player)` path — max-5 rule, kit, hard guard apply. Keep `/dock spawn`. NPC placed with `/dock arena` (or new `/dock npc`). Open: location when no arena built? 1 Dok per click or fill to 5? Cooldown per-player/global? Who can click? Persistence: arena is session-only (static in-memory), NPC vanishes on restart unless persistence added (same work as bot-restore row).

### Random skin (ADD M)
Current: spawn copies spawner's `textures` property into new GameProfile — every Dok wears spawner's skin. Change only texture source in `spawn()`. (A) RECOMMENDED: pool of pre-signed texture properties (value + Mojang signature, harvested once from real accounts or MineSkin-generated skins), random pick per spawn; store value AND signature + slim/classic flag. Signature is validated by vanilla clients; should render in online AND offline mode — NOT verified in-game, must test. Prefer MineSkin-generated/user-supplied skins (consent). Fallback to spawner-skin copy if pool empty; never fail spawn. (B) Live Mojang lookup (HeroBot approach): random known username, fetch profile, copy textures only — online only, latency, rate limits. Fallback only. (C) Bundled PNGs in jar: NOT viable as-is (no Mojang signature → client ignores). Do not claim otherwise. (D) Default-skins pool: unverified, do not claim.

## 3. Fabric audit — all 16 jars would load clean

Zero jars fail on their own metadata. All: id pvpkit, 2.0.1, entrypoint main com.rudra.pvpkit.DockMod, no mixins, no access wideners, no `java` field. Minecraft constraint exactly `~<own version>`. Loader latest stable 0.20.1. Declared API versions all exist and are latest per MC except 26.1 (`>=0.145.1+26.1`) and 26.1.1 (`>=0.145.4+26.1.1`) — older but `>=` accepts newer, loads fine. 26.1.2 jar's own minecraft constraint `~26.1-` also covers 26.1/26.1.1. User-supplied `fabric-api-0.161.1_26.2` jar verified: version 0.161.1+26.2, requires loader >=0.18.4, java >=25, minecraft ~26.2 — our 26.2 jar declares `>=0.161.1+26.2` → accepted exactly.
- Fabric API usage: ONLY `DockMod.java` uses it, all trees — 6 classes, all called: CommandRegistrationCallback (commands), ServerTickEvents.END_SERVER_TICK (AI tick), ServerEntityEvents.ENTITY_LOAD (TNT/creeper discard), PlayerBlockBreakEvents.BEFORE + AttackBlockCallback + UseBlockCallback (arena protection). No `net.fabricmc.loader` imports. Build scripts extract 4 API modules: fabric-api-base, fabric-command-api-v2, fabric-lifecycle-events-v1, fabric-events-interaction-v0.
- Real failure causes (outside jars): (1) wrong jar for game version (proven: 26.3 jar in 26.1.2 game); jars/ still holds 14 old v2.0.0 jars next to 16 v2.0.1 jars. (2) Loader too old — 12 jars need >=0.20.1; on Loader 0.19.5 the 11 1.21.x + 26.1.2 refuse while 26.1/26.1.1/26.2/26.3 load — exactly the "some versions work" pattern. (3) Missing/wrong-MC Fabric API. (4) Other bad mods (proven: Hotwire for 26.4, MacOS Input Fixes). (5) Stale FABRIC-SETUP.md (still v2.0.0, only 3 versions).
- Build scripts: build_all.sh hardcodes all 16 (Yarn/API/Loader/src-dir) as literals, no verification at build time. Loader 0.20.1 for 1.21.x + 26.1.2 but 0.19.5 for 26.1/26.1.1/26.2/26.3 — inconsistent, no technical reason. Stale downloads/ files (harmless): loader 0.16.10, API 0.168.0+26.3, stray 0.155.4 in 26.1/26.1.1 folders.

## 4. "Not only Fabric" — honest options
Java has no built-in mod system; every Java mod needs a loader (entrypoint, commands, events). A jar with no loader has nothing to load it — Fabric-only is normal, not a bug.
- (a) Keep Fabric Loader, drop Fabric API dep: POSSIBLE, medium, NOT recommended primary. Replacements are mixins into vanilla Commands/CommandDispatcher, MinecraftServer.tick, ServerLevel add-entity, ServerPlayerGameMode/interaction handlers (~4–6 new mixins; mod currently has zero). Mixins more fragile across 16 versions than Fabric API; does NOT solve "only Fabric" (Loader still required). Only if user explicitly wants no-Fabric-API install.
- (b) Forge/NeoForge ports: LARGE, parallel mod, weeks — separate jars per loader, rewrite DockMod (event bus, RegisterCommandsEvent), registry, networking; mappings differ per loader/version. Forge has FakePlayerFactory (easier fake players). Only as separate project after v2.0.1 ships, if user wants it.
- (c) Not viable as same mod: vanilla datapack (no fake players/AI), Paper/Spigot plugin (different codebase), Bedrock/PE (impossible — different engine).
- RECOMMENDATION: stay Fabric Loader + Fabric API. Fix real causes: unify Loader 0.20.1 all 16, bump stale API minimums (26.1, 26.1.1 → >=0.155.4+26.1.2), rewrite FABRIC-SETUP.md as 16-version table, warn to delete old v2.0.0 jars + non-matching mods.

## 5. Rebuild plan (phases)
0. Decisions — answers to §6 before building.
1. Rename Dock → Dok (P0, first) — all 9 trees + tests + docs + fabric.mod.json descriptions.
2. Arena rebuild per §1 — all 9 trees; src-12111 replaced wholesale.
3. Fight improvements — P0 checklist, then P1 (crossbow, cobweb, auto-mend, bunny-hop, speed, wander, realism toggles, click-NPC, random-skin pool, persistence). P2 only if approved.
4. Fabric fixes — Loader 0.20.1 all 16; API bumps; clean downloads/; rewrite FABRIC-SETUP.md 16-version table.
5. Build + verify — ./build_all.sh; per-version tests (baseline 134/134, 137/137 for 26.3); verify each jar's fabric.mod.json, size, SHA-256, class majors (21 for 1.21.x, 25 for 26.x). In-game checklist for user: /dock spawn + click-NPC, fight behaviours, arena in/out, /dock arena remove clean, commands, player never auto-acts.
6. GitHub release v2.0.1 — replace 16 jars, update description, replace README + modrinth-description.md, ALSO upload source trees (still missing new DockArena/DockCommands). v2.0.0/v1.0.0 untouched.
7. Modrinth version 2.0.1 — re-upload all 16 (delete-then-upload per file). PRIMARY-FILE PROBLEM: v2 PATCH primary_file is DEAD (dropped in v2→v3 conversion; 204, no effect — proven from Labrinth source + 2 live calls); v3 EditVersion has no primary_file; add-file never sets primary; primary only set at version creation. Sequence: (1) upload rebuilt 26.1.2 jar → 16 files, still no primary flag → inferred primary stays first file in API list (currently 1.21.1) — verify with GET; (2) retry web UI "Change primary file" + Modrinth App (was disabled — possibly under-review lock; may enable after review); (3) ONLY verified path if still impossible: recreate version 2.0.1 — DELETE version, POST /v2/version with all 16 files + primary_file = 26.1.2 part name. NOT verified, needs EXPLICIT user approval: risks version-ID change, review-state reset, download-count loss — all unverified; do not do silently. Do NOT delete all files + re-upload hoping first file becomes primary (order unverified).
8. Docs + close-out — update modrinth-description.md (Dok, arena, click-spawn, commands, Fabric table; "tested in-game" only if user actually tests). Record SHAs/sizes. Tell user: 26.1.2 instance ONLY pvpkit-2.0.1-26.1.2.jar, remove Hotwire + MacOS Input Fixes, Loader 0.20.1.

## 6. OPEN QUESTIONS (need user answers before building)
1. Arena palette — sand + red/white (image 1 Desert Arena, assumed) vs ice + blue-grey (image 3 interior)? Blend of all three (as specced) or literal copy of one image?
2. Loader route — stay Fabric-only (recommended: fix real causes) vs Forge/NeoForge ports as separate later project vs drop Fabric API via mixins?
3. Scope bundle: (a) mass spawn 50 vs max 5? (b) Crystal/Anchor PvP — still no or add (clashes with arena protection)? (c) Factions — still no or add? (d) Click-to-spawn: NPC at arena only, or also somewhere with no arena — 1 Dok per click or fill to 5? (e) Brand names: "Dok Shop" / "Diamond Dok" / "Dok Arena"?

## Sources verified (read-only)
3 arena images; DockArena/DockBrain/DockBot/DockCommands/DockMod/KitSpec/PvpKit/CustomKit/FakeConnection/DockShop (main + tree diffs); all 16 v2.0.1 jars; user-supplied fabric-api-0.161.1+26.2 jar; build_all.sh, build_121.sh, build_26.sh, download_deps.py; README, FABRIC-SETUP.md, modrinth-description.md; reference jars via javap/strings (behavior only); Labrinth source (primary-file finding); live Modrinth API read (15 files, no primary).
NOT verified in-game: arena look, fight behaviour, signed-pool skins offline, click-NPC trade-UI suppression, delete/recreate version preserving review/downloads.
