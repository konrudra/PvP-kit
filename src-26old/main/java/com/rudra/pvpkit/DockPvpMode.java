package com.rudra.pvpkit;

/**
 * PvP modes — the fight styles Dok can be commanded to use
 * ({@code /dock mode <name>}).
 *
 * <p>A mode is a promise about <i>how</i> Dok fights, not just which
 * weapon he holds: each mode has its own kit extras (see
 * {@link KitSpec#MODE_KIT_EXTRAS}) and its own tactics (see
 * {@link DockBrain}). The default is {@link #MIXED} — the weapon-scoring
 * behaviour from before, so existing setups keep fighting the way they
 * did.</p>
 *
 * <ul>
 *   <li>{@link #MIXED} — weapon scoring picks the best weapon per
 *       situation (sword/axe/mace/bow/crossbow, crystal + anchor
 *       sequences when the target is outside the protected arena).</li>
 *   <li>{@link #SWORD} — pure sword PvP: close in fast, sword combos
 *       and jump-crits, bow only to pressure a far target while closing.</li>
 *   <li>{@link #AXE} — axe PvP: axe combos with a shield-break focus
 *       (axe always wins against a blocking target).</li>
 *   <li>{@link #MACE} — mace PvP: wind-charge jump smashes, then
 *       sword/axe follow-up on the ground.</li>
 *   <li>{@link #CRYSTAL} — crystal PvP: obsidian + end crystal,
 *       detonate from a safe distance with the bow. Only outside the
 *       protected arena — a crystal blast would crater the arena floor,
 *       and the arena is protected by design.</li>
 *   <li>{@link #ANCHOR} — anchor PvP: respawn anchor + glowstone,
 *       charge it, step back, detonate. Overworld only, and only
 *       outside the protected arena, for the same reason.</li>
 * </ul>
 *
 * <p>Crystal/anchor inside the arena is refused on purpose: the arena
 * exists to be protected, and those two styles are inherently
 * block-destructive. Inside the arena Dok falls back to melee/mace
 * and says so in chat. This file is pure logic (no Minecraft classes),
 * so it is unit-testable — see DockTest.</p>
 */
public final class DockPvpMode {
	private DockPvpMode() {
	}

	public enum Mode {
		MIXED,
		SWORD,
		AXE,
		MACE,
		CRYSTAL,
		ANCHOR
	}

	/** The mode Dok uses when nobody has picked one. */
	public static final Mode DEFAULT = Mode.MIXED;

	/** All mode names, in the order /dock mode lists them. */
	public static final Mode[] ALL = Mode.values();

	/**
	 * Parse a mode name from the command (case-insensitive).
	 * Accepts "all" as an alias for mixed. Returns null when unknown.
	 */
	public static Mode parse(String name) {
		if (name == null) {
			return null;
		}
		String lower = name.trim().toLowerCase(java.util.Locale.ROOT);
		if (lower.equals("all")) {
			return Mode.MIXED;
		}
		for (Mode mode : Mode.values()) {
			if (mode.name().toLowerCase(java.util.Locale.ROOT).equals(lower)) {
				return mode;
			}
		}
		return null;
	}

	/** Short human name for chat/help ("Crystal", "Mace", ...). */
	public static String displayName(Mode mode) {
		String lower = mode.name().toLowerCase(java.util.Locale.ROOT);
		return Character.toUpperCase(lower.charAt(0)) + lower.substring(1);
	}

	/** One-line description of how Dok fights in this mode. */
	public static String description(Mode mode) {
		switch (mode) {
			case MIXED:
				return "best weapon per situation (sword/axe/mace/bow/crossbow, crystal + anchor outside the arena)";
			case SWORD:
				return "pure sword PvP — close in fast, sword combos and jump-crits";
			case AXE:
				return "axe PvP — axe combos, shield-break focus";
			case MACE:
				return "mace PvP — wind-charge jump smashes, then sword/axe follow-up";
			case CRYSTAL:
				return "crystal PvP — obsidian + end crystal, detonate from safe range (outside the arena only)";
			case ANCHOR:
				return "anchor PvP — respawn anchor + glowstone, charge, step back, detonate (outside the arena only)";
			default:
				return "";
		}
	}

	/** True when this mode ever uses the crystal sequence. */
	public static boolean usesCrystal(Mode mode) {
		return mode == Mode.CRYSTAL || mode == Mode.MIXED;
	}

	/** True when this mode ever uses the anchor sequence. */
	public static boolean usesAnchor(Mode mode) {
		return mode == Mode.ANCHOR || mode == Mode.MIXED;
	}

	/** True when this mode is a single-weapon style (no weapon scoring). */
	public static boolean isSingleWeapon(Mode mode) {
		return mode == Mode.SWORD || mode == Mode.AXE || mode == Mode.MACE;
	}
}
