package com.rudra.pvpkit;

/**
 * Pure cooldown logic for /dockkit — no Minecraft classes, unit-tested
 * in {@code DockTest}.
 */
public final class DockCooldown {
	private DockCooldown() {
	}

	/** Milliseconds of the kit cooldown (from {@link KitSpec}). */
	public static final long COOLDOWN_MS = KitSpec.COOLDOWN_SECONDS * 1000L;

	/** True if the player may take the kit again right now. */
	public static boolean canUse(long lastUsedMillis, long nowMillis) {
		if (lastUsedMillis <= 0) {
			return true; // never used the kit before
		}
		return nowMillis - lastUsedMillis >= COOLDOWN_MS;
	}

	/** Whole seconds left on the cooldown, 0 when it is ready. */
	public static long secondsLeft(long lastUsedMillis, long nowMillis) {
		long left = COOLDOWN_MS - (nowMillis - lastUsedMillis);
		return left <= 0 ? 0 : (left + 999) / 1000;
	}
}
