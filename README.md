# PvP kit — with Dock, the fighting bot

A Minecraft **1.21.1, Fabric** mod by Rudra. The mod is called
**PvP kit** (mod id `pvpkit`) and the AI fighting bot inside it is
named **Dock** (D O K).

## What it does

### 1. Enchanted netherite PvP kit — `/pvpkit` (also `/dockkit`)

Gives you the full kit (10-second cooldown, excess items drop at your
feet, and a totem moves into your offhand if it is free):

- **Sword:** netherite, Sharpness V, Fire Aspect II, Unbreaking III,
  Mending, Sweeping Edge III
- **Axe:** netherite, Sharpness V, Efficiency V, Unbreaking III, Mending
- **Mace:** Density V, Wind Burst I, Unbreaking III, Mending
- **Bow:** Power V, Infinity, Flame, Punch II, Unbreaking III
- **Shield:** Unbreaking III, Mending
- **Armour:** full netherite — Protection IV, Unbreaking III, Mending on
  all pieces, Respiration III on the helmet, Thorns III on the
  chestplate, Feather Falling IV on the boots
- **Consumables:** 64 ender pearls, 64 golden apples, 1 enchanted golden
  apple, 4 totems of undying, 64 wind charges, 64 steak, 64 arrows,
  64 cobblestone, 1 water bucket
- **Splash potions:** 9× Strength II, 8× Speed II, 3× Instant Health II

### 2. Fighting bot — `/dock spawn`

Spawns **Dock**, a fighting bot next to you. He chases the nearest
player, attacks in melee, leaps to close distance, and drops his
equipped kit when killed.

- `/dock spawn` — spawn Dock
- `/dock remove` — remove all living Dock bots
- `/dock help` (or just `/dock`) — list the commands

**Honest note about the bot:** Dock is *not* a fake player entity. A
real player-like bot needs a dedicated bot API and fake-player
networking. Dock is a customised **husk** — husks don't burn in daylight,
chase players, attack in melee, and can wear armour and hold a sword.
He is persistent (never despawns), has **80 HP (40 hearts)**, moves
faster (0.35 vs a husk's 0.23) and hits for 10 damage, wears the same
enchanted netherite kit (sword in main hand, shield in off hand), and
drops his equipped kit (100% drop chance) on death. That makes a real,
repeatable PvP practice fight with no extra libraries.

All commands are permission level 0, so they work in singleplayer
without cheats enabled and on small servers.

## Versions — read this first

- **Built and tested for: Minecraft 1.21.1, Fabric Loader 0.16.10,
  Java 21 only.** Server-side mod: install it on the server (or in
  singleplayer); clients don't need it.
- **Requires Fabric API** (`fabric-api` 0.102.0+1.21.1) in the `mods`
  folder alongside this mod.
- **NOT all versions.** One Fabric Java JAR cannot run on every
  Minecraft version — each version needs its own mappings and build.
  This JAR is **1.21.1 only**; it does **not** work on 26.3 or any other
  version. Do not list it as 26.3 / all-versions on any upload page.
- **To rebuild for 26.3** (not done here): update `minecraft_version`
  and `yarn_mappings` in `gradle.properties` to a 26.3 Yarn build,
  update Fabric Loader / Fabric API to their 26.3 versions, fix any API
  changes (enchantments, registries and the husk AI may have moved),
  then rebuild with `./manual-build.sh` or `./build.sh` and test it in a
  26.3 world. Do not just change the version number in
  `fabric.mod.json` — that would not make this JAR work on 26.3.

## Cracked / premium

This mod **does not check account type at all** — there is no login or
auth code in it. It works exactly the same for cracked and premium
players, because mods don't do login authentication; the server decides
who can join. If a server is in offline mode, anyone can join and use
`/pvpkit` and `/dock` the same way.

## Bedrock / PE

**Not supported by this Java mod.** Fabric mods run on Minecraft:
Java Edition only. Bedrock / Pocket Edition is a different game with
different code, and a Fabric Java JAR cannot run on it. A Bedrock
version would need a separate Bedrock addon (`.mcaddon`) — that is a
different project, not this mod.

## Install

1. Install Fabric Loader 0.16.10 for Minecraft 1.21.1 (Java 21).
2. Put `pvpkit-1.0.0.jar` **and** Fabric API 0.102.0+1.21.1 into the
   `mods` folder.
3. Launch (singleplayer or a Fabric server). The log should say:
   `[PvP Kit] loaded — /dockkit, /pvpkit, /dock spawn | /dock remove | /dock help`
4. In game: `/pvpkit`, then `/dock spawn` and fight him.

## Build

In this sandbox (Gradle daemon can't use loopback TCP here):

```bash
./manual-build.sh
```

This runs the unit tests, compiles against the Yarn-named 1.21.1 client
jar + Fabric API, packages the jar, then **remaps it Yarn-named →
intermediary** (the names a real client runs with) into
`pvpkit-1.0.0.jar`. Full output is in `build.log`.

On a normal machine, `./build.sh` (Gradle + Fabric Loom) does the same.

The Fabric API jars in `.manual/api-named/` were remapped from
intermediary to Yarn-named with tiny-remapper and `.manual/mappings.tiny`
(converted from the mappings SRG next to the Rust mod).

## Tests

`src/test/java/com/rudra/pvpkit/DockTest.java` — plain-Java unit tests
for the kit spec data (every item, every enchantment level, potion
counts) and the 10-second cooldown logic. Run by `manual-build.sh`;
they need no game.

## NOT yet tested

- **Not tested in-game on a real Minecraft client/server in this run.**
  The code compiles, the unit tests pass, and the JAR contains the mod
  metadata and classes remapped to intermediary names, but no live 1.21.1
  session was run here, so the commands, the kit hand-out and Dock's
  fight have not been exercised against a running game yet. Test it in
  a 1.21.1 singleplayer world first (`/pvpkit`, `/dock spawn`) before
  putting it on a public server.
- Not uploaded to Modrinth, CurseForge or GitHub — uploads are handled
  separately by the owner.
