package com.rudra.pvpkit;

import java.util.List;

/**
 * Pure data describing the PvP kit — no Minecraft classes here, so this
 * file is unit-testable without a running game (see DockTest).
 *
 * <p>Every entry is an item id, a count, and a list of
 * (enchantment id, level) pairs. {@link PvpKit} turns this spec into real
 * {@code ItemStack}s using the server's registries.</p>
 */
public final class KitSpec {
	private KitSpec() {
	}

	/** Cooldown between two /dockkit uses, in seconds. */
	public static final int COOLDOWN_SECONDS = 10;

	/** Dok the bot: NORMAL player health (10 hearts) — user asked for
	 * normal hearts, not a boosted health pool (was 80, fix round 2). */
	public static final float BOT_MAX_HEALTH = 20.0f;
	/** Dok the bot: faster than a normal husk (0.23). */
	public static final double BOT_MOVEMENT_SPEED = 0.35;
	/** Dok the bot: hits harder than a normal husk. */
	public static final double BOT_ATTACK_DAMAGE = 10.0;

	public record Enchant(String id, int level) {
	}

	public record Entry(String itemId, int count, List<Enchant> enchants) {
		public Entry(String itemId, int count) {
			this(itemId, count, List.of());
		}
	}

	private static Enchant e(String id, int level) {
		return new Enchant(id, level);
	}

