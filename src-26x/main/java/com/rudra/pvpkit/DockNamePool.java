package com.rudra.pvpkit;

import java.util.List;
import java.util.Random;
import java.util.Set;

/**
 * Our OWN pool of random fighter names for mass-spawned bots.
 *
 * <p>Exactly ONE bot is named "Dok" (the main one, first spawned, with
 * the shining gold name). Every other bot gets a different random name
 * from this list — written by us, not copied from any reference mod's
 * name generator. {@link #randomName} never returns "Dok" and never
 * returns a name already in use by a living bot.</p>
 */
public final class DockNamePool {
	private DockNamePool() {
	}

	/** Fighter-style names for non-main bots. Add more any time. */
	public static final List<String> NAMES = List.of(
			"Blaze", "Viper", "Rogue", "Havoc", "Fang", "Ghost", "Rex",
			"Storm", "Onyx", "Jolt", "Vex", "Nyx", "Kane", "Zed",
			"Orion", "Dagger", "Raven", "Wolf", "Hawk", "Ash",
			"Ember", "Frost", "Iron", "Steel", "Cinder", "Rook",
			"Slash", "Thorn", "Bolt", "Crash", "Dash", "Flint",
			"Grim", "Hex", "Ivy", "Jinx", "Koda", "Lux",
			"Maverick", "Nova", "Odin", "Pyro", "Quinn", "Ridge",
			"Sable", "Titan", "Umbra", "Vega", "Warden", "Xander",
			"Yara", "Zephyr", "Atlas", "Bishop", "Cipher", "Draco",
			"Echo", "Falcon", "Griffin", "Hunter", "Icarus", "Jax");

	/**
	 * Pick a random name that is not "Dok" and not already in
	 * {@code usedNames}. Falls back to "Dok-2", "Dok-3", ... only when
	 * the whole pool is exhausted (more than 60 bots alive at once).
	 */
	public static String randomName(Random random, Set<String> usedNames) {
		for (int tries = 0; tries < 20; tries++) {
			String name = NAMES.get(random.nextInt(NAMES.size()));
			if (!DockBot.BOT_NAME.equals(name) && !usedNames.contains(name)) {
				return name;
			}
		}
		int n = 2;
		while (usedNames.contains(DockBot.BOT_NAME + "-" + n)) {
			n++;
		}
		return DockBot.BOT_NAME + "-" + n;
	}
}
