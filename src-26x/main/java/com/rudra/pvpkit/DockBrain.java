package com.rudra.pvpkit;

/**
 * Dok's fight brain — pure decision logic with no Minecraft classes, so
 * it is unit-testable without a running game (see DockTest).
 *
 * <p>How Dok fights like a skilled player:</p>
 * <ul>
 *   <li><b>Weapon choice by range and situation:</b> bow / crossbow at
 *       long range (&gt; 10 blocks), mace for a smash when in range and
 *       the smash is ready, axe to break a blocking target's shield,
 *       sword or axe up close otherwise. Weapon scores decide ties.</li>
 *   <li><b>Targeting:</b> nearest player in 48 blocks, with REVENGE —
 *       the last player who hit him is preferred — and retargeting when
 *       the target dies or leaves range.</li>
 *   <li><b>Bow:</b> he leads the target (aims at the predicted
 *       position from the target's velocity) and never shoots
 *       point-blank — inside ~10 blocks he swaps to melee.</li>
 *   <li><b>Strafing:</b> he strafes in short bursts (8–18 ticks),
 *       sometimes pausing to run straight between bursts — like a
 *       real player, not a metronome orbiting forever.</li>
 *   <li><b>Human reaction:</b> on acquiring a new target he waits
 *       2–5 ticks (100–250 ms, a human reaction time) before his
 *       first swing. <b>W-tap:</b> after landing a hit he releases
 *       sprint for 2 ticks so the next sprint re-engages — the
 *       knockback reset a real player gets from tapping W.</li>
 *   <li><b>Mace smash:</b> when the target is 2–7 blocks away and Dok
 *       is on the ground, he jumps (burning a wind charge) and smashes
 *       down with the mace — the fall gives the mace its bonus damage
 *       and the hit is a critical hit. Sword/axe jump-crits (a short
 *       jump + hit while falling, 6-tick window) are separate.</li>
 *   <li><b>Gap close:</b> if the target is far away (&gt; 18 blocks) he
 *       THROWS a real ender pearl that flies and lands next to them
 *       — vanilla teleports him only when the pearl lands, so the
 *       target can dodge it. He NEVER teleports directly during a
 *       fight (fix round 3: the old direct teleport is what the user
 *       saw as Dok appearing behind him the instant he was hit).</li>
 *   <li><b>Heal:</b> below 30% HP he RETREATS from the target and
 *       REALLY eats a golden apple (eat animation ticks, then the
 *       apple's effects) instead of a faked instant heal. Below 10%
 *       HP he swaps his shield for a totem of undying.</li>
 *   <li><b>Potions / food / mend:</b> splash strength + swiftness when
 *       fighting, splash healing when hurt, cooked beef when hungry,
 *       XP bottles when armour durability drops under 25%.</li>
 *   <li><b>Pre-applied buffs (fix round 3):</b> Strength II, Speed II
 *       and Fire Resistance are applied at spawn, before the first
 *       tick — Dok never starts a fight unbuffed — and re-applied
 *       when fewer than 30 s remain, so they never lapse mid-fight.
 *       The splash potions stay only as a top-up if a buff is ever
 *       missing entirely.</li>
 *   <li><b>Navigation:</b> stuck detection, swimming up / out of
 *       water, wall-jump instead of hugging walls (rate-limited, so
 *       he cannot hop every tick), smooth turning. Bunny-hop was
 *       REMOVED fix round 3 (it kept Dok hovering slightly
 *       airborne); cobweb offence was REMOVED too (Dok never places
 *       cobwebs) — only the escape from a web someone else placed on
 *       him remains.</li>
 *   <li><b>Realism toggles:</b> miss chance, mistake chance and
 *       shield-break chance — all default 0 / off except the shield
 *       break chance (40%), so the current feel is unchanged unless a
 *       server owner turns them up.</li>
 * </ul>
 *
 * <p>Every method here takes plain numbers/booleans and returns plain
 * numbers/booleans — no Minecraft classes — so the coordinator's
 * DockTest can cover them without a game running.</p>
 */
public final class DockBrain {
	private DockBrain() {
	}

