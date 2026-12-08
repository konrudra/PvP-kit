package com.rudra.pvpkit;

/**
 * Dock's fight brain — pure decision logic with no Minecraft classes, so
 * it is unit-testable without a running game (see DockTest).
 *
 * <p>How Dock fights like a skilled player:</p>
 * <ul>
 *   <li><b>Weapon choice by range:</b> bow at long range (&gt; 14 blocks),
 *       mace for a smash when in range and the smash is ready, sword
 *       up close otherwise.</li>
 *   <li><b>Strafing:</b> he circles his target, flipping strafe direction
 *       every {@link #STRAFE_FLIP_TICKS} ticks so he is hard to hit.</li>
 *   <li><b>Mace smash:</b> when the target is 2–7 blocks away and Dock is
 *       on the ground, he jumps (burning a wind charge) and smashes down
 *       with the mace — the fall gives the mace its bonus damage and the
 *       hit is a critical hit.</li>
 *   <li><b>Gap close:</b> if the target is far away (&gt; 18 blocks) he
 *       throws an ender pearl to land next to them.</li>
 *   <li><b>Heal:</b> below 30% HP he eats a golden apple (regeneration +
 *       absorption) instead of standing there dying.</li>
 *   <li><b>Last stand:</b> below 10% HP he swaps his shield for a totem
 *       of undying in the off hand.</li>
 * </ul>
 */
public final class DockBrain {
	private DockBrain() {
	}

	/** Bow range: further than this, Dock shoots instead of chasing. */
	public static final double BOW_RANGE = 14.0;
	/** Mace smash works between these distances. */
	public static final double SMASH_MIN_RANGE = 2.0;
	public static final double SMASH_MAX_RANGE = 7.0;
	/** Ender-pearl gap close past this distance. */
	public static final double PEARL_RANGE = 18.0;
	/** Melee reach — closer than this, Dock backs off a little. */
	public static final double TOO_CLOSE_RANGE = 1.5;
	/** Ticks between strafe-direction flips (1.5 seconds). */
	public static final int STRAFE_FLIP_TICKS = 30;
	/** Ticks Dock draws the bow before releasing (full draw). */
	public static final int BOW_DRAW_TICKS = 20;
	/** Cooldowns, in milliseconds. */
	public static final long SMASH_COOLDOWN_MS = 4000;
	public static final long PEARL_COOLDOWN_MS = 5000;
	public static final long HEAL_COOLDOWN_MS = 10000;
	/** Heal below this fraction of max HP; totem below this fraction. */
	public static final float HEAL_BELOW_FRACTION = 0.30f;
	public static final float TOTEM_BELOW_FRACTION = 0.10f;
	/** Ticks between bow shots. */
	public static final int BOW_SHOT_COOLDOWN_TICKS = 30;

	public enum Weapon {
		SWORD, MACE, BOW
	}

	/** Pick the weapon for the current distance. */
	public static Weapon chooseWeapon(double distance, boolean smashReady) {
		if (distance > BOW_RANGE) {
			return Weapon.BOW;
		}
		if (smashReady && distance >= SMASH_MIN_RANGE && distance <= SMASH_MAX_RANGE) {
			return Weapon.MACE;
		}
		return Weapon.SWORD;
	}

	/** True when Dock should jump and mace-smash right now. */
	public static boolean shouldSmash(double distance, boolean onGround, long nowMs, long lastSmashMs) {
		return onGround && distance >= SMASH_MIN_RANGE && distance <= SMASH_MAX_RANGE
				&& nowMs - lastSmashMs >= SMASH_COOLDOWN_MS;
	}

	/** True when Dock should ender-pearl next to his target. */
	public static boolean shouldPearl(double distance, long nowMs, long lastPearlMs) {
		return distance > PEARL_RANGE && nowMs - lastPearlMs >= PEARL_COOLDOWN_MS;
	}

	/** True when Dock should eat a golden apple. */
	public static boolean shouldHeal(float health, float maxHealth, long nowMs, long lastHealMs) {
		return health < maxHealth * HEAL_BELOW_FRACTION && nowMs - lastHealMs >= HEAL_COOLDOWN_MS;
	}

	/** True when Dock should hold a totem in the off hand instead of a shield. */
	public static boolean shouldHoldTotem(float health, float maxHealth) {
		return health < maxHealth * TOTEM_BELOW_FRACTION;
	}

	/** Strafe direction: +1 or -1, flipping every STRAFE_FLIP_TICKS. */
	public static int strafeDirection(int ageTicks) {
		return ((ageTicks / STRAFE_FLIP_TICKS) % 2 == 0) ? 1 : -1;
	}

	/** True when Dock should sprint (closing a gap, not in melee range). */
	public static boolean shouldSprint(double distance) {
		return distance > 4.0;
	}
}