	/** The full kit, in the order it is handed out. */
	public static final List<Entry> KIT = List.of(
			// Weapons
			new Entry("minecraft:netherite_sword", 1, List.of(
					e("minecraft:sharpness", 5), e("minecraft:fire_aspect", 2),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1),
					e("minecraft:sweeping_edge", 3))),
			new Entry("minecraft:netherite_axe", 1, List.of(
					e("minecraft:sharpness", 5), e("minecraft:efficiency", 5),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			new Entry("minecraft:mace", 1, List.of(
					e("minecraft:density", 5), e("minecraft:wind_burst", 1),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			new Entry("minecraft:bow", 1, List.of(
					e("minecraft:power", 5), e("minecraft:infinity", 1),
					e("minecraft:flame", 1), e("minecraft:punch", 2),
					e("minecraft:unbreaking", 3))),
			new Entry("minecraft:crossbow", 1, List.of(
					e("minecraft:multishot", 1), e("minecraft:quick_charge", 3),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			new Entry("minecraft:shield", 1, List.of(
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			// Elytra — for the PLAYER only. Dok never flies and never
			// gets one (see DockBot.equipKit, which skips it).
			new Entry("minecraft:elytra", 1, List.of(
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			// Firework rocket — for the PLAYER only, exactly 1, for
			// elytra flight. Dok never flies and never gets one
			// (filtered out of BOT_KIT below, like cobwebs).
			new Entry("minecraft:firework_rocket", 1),
			// Armour
			new Entry("minecraft:netherite_helmet", 1, List.of(
					e("minecraft:protection", 4), e("minecraft:respiration", 3),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			new Entry("minecraft:netherite_chestplate", 1, List.of(
					e("minecraft:protection", 4), e("minecraft:thorns", 3),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			new Entry("minecraft:netherite_leggings", 1, List.of(
					e("minecraft:protection", 4),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			new Entry("minecraft:netherite_boots", 1, List.of(
					e("minecraft:protection", 4), e("minecraft:feather_falling", 4),
					e("minecraft:unbreaking", 3), e("minecraft:mending", 1))),
			// Consumables / ammo / blocks
			new Entry("minecraft:ender_pearl", 64),
			// Enchanted golden apples (user: the kit's apples must
			// be enchanted) — 64, same count as the old normal
			// apples. Bots never eat them (they eat cooked beef
			// only), so no 5-minute Regeneration/Resistance effect
			// ever applies to a bot; once-per-life regen (15s) only.
			new Entry("minecraft:enchanted_golden_apple", 64),
			new Entry("minecraft:totem_of_undying", 4),
			new Entry("minecraft:wind_charge", 64),
			new Entry("minecraft:cooked_beef", 64),
			new Entry("minecraft:arrow", 64),
			new Entry("minecraft:cobweb", 16),
			new Entry("minecraft:experience_bottle", 16),
			new Entry("minecraft:cobblestone", 64),
			new Entry("minecraft:water_bucket", 1),
			// Crystal PvP practice (fix round 3 — the user asked for
			// crystals, a spawner and obsidian in HIS inventory):
			// end crystals for crystal PvP, obsidian to place them
			// on, and one spawner. Bots inherit these through
			// BOT_KIT (harmless — they already carry obsidian and
			// crystals in crystal/mixed modes, and never place a
			// spawner); the player kit is what the user asked for.
			new Entry("minecraft:end_crystal", 16),
			new Entry("minecraft:obsidian", 64),
			new Entry("minecraft:spawner", 1));

	/** Splash potions handed out with the kit (potion registry id, count). */
	public static final List<Entry> SPLASH_POTIONS = List.of(
			new Entry("minecraft:strong_strength", 9),
			new Entry("minecraft:strong_swiftness", 8),
			new Entry("minecraft:strong_healing", 3));

	/**
	 * Dok's kit: the player kit MINUS cobwebs (fix round 3 — the
	 * user said Dok places cobwebs again and again, "woh cobweb
	 * lagata hai bhai, cobweb mat lagaye, woh baar baar"; he must
	 * NEVER have one to place). The kit spec is shared between the
	 * player and Dok, so the split lives here: the player's kit
	 * keeps its 16 cobwebs, Dok's kit has none. Built by
	 * {@link PvpKit#buildBot} and used only by
	 * {@link DockBot#equipKit} — the player never sees this list.
	 */
	public static final List<Entry> BOT_KIT = KIT.stream()
			.filter(e -> !e.itemId().equals("minecraft:cobweb")
					&& !e.itemId().equals("minecraft:firework_rocket"))
			.toList();

	/**
	 * Extra kit items per PvP mode (see {@link DockPvpMode}): the bot's
	 * kit is the base kit above PLUS his mode's extras. The PLAYER's
	 * /pvpkit kit never changes — mode extras are bot-only. Sword, axe
	 * and mace need nothing extra (the base kit already has them);
	 * crystal needs obsidian + end crystals, anchor needs anchors +
	 * glowstone, and mixed carries a little of both so it can do
	 * everything.
	 */
	public static final java.util.Map<DockPvpMode.Mode, List<Entry>> MODE_KIT_EXTRAS =
			java.util.Map.of(
					DockPvpMode.Mode.MIXED, List.of(
							new Entry("minecraft:obsidian", 16),
							new Entry("minecraft:end_crystal", 16),
							new Entry("minecraft:respawn_anchor", 4),
							new Entry("minecraft:glowstone", 16)),
					DockPvpMode.Mode.CRYSTAL, List.of(
							new Entry("minecraft:obsidian", 64),
							new Entry("minecraft:end_crystal", 64)),
					DockPvpMode.Mode.ANCHOR, List.of(
							new Entry("minecraft:respawn_anchor", 16),
							new Entry("minecraft:glowstone", 64)),
					DockPvpMode.Mode.SWORD, List.of(),
					DockPvpMode.Mode.AXE, List.of(),
					DockPvpMode.Mode.MACE, List.of());

	/**
	 * Consumables the arena auto-refill tops back up to full kit counts
	 * for the PLAYER while fighting in the arena (see DockRestore):
	 * pearls, apples, arrows, wind charges, cobwebs, XP bottles,
	 * totems and splash potions. Weapons, armour and tools are never
	 * refilled — if the player loses those, /pvpkit gives the kit back.
	 */
	public static final List<Entry> REFILLABLE = List.of(
			new Entry("minecraft:ender_pearl", 64),
			new Entry("minecraft:enchanted_golden_apple", 64),
			new Entry("minecraft:arrow", 64),
			new Entry("minecraft:wind_charge", 64),
			new Entry("minecraft:cobweb", 16),
			new Entry("minecraft:experience_bottle", 16),
			new Entry("minecraft:totem_of_undying", 4),
			new Entry("minecraft:strong_strength", 9),
			new Entry("minecraft:strong_swiftness", 8),
			new Entry("minecraft:strong_healing", 3));
}