	// ---- Ranges (blocks) -------------------------------------------------
	/** Targeting / retarget range: further than this, no target. */
	public static final double TARGET_RANGE = 48.0;
	/** Bow range: further than this, Dok shoots instead of chasing. */
	public static final double BOW_RANGE = 14.0;
	/** Inside this distance Dok swaps ranged weapons for melee. */
	public static final double BOW_CLOSE_RANGE = 10.0;
	/** Mace smash works between these distances. */
	public static final double SMASH_MIN_RANGE = 2.0;
	public static final double SMASH_MAX_RANGE = 7.0;
	/** Ender-pearl gap close past this distance. */
	public static final double PEARL_RANGE = 18.0;
	/** Melee reach — closer than this, Dok backs off a little. */
	public static final double TOO_CLOSE_RANGE = 1.5;
	/** Melee swing reach. */
	public static final double MELEE_RANGE = 3.2;
	/** Smash hit reach while falling onto the target. */
	public static final double SMASH_HIT_RANGE = 3.5;

	// ---- Timing ----------------------------------------------------------
	/** Ticks between strafe-direction flips (1.5 seconds, legacy helper). */
	public static final int STRAFE_FLIP_TICKS = 30;
	/** Strafe burst length, ticks (a real player strafes in bursts of
	 * 8–18 ticks, then flips or runs straight — see the reference's
	 * BotNavigation.updateStrafe: 8 + random * 11). */
	public static final int STRAFE_BURST_MIN_TICKS = 8;
	public static final int STRAFE_BURST_MAX_TICKS = 18;
	/** Pause between strafe bursts, ticks (run straight, no dodge). */
	public static final int STRAFE_PAUSE_MIN_TICKS = 4;
	public static final int STRAFE_PAUSE_MAX_TICKS = 8;
	/** Chance a finished strafe burst is followed by a pause (0.3). */
	public static final double STRAFE_PAUSE_CHANCE = 0.3;
	/** Human reaction delay on acquiring a new target, ticks
	 * (2–5 ticks = 100–250 ms). */
	public static final int REACTION_DELAY_MIN_TICKS = 2;
	public static final int REACTION_DELAY_MAX_TICKS = 5;
	/** Ticks sprint stays released after landing a hit (W-tap). */
	public static final int WTAP_TICKS = 2;
	/** Ticks Dok draws the bow before releasing (full draw). */
	public static final int BOW_DRAW_TICKS = 20;
	/** Ticks between bow shots. */
	public static final int BOW_SHOT_COOLDOWN_TICKS = 30;
	/** Ticks to fully charge the crossbow (quick-charge reduces it). */
	public static final int CROSSBOW_CHARGE_TICKS = 25;
	/** Ticks a golden apple / cooked beef takes to eat (real eat action). */
	public static final int EAT_TICKS = 32;
	/** Grace ticks after EAT_TICKS before the real-eat fallback fires. */
	public static final int EAT_FALLBACK_GRACE_TICKS = 8;
	/** Ticks of falling during which a jump-crit still lands. */
	public static final int JUMP_CRIT_WINDOW_TICKS = 6;
	/** Ticks with (almost) no movement while trying to move = stuck. */
	public static final int STUCK_TICKS = 20;
	/** Vanilla jump velocity, blocks/tick (a normal player's jump,
	 * ~1.25 blocks high). EVERY jump Dok makes uses exactly this —
	 * no super jumps, no 0.9 wind-charge leaps (fix round 3: the
	 * user said "iska jump itna hai"). */
	public static final double JUMP_VELOCITY = 0.42;
	/** Minimum ticks between two automatic jumps (wall / stuck
	 * recovery). Without this the bot re-jumped every tick he
	 * touched a wall — or the player he was pressing into — and
	 * hovered slightly airborne ("halka sa hawa mein hai"), which
	 * also broke every onGround gate (smash, jump-crit). */
	public static final int AUTO_JUMP_COOLDOWN_TICKS = 10;
	/** Mace attack cooldown, ticks (mace attack speed 0.6/s → 20/0.6
	 * ≈ 33 ticks; Agent B, proven from the 1.21.1 server bytecode).
	 * A wind-charge jump lasts ~22 ticks with ~11 falling, so a
	 * cooldown-gated smash hit can NEVER fire — the smash hit path
	 * in DockBot bypasses the gate instead. */
	public static final int MACE_ATTACK_COOLDOWN_TICKS = 33;
	/** Falling ticks of a wind-charge jump (of ~22 total). */
	public static final int SMASH_FALL_TICKS = 11;
	/** Movement (blocks) in STUCK_TICKS below which Dok counts as stuck. */
	public static final double STUCK_MOVE_EPSILON = 0.1;
	/** Ticks between wander-destination picks while idle. */
	public static final int WANDER_PICK_TICKS = 100;
	/** Idle wander radius around the wander anchor, in blocks. */
	public static final double WANDER_RADIUS = 10.0;
	/** Max smooth-turn step per tick, in degrees. */
	public static final double TURN_MAX_STEP_DEGREES = 25.0;
	/** Max smooth-pitch step per tick, in degrees (pitch used to snap
	 * instantly to the target — now it turns over several ticks like
	 * the yaw does). */
	public static final double TURN_MAX_STEP_PITCH_DEGREES = 15.0;

	// ---- Pre-applied potion buffs (fix round 3) -------------------------
	/** Strength II, pre-applied at spawn (kit splash: strong_strength). */
	public static final int BUFF_STRENGTH_AMPLIFIER = 1;
	/** Speed II, pre-applied at spawn (kit splash: strong_swiftness). */
	public static final int BUFF_SPEED_AMPLIFIER = 1;
	/** Fire Resistance I, pre-applied at spawn (user asked for it by
	 * name; the kit's enchanted golden apple gives the same effect). */
	public static final int BUFF_FIRE_RESISTANCE_AMPLIFIER = 0;
	/** How long the pre-applied Strength / Speed last, ticks (3 min —
	 * twice a splash potion's 90 s, so the buffs outlast the throw). */
	public static final int BUFF_DURATION_STRENGTH_TICKS = 3600;
	public static final int BUFF_DURATION_SPEED_TICKS = 3600;
	/** How long the pre-applied Fire Resistance lasts, ticks (5 min —
	 * the same as the enchanted golden apple's). */
	public static final int BUFF_DURATION_FIRE_RESISTANCE_TICKS = 6000;
	/** Re-apply a buff when fewer than this many ticks remain (30 s
	 * before expiry — well before it lapses mid-fight). */
	public static final int BUFF_REFRESH_BELOW_TICKS = 600;

	// ---- Cooldowns, in milliseconds --------------------------------------
	public static final long SMASH_COOLDOWN_MS = 4000;
	public static final long PEARL_COOLDOWN_MS = 5000;
	public static final long POTION_COOLDOWN_MS = 30000;
	public static final long XP_BOTTLE_COOLDOWN_MS = 20000;
	public static final long FOOD_COOLDOWN_MS = 5000;

	// ---- Thresholds -------------------------------------------------------
	/** Once-per-life regeneration (fix round 3 — the user said Dok
	 * never dies, "bahut regeneration ho raha hai"): Regeneration I
	 * for 15 seconds, at most ONCE in a bot's life. No golden-apple
	 * eating, no splash-healing loop, no running away to heal. */
	public static final int REGEN_ONCE_DURATION_TICKS = 300; // 15 s, level I only
	/** Trigger the once-per-life regeneration below this fraction of max HP. */
	public static final float REGEN_ONCE_BELOW_FRACTION = 0.5f;
	/** Totem in the off hand below this fraction of max HP.
	 * 40% (8 HP at the normal 20 HP) — a totem must already be in the
	 * off hand BEFORE the killing blow lands, not after. At the old
	 * 10% a single mace smash could kill Dok before he ever swapped. */
	public static final float TOTEM_BELOW_FRACTION = 0.40f;
	/** Raise the shield below this fraction of max HP (low-health defence). */
	public static final float SHIELD_LOW_HP_FRACTION = 0.30f;
	/** Shield distance: block a close target inside this range. */
	public static final double SHIELD_BLOCK_RANGE = 3.5;
	/** Crystal PvP: attempt when the target is in this band (blocks). */
	public static final double CRYSTAL_MIN_RANGE = 2.5;
	public static final double CRYSTAL_MAX_RANGE = 8.0;
	/** Crystal/anchor: detonate only once Dok is this far from the blast. */
	public static final double BLAST_SAFE_DIST = 5.0;
	/** Anchor PvP: attempt when the target is in this band (blocks). */
	public static final double ANCHOR_MIN_RANGE = 2.0;
	public static final double ANCHOR_MAX_RANGE = 8.0;
	/** Anchor PvP: only attempt while Dok is above this health fraction. */
	public static final float ANCHOR_MIN_HEALTH_FRACTION = 0.4f;
	/** Ticks to wait between crystal attempts (place → detonate → next). */
	public static final long CRYSTAL_COOLDOWN_MS = 8000;
	/** Ticks to wait between anchor attempts. */
	public static final long ANCHOR_COOLDOWN_MS = 8000;
	/** Eat cooked beef when the hunger bar is below this (max 20). */
	public static final int FOOD_BELOW_HUNGER = 20;
	/** Throw XP bottles when any armour piece is below this durability fraction. */
	public static final float MEND_BELOW_FRACTION = 0.25f;
	/** Arrow speed used for bow leading, blocks per tick. */
	public static final double ARROW_SPEED_BLOCKS_PER_TICK = 3.0;

	// ---- Speed -------------------------------------------------------------
	/** Default bot movement speed (matches KitSpec.BOT_MOVEMENT_SPEED). */
	public static final double BOT_SPEED_DEFAULT = 0.35;
	/** Allowed /dock speed range. */
	public static final double BOT_SPEED_MIN = 0.2;
	public static final double BOT_SPEED_MAX = 0.6;

	// ---- Realism toggles (defaults keep the current feel) ------------------
	/** Chance an attack simply misses (0 = never). */
	public static final double MISS_CHANCE = 0.0;
	/** Chance an attack goes the wrong way (0 = never). */
	public static final double MISTAKE_CHANCE = 0.0;
	/** Chance an axe swing at a blocking target breaks the shield. */
	public static final double SHIELD_BREAK_CHANCE = 0.4;

	public enum Weapon {
		SWORD, AXE, MACE, BOW, CROSSBOW
	}

	// ---- Weapon choice ------------------------------------------------------

	/** Pick the weapon for the current distance (legacy 2-arg form). */
	public static Weapon chooseWeapon(double distance, boolean smashReady) {
		return chooseWeapon(distance, smashReady, false, false);
	}

	/**
	 * Pick the weapon for the current situation.
	 *
	 * @param distance       blocks to the target
	 * @param smashReady     mace smash off cooldown
	 * @param targetBlocking target is currently blocking with a shield
	 * @param crossbowReady  the crossbow is charged and ready to fire
	 */
	public static Weapon chooseWeapon(double distance, boolean smashReady,
			boolean targetBlocking, boolean crossbowReady) {
		if (targetBlocking && distance <= MELEE_RANGE) {
			return Weapon.AXE;
		}
		if (smashReady && distance >= SMASH_MIN_RANGE && distance <= SMASH_MAX_RANGE) {
			return Weapon.MACE;
		}
		if (distance > BOW_CLOSE_RANGE) {
			return crossbowReady ? Weapon.CROSSBOW : Weapon.BOW;
		}
		return Weapon.SWORD;
	}

	/**
	 * Score one weapon for the situation; the highest score wins.
	 * Axe wins vs a blocking target, mace wins in smash range when
	 * ready, ranged weapons win far away and lose point-blank.
	 */
	public static double scoreWeapon(Weapon weapon, double distance,
			boolean smashReady, boolean targetBlocking) {
		switch (weapon) {
			case AXE:
				if (targetBlocking && distance <= MELEE_RANGE) {
					return 100.0;
				}
				return distance <= MELEE_RANGE ? 55.0 : 10.0;
			case MACE:
				if (smashReady && distance >= SMASH_MIN_RANGE && distance <= SMASH_MAX_RANGE) {
					return 90.0;
				}
				return 5.0;
			case BOW:
				return distance > BOW_CLOSE_RANGE ? 70.0 : 5.0;
			case CROSSBOW:
				return distance > BOW_CLOSE_RANGE ? 65.0 : 5.0;
			case SWORD:
			default:
				return distance <= MELEE_RANGE ? 60.0 : 20.0;
		}
	}

	/** Highest-scoring weapon for the situation. */
	public static Weapon chooseWeaponScored(double distance, boolean smashReady,
			boolean targetBlocking) {
		Weapon best = Weapon.SWORD;
		double bestScore = Double.NEGATIVE_INFINITY;
		for (Weapon weapon : Weapon.values()) {
			double score = scoreWeapon(weapon, distance, smashReady, targetBlocking);
			if (score > bestScore) {
				bestScore = score;
				best = weapon;
			}
		}
		return best;
	}

	/**
	 * Weapon for the current PvP mode ({@code /dock mode}). Single-weapon
	 * modes stick to their weapon: sword mode fights with the sword
	 * (bow only to pressure a far target while closing in), axe mode
	 * with the axe, mace mode HOLDS the mace — normal swings on the
	 * ground plus the smash when ready (fix round 3: the old code
	 * returned the SWORD whenever the smash was not ready, i.e. ~99%
	 * of the time, so mace mode looked exactly like sword mode and
	 * the user saw "mace mode not working"). Crystal, anchor and
	 * mixed use the scored choice.
	 */
	public static Weapon chooseWeaponForMode(DockPvpMode.Mode mode, double distance,
			boolean smashReady, boolean targetBlocking, boolean crossbowReady) {
		switch (mode) {
			case SWORD:
				return distance > BOW_RANGE ? Weapon.BOW : Weapon.SWORD;
			case AXE:
				return distance > BOW_RANGE ? Weapon.BOW : Weapon.AXE;
			case MACE:
				// Hold the mace in melee band — a mace player swings
				// it on the ground too; the wind-charge smash (driven
				// by shouldSmash in tickBot) is the bonus, not the
				// only mace use. smashReady is not needed here: the
				// smash trigger runs before this branch anyway.
				return distance > BOW_RANGE ? Weapon.BOW : Weapon.MACE;
			case CRYSTAL:
			case ANCHOR:
			case MIXED:
			default:
				return chooseWeapon(distance, smashReady, targetBlocking, crossbowReady);
		}
	}

	/** True when Dok should raise his shield right now. */
	public static boolean shouldBlock(double distance, boolean targetAttackReady,
			boolean maceThreat, float health, float maxHealth) {
		if (maceThreat) {
			return true;
		}
		if (health < maxHealth * SHIELD_LOW_HP_FRACTION) {
			return true;
		}
		return distance <= SHIELD_BLOCK_RANGE && targetAttackReady;
	}

	/** True when a crystal attempt may start (mode, range, ground, arena, cooldown).
	 * {@code targetNearArena} means within {@code DockArena.BLAST_MARGIN}
	 * (8 blocks) of the protected arena — the same margin DockMod uses
	 * to block crystal use, so the sequence never starts where it
	 * cannot finish. */
	public static boolean shouldAttemptCrystal(DockPvpMode.Mode mode, double distance,
			boolean targetOnGround, boolean targetNearArena, long nowMs, long lastCrystalMs) {
		if (!DockPvpMode.usesCrystal(mode)) {
			return false;
		}
		if (targetNearArena || !targetOnGround) {
			return false;
		}
		return distance >= CRYSTAL_MIN_RANGE && distance <= CRYSTAL_MAX_RANGE
				&& nowMs - lastCrystalMs >= CRYSTAL_COOLDOWN_MS;
	}

	/** True when an anchor attempt may start (mode, range, ground, arena, health, cooldown).
	 * {@code targetNearArena} is the same 8-block blast margin as crystal. */
	public static boolean shouldAttemptAnchor(DockPvpMode.Mode mode, double distance,
			boolean targetOnGround, boolean targetNearArena, float health, float maxHealth,
			boolean inOverworld, long nowMs, long lastAnchorMs) {
		if (!DockPvpMode.usesAnchor(mode)) {
			return false;
		}
		if (targetNearArena || !targetOnGround || !inOverworld) {
			return false;
		}
		if (health < maxHealth * ANCHOR_MIN_HEALTH_FRACTION) {
			return false;
		}
		return distance >= ANCHOR_MIN_RANGE && distance <= ANCHOR_MAX_RANGE
				&& nowMs - lastAnchorMs >= ANCHOR_COOLDOWN_MS;
	}

	/** True when Dok is far enough from the blast to detonate it. */
	public static boolean safeToDetonate(double distToBlast) {
		return distToBlast >= BLAST_SAFE_DIST;
	}

	/** True when Dok should keep backing away from the blast before detonating. */
	public static boolean shouldRetreatFromBlast(double distToBlast) {
		return distToBlast < BLAST_SAFE_DIST;
	}

	/** True when Dok should jump and mace-smash right now. */
	public static boolean shouldSmash(double distance, boolean onGround, long nowMs, long lastSmashMs) {
		return onGround && distance >= SMASH_MIN_RANGE && distance <= SMASH_MAX_RANGE
				&& nowMs - lastSmashMs >= SMASH_COOLDOWN_MS;
	}

	/** True when Dok should jump + hit with sword/axe for a crit (falling hit). */
	public static boolean shouldJumpCrit(double distance, boolean onGround,
			long nowMs, long lastCritMs) {
		return onGround && distance <= MELEE_RANGE
				&& nowMs - lastCritMs >= SMASH_COOLDOWN_MS;
	}

	/** True while a jump-crit started {@code ticksSinceJump} ticks ago can still land. */
	public static boolean jumpCritWindowOpen(int ticksSinceJump, boolean falling) {
		return falling && ticksSinceJump <= JUMP_CRIT_WINDOW_TICKS;
	}

	/** True when Dok should ender-pearl next to his target. */
	public static boolean shouldPearl(double distance, long nowMs, long lastPearlMs) {
		return distance > PEARL_RANGE && nowMs - lastPearlMs >= PEARL_COOLDOWN_MS;
	}

	/** True when a bot that has NOT used its once-per-life regeneration
	 * yet should use it now (hurt below half health). The once-per-life
	 * gate itself lives in DockBot (state.regenUsed); this only decides
	 * the health trigger. */
	public static boolean shouldRegenOnce(float health, float maxHealth) {
		return health < maxHealth * REGEN_ONCE_BELOW_FRACTION;
	}

	/** True when Dok should hold a totem in the off hand instead of a shield. */
	public static boolean shouldHoldTotem(float health, float maxHealth) {
		return health < maxHealth * TOTEM_BELOW_FRACTION;
	}

	/** True when Dok should really eat cooked beef (hungry, not mid-smash). */
	public static boolean shouldEatFood(int hunger, boolean smashing, long nowMs, long lastFoodMs) {
		return hunger < FOOD_BELOW_HUNGER && !smashing && nowMs - lastFoodMs >= FOOD_COOLDOWN_MS;
	}

	/** True when Dok should throw a splash strength/swiftness potion at himself. */
	public static boolean shouldSplashBuff(boolean inFight, boolean effectActive,
			long nowMs, long lastPotionMs) {
		return inFight && !effectActive && nowMs - lastPotionMs >= POTION_COOLDOWN_MS;
	}

	/**
	 * True when a pre-applied buff must be re-applied: the effect is
	 * missing ({@code remainingTicks < 0}) or about to lapse
	 * (fewer than {@link #BUFF_REFRESH_BELOW_TICKS} ticks left).
	 * A full-duration buff (3600 / 6000 ticks) never refreshes.
	 */
	public static boolean shouldRefreshBuff(int remainingTicks) {
		return remainingTicks < BUFF_REFRESH_BELOW_TICKS;
	}


	/** True when Dok should throw XP bottles (Mending) — armour worn down. */
	public static boolean shouldThrowXpBottle(float lowestArmourDurabilityFraction,
			long nowMs, long lastXpMs) {
		return lowestArmourDurabilityFraction < MEND_BELOW_FRACTION
				&& nowMs - lastXpMs >= XP_BOTTLE_COOLDOWN_MS;
	}

	/** True when Dok should use the crossbow instead of the bow at this range. */
	public static boolean shouldUseCrossbow(double distance) {
		return distance > BOW_CLOSE_RANGE;
	}

	/** Strafe direction: +1 or -1, flipping every STRAFE_FLIP_TICKS. */
	public static int strafeDirection(int ageTicks) {
		return ((ageTicks / STRAFE_FLIP_TICKS) % 2 == 0) ? 1 : -1;
	}

	/**
	 * Length of the next strafe burst, ticks: 8–18 (reference:
	 * 8 + random * 11). {@code roll} is any non-negative int, e.g.
	 * {@code random.nextInt(11)}.
	 */
	public static int strafeBurstTicks(int roll) {
		return STRAFE_BURST_MIN_TICKS
				+ Math.floorMod(roll, STRAFE_BURST_MAX_TICKS - STRAFE_BURST_MIN_TICKS + 1);
	}

	/**
	 * Length of the straight-run pause after a strafe burst, ticks:
	 * 4–8. {@code roll} is any non-negative int, e.g.
	 * {@code random.nextInt(5)}.
	 */
	public static int strafePauseTicks(int roll) {
		return STRAFE_PAUSE_MIN_TICKS
				+ Math.floorMod(roll, STRAFE_PAUSE_MAX_TICKS - STRAFE_PAUSE_MIN_TICKS + 1);
	}

	/** True when a finished strafe burst is followed by a pause (30%). */
	public static boolean shouldStrafePause(double roll) {
		return roll < STRAFE_PAUSE_CHANCE;
	}

	/**
	 * Human reaction delay on acquiring a new target, ticks: 2–5
	 * (100–250 ms). {@code roll} is any non-negative int, e.g.
	 * {@code random.nextInt(4)}.
	 */
	public static int reactionDelayTicks(int roll) {
		return REACTION_DELAY_MIN_TICKS
				+ Math.floorMod(roll, REACTION_DELAY_MAX_TICKS - REACTION_DELAY_MIN_TICKS + 1);
	}

	/**
	 * How far above the target's predicted eye position to aim a
	 * thrown ender pearl, so it lobs down near them instead of
	 * thudding into the ground halfway: ~17% of the distance,
	 * clamped to 1–8 blocks (a flat throw at 25 blocks lands ~15
	 * blocks out, so the lob is what actually closes the gap).
	 */
	public static double pearlAimUp(double distance) {
		return Math.min(8.0, Math.max(1.0, distance * 0.17));
	}

	/** True when Dok should sprint (closing a gap, not in melee range). */
	public static boolean shouldSprint(double distance) {
		return distance > 4.0;
	}

	/**
	 * True when an automatic jump (wall / stuck recovery) may fire:
	 * at least {@link #AUTO_JUMP_COOLDOWN_TICKS} ticks since the last
	 * one. Deliberate jumps (mace smash, jump-crit) have their own
	 * cooldowns and do not use this.
	 */
	public static boolean shouldAutoJump(int ticksSinceLastAutoJump) {
		return ticksSinceLastAutoJump >= AUTO_JUMP_COOLDOWN_TICKS;
	}

	/**
	 * True when a melee swing may land right now: the target is in
	 * reach AND the human reaction window after acquiring him has
	 * ended. (Used by DockBot.tryAttack; the reaction gate is the
	 * fix-round-3 human-like delay.)
	 */
	public static boolean canMeleeAttack(double distance, int ageTicks, int reactionUntilTick) {
		return ageTicks >= reactionUntilTick && distance <= MELEE_RANGE;
	}

	/**
	 * Bunny-hop: REMOVED fix round 3. The old code hopped every tick
	 * while sprinting on the ground, so Dok was almost never actually
	 * on the ground — he hovered slightly airborne, and every
	 * onGround gate (mace smash, jump-crit) failed most of the time.
	 * Always false now; the method stays so the removal is testable.
	 */
	public static boolean shouldBunnyHop(boolean sprinting, boolean onGround, boolean smashing) {
		return false;
	}

	// ---- Targeting -----------------------------------------------------------

	/**
	 * Score a candidate target: nearer is better, the last attacker
	 * (revenge) gets a big bonus so Dok prefers whoever hit him last.
	 */
	public static double targetScore(double distance, boolean isLastAttacker) {
		double score = -distance;
		if (isLastAttacker) {
			score += 100.0;
		}
		return score;
	}

	/** True when the current target is gone and Dok must retarget. */
	public static boolean shouldRetarget(boolean targetAlive, double targetDistance) {
		return !targetAlive || targetDistance > TARGET_RANGE;
	}

	// ---- Bow prediction -------------------------------------------------------

	/** Ticks an arrow needs to cover {@code distance} blocks. */
	public static double leadTicks(double distance) {
		return distance / ARROW_SPEED_BLOCKS_PER_TICK;
	}

	/**
	 * Predicted position of a moving target after {@code ticks} ticks,
	 * from its current position and velocity. Returns {x, y, z}.
	 */
	public static double[] predictPosition(double px, double py, double pz,
			double vx, double vy, double vz, double ticks) {
		return predictPosition(px, py, pz, vx, vy, vz, ticks, new double[3]);
	}

	/**
	 * Same prediction, written into a caller-owned scratch array so
	 * the per-tick aim math allocates nothing (50 bots x 20 ticks
	 * a second would otherwise throw away 1,000 arrays a second).
	 */
	public static double[] predictPosition(double px, double py, double pz,
			double vx, double vy, double vz, double ticks, double[] out) {
		out[0] = px + vx * ticks;
		out[1] = py + vy * ticks;
		out[2] = pz + vz * ticks;
		return out;
	}

	// ---- Navigation ------------------------------------------------------------

	/** True when Dok barely moved while trying to move — he is stuck. */
	public static boolean isStuck(double movedBlocks, int ticksTrying) {
		return ticksTrying >= STUCK_TICKS && movedBlocks < STUCK_MOVE_EPSILON;
	}

	/** True when Dok should swim up / push out of water. */
	public static boolean shouldSwimUp(boolean inWater) {
		return inWater;
	}

	/** True when Dok is stuck inside a cobweb and must break out. */
	public static boolean shouldEscapeCobweb(boolean inCobweb, int ticksStuck) {
		return inCobweb && ticksStuck >= STUCK_TICKS;
	}

	/**
	 * One smooth-turn step: move {@code currentYaw} toward
	 * {@code targetYaw} by at most {@code maxStepDegrees}. Result is a
	 * yaw in degrees, normalised to [-180, 180).
	 */
	public static double turnYaw(double currentYaw, double targetYaw, double maxStepDegrees) {
		double diff = normaliseAngle(targetYaw - currentYaw);
		if (diff > maxStepDegrees) {
			diff = maxStepDegrees;
		} else if (diff < -maxStepDegrees) {
			diff = -maxStepDegrees;
		}
		return normaliseAngle(currentYaw + diff);
	}

	/**
	 * One smooth-pitch step: move {@code currentPitch} toward
	 * {@code targetPitch} by at most {@code maxStepDegrees}. Pitch
	 * does not wrap, so the delta is clamped directly and the result
	 * is clamped to [-90, 90].
	 */
	public static double turnPitch(double currentPitch, double targetPitch, double maxStepDegrees) {
		double diff = targetPitch - currentPitch;
		if (diff > maxStepDegrees) {
			diff = maxStepDegrees;
		} else if (diff < -maxStepDegrees) {
			diff = -maxStepDegrees;
		}
		return Math.min(90.0, Math.max(-90.0, currentPitch + diff));
	}

	/** Normalise an angle to [-180, 180). */
	public static double normaliseAngle(double angle) {
		angle %= 360.0;
		if (angle >= 180.0) {
			angle -= 360.0;
		} else if (angle < -180.0) {
			angle += 360.0;
		}
		return angle;
	}

	/** Yaw (degrees) from one position toward another, on the XZ plane. */
	public static double yawTo(double fromX, double fromZ, double toX, double toZ) {
		return Math.toDegrees(Math.atan2(-(toX - fromX), toZ - fromZ));
	}

	// ---- Defence prediction ------------------------------------------------------

	/**
	 * True when Dok should raise his shield: the target is holding a
	 * mace and is falling toward him / above him (a smash winding up).
	 */
	public static boolean shouldBlockMace(boolean targetHoldingMace,
			boolean targetFalling, boolean targetAbove) {
		return targetHoldingMace && (targetFalling || targetAbove);
	}

	/** True when the target is blocking with a shield right now. */
	public static boolean targetIsBlocking(boolean targetUsingShield) {
		return targetUsingShield;
	}

	// ---- Realism toggles ----------------------------------------------------------

	/** Roll a 0.0–1.0 random value against the miss chance. */
	public static boolean shouldMiss(double roll) {
		return roll < MISS_CHANCE;
	}

	/** Roll a 0.0–1.0 random value against the mistake chance. */
	public static boolean shouldMistake(double roll) {
		return roll < MISTAKE_CHANCE;
	}

	/** Roll a 0.0–1.0 random value against the shield-break chance.
	 * NOTE (fix round 3, R3): weapon SELECTION no longer rolls this
	 * — the old per-tick roll flipped the held weapon sword↔axe and
	 * every switch zeroed the attack cooldown, so the axe never
	 * landed a hit. The toggle stays for future shield-break tuning. */
	public static boolean shouldShieldBreak(double roll) {
		return roll < SHIELD_BREAK_CHANCE;
	}

	// ---- Speed / wander ------------------------------------------------------------

	/** True when a /dock speed value is inside the allowed range. */
	public static boolean isValidSpeed(double speed) {
		return speed >= BOT_SPEED_MIN && speed <= BOT_SPEED_MAX;
	}

	/** True when it is time to pick a new idle wander destination. */
	public static boolean shouldPickWanderTarget(int ticksSincePick) {
		return ticksSincePick >= WANDER_PICK_TICKS;
	}
}
