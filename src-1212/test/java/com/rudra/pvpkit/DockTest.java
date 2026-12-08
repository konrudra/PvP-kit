package com.rudra.pvpkit;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * Plain-Java unit tests for the parts of the mod that do not need a
 * running game: the kit spec data and the cooldown logic.
 *
 * <p>Run with: {@code java -cp classes com.rudra.pvpkit.DockTest}
 * (compiled by manual-build.sh). Exits non-zero on the first failure.</p>
 */
public final class DockTest {
	private static int checks = 0;

	private static void check(boolean cond, String what) {
		checks++;
		if (!cond) {
			throw new AssertionError("FAIL: " + what);
		}
		System.out.println("ok - " + what);
	}

	public static void main(String[] args) {
		// Kit spec: sword, axe, mace, bow, shield, 4 armour pieces, consumables.
		Set<String> items = new HashSet<>();
		for (KitSpec.Entry e : KitSpec.KIT) {
			items.add(e.itemId());
			check(e.count() > 0, "kit entry has a count: " + e.itemId());
			for (KitSpec.Enchant ench : e.enchants()) {
				check(ench.level() >= 1 && ench.level() <= 5,
						"enchant level 1-5: " + ench.id() + " " + ench.level());
			}
		}
		check(items.contains("minecraft:netherite_sword"), "kit has netherite sword");
		check(items.contains("minecraft:netherite_axe"), "kit has netherite axe");
		check(items.contains("minecraft:mace"), "kit has mace");
		check(items.contains("minecraft:bow"), "kit has bow");
		check(items.contains("minecraft:crossbow"), "kit has crossbow");
		check(items.contains("minecraft:shield"), "kit has shield");
		check(items.contains("minecraft:netherite_helmet"), "kit has helmet");
		check(items.contains("minecraft:netherite_chestplate"), "kit has chestplate");
		check(items.contains("minecraft:netherite_leggings"), "kit has leggings");
		check(items.contains("minecraft:netherite_boots"), "kit has boots");
		check(countOf("minecraft:ender_pearl") == 64, "kit has 64 ender pearls");
		check(countOf("minecraft:golden_apple") == 64, "kit has 64 golden apples");
		check(items.contains("minecraft:enchanted_golden_apple"), "kit has enchanted golden apple");
		check(countOf("minecraft:totem_of_undying") == 4, "kit has 4 totems");
		check(countOf("minecraft:wind_charge") == 64, "kit has 64 wind charges");
		check(countOf("minecraft:cooked_beef") == 64, "kit has 64 steak");
		check(countOf("minecraft:arrow") == 64, "kit has 64 arrows");
		check(items.contains("minecraft:cobblestone"), "kit has cobblestone");
		check(items.contains("minecraft:water_bucket"), "kit has water bucket");

		// Sword: Sharpness V, Fire Aspect II, Unbreaking III, Mending, Sweeping Edge III.
		KitSpec.Entry sword = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:netherite_sword")).findFirst().orElseThrow();
		check(hasEnchant(sword, "minecraft:sharpness", 5), "sword Sharpness V");
		check(hasEnchant(sword, "minecraft:fire_aspect", 2), "sword Fire Aspect II");
		check(hasEnchant(sword, "minecraft:unbreaking", 3), "sword Unbreaking III");
		check(hasEnchant(sword, "minecraft:mending", 1), "sword Mending");
		check(hasEnchant(sword, "minecraft:sweeping_edge", 3), "sword Sweeping Edge III");

		// Axe: Sharpness V + Efficiency V. Mace: Density V + Wind Burst I.
		KitSpec.Entry axe = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:netherite_axe")).findFirst().orElseThrow();
		check(hasEnchant(axe, "minecraft:efficiency", 5), "axe Efficiency V");
		KitSpec.Entry mace = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:mace")).findFirst().orElseThrow();
		check(hasEnchant(mace, "minecraft:density", 5), "mace Density V");
		check(hasEnchant(mace, "minecraft:wind_burst", 1), "mace Wind Burst I");

		// Bow: Power V, Infinity, Flame, Punch II.
		KitSpec.Entry bow = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:bow")).findFirst().orElseThrow();
		check(hasEnchant(bow, "minecraft:flame", 1), "bow Flame");
		check(hasEnchant(bow, "minecraft:infinity", 1), "bow Infinity");

		// Armour: helmet Respiration III, boots Feather Falling IV, chestplate Thorns III.
		KitSpec.Entry helmet = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:netherite_helmet")).findFirst().orElseThrow();
		check(hasEnchant(helmet, "minecraft:respiration", 3), "helmet Respiration III");
		KitSpec.Entry boots = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:netherite_boots")).findFirst().orElseThrow();
		check(hasEnchant(boots, "minecraft:feather_falling", 4), "boots Feather Falling IV");
		KitSpec.Entry chest = KitSpec.KIT.stream()
				.filter(e -> e.itemId().equals("minecraft:netherite_chestplate")).findFirst().orElseThrow();
		check(hasEnchant(chest, "minecraft:protection", 4), "chestplate Protection IV");
		check(hasEnchant(chest, "minecraft:thorns", 3), "chestplate Thorns III");

		// Splash potions: 9 Strength II, 8 Speed II, 3 Instant Health II.
		check(KitSpec.SPLASH_POTIONS.size() == 3, "kit has 3 splash potion types");
		check(countOfSplash("minecraft:strong_strength") == 9, "9 splash Strength II");
		check(countOfSplash("minecraft:strong_swiftness") == 8, "8 splash Speed II");
		check(countOfSplash("minecraft:strong_healing") == 3, "3 splash Instant Health II");

		// Cooldown: 10 seconds.
		check(KitSpec.COOLDOWN_SECONDS == 10, "cooldown is 10s");
		check(DockCooldown.canUse(0, 0), "kit usable at start");
		check(!DockCooldown.canUse(1000, 5000), "kit blocked 4s after use");
		check(DockCooldown.canUse(1000, 11000), "kit usable again after 10s");
		check(DockCooldown.secondsLeft(1000, 5000) == 6, "6s left after 4s");
		check(DockCooldown.secondsLeft(1000, 11000) == 0, "0s left after cooldown");

		// Bot stats.
		check(KitSpec.BOT_MAX_HEALTH == 20.0f, "Dok has 20 HP (10 hearts, normal player health)");
		check(KitSpec.BOT_MOVEMENT_SPEED > 0.23, "Dok is faster than a husk");
		check(KitSpec.BOT_ATTACK_DAMAGE > 5.0, "Dok hits harder than a husk");
		check(DockBot.BOT_NAME.equals("Dok"), "bot is named Dok");

		// DockBrain — pro fight decisions (v2).
		check(DockBrain.chooseWeapon(20.0, true) == DockBrain.Weapon.BOW, "bow at long range");
		check(DockBrain.chooseWeapon(5.0, true) == DockBrain.Weapon.MACE, "mace when smash ready");
		check(DockBrain.chooseWeapon(5.0, false) == DockBrain.Weapon.SWORD, "sword up close, no smash");
		check(DockBrain.chooseWeapon(2.0, false) == DockBrain.Weapon.SWORD, "sword in melee range");
		check(DockBrain.shouldSmash(5.0, true, 10000, 0), "smash when in range and on ground");
		check(!DockBrain.shouldSmash(5.0, false, 10000, 0), "no smash mid-air");
		check(!DockBrain.shouldSmash(20.0, true, 10000, 0), "no smash out of range");
		check(!DockBrain.shouldSmash(5.0, true, 12000, 10000), "smash on cooldown");
		check(DockBrain.shouldPearl(25.0, 10000, 0), "pearl when far away");
		check(!DockBrain.shouldPearl(10.0, 10000, 0), "no pearl when close");
		check(!DockBrain.shouldPearl(25.0, 12000, 10000), "pearl on cooldown");
		check(DockBrain.shouldHeal(5.0f, 20.0f, 20000, 0), "heal below 30% HP");
		check(!DockBrain.shouldHeal(10.0f, 20.0f, 20000, 0), "no heal above 30% HP");
		check(!DockBrain.shouldHeal(5.0f, 20.0f, 25000, 20000), "heal on cooldown");
		check(DockBrain.shouldHoldTotem(5.0f, 20.0f), "totem below 40% HP");
		check(DockBrain.shouldHoldTotem(7.0f, 20.0f), "totem at 35% HP");
		check(!DockBrain.shouldHoldTotem(8.0f, 20.0f), "no totem at exactly 40% HP");
		check(!DockBrain.shouldHoldTotem(15.0f, 20.0f), "no totem above 40% HP");
		check(DockBrain.strafeDirection(0) == 1, "strafe +1 at start");
		check(DockBrain.strafeDirection(29) == 1, "strafe still +1 before flip");
		check(DockBrain.strafeDirection(30) == -1, "strafe flips after 30 ticks");
		check(DockBrain.strafeDirection(60) == 1, "strafe flips back after 60 ticks");
		check(DockBrain.shouldSprint(10.0), "sprint to close a gap");
		check(!DockBrain.shouldSprint(3.0), "no sprint in melee range");

		// v2 features: multi-spawn cap, colosseum arena, diamond shop.
		check(DockCommands.MAX_SPAWN == 50, "max 50 bots per /dock spawn");
		// New ~110x90 colosseum (ported from the v2.0.1 reference tree):
		// floor 56x46, wall 6 high, 5 red seating tiers. NOTE: the
		// reference tree's own DockTest still checks the older
		// intermediate values (34/26/3) — those contradict its own
		// DockArena (28/23/5), so the checks here use the arena's
		// actual constants.
		check(DockArena.FLOOR_RX == 28, "arena floor 28 half-length (56 across)");
		check(DockArena.FLOOR_RZ == 23, "arena floor 23 half-width (46 across)");
		check(DockArena.WALL_HEIGHT == 6, "arena wall 6 high");
		check(DockArena.SEAT_TIERS == 8, "arena has 8 seating tiers");
		check(DockArena.OUTER_RX == 55, "arena outer 55 half-length (110 across)");
		check(DockArena.OUTER_RZ == 45, "arena outer 45 half-width (90 across)");
		check(DockShop.SHOP_NAME.equals("Dok Shop"), "shopkeeper named Dok Shop");
		check(countOf("minecraft:elytra") == 1, "elytra in kit (player only, Dok never flies)");


		// v2.0.1 rebuild: mass spawn 50, new arena, fight brain v3.
		check(DockCommands.MAX_SPAWN == 50, "max 50 bots per /dock spawn");
		check(DockBot.MAX_BOTS == 50, "max 50 living bots");
		check(DockBot.SPAWNS_PER_TICK == 2, "spawn stagger 2 per tick");
		check(items.contains("minecraft:crossbow"), "kit has crossbow");
		check(countOf("minecraft:cobweb") == 16, "kit has 16 cobwebs");
		check(countOf("minecraft:experience_bottle") == 16, "kit has 16 XP bottles");
		check(DockArena.SEAT_BAND == 0.12, "arena seat band 0.12");
		check(DockArena.PROT_RX == 66, "arena protection 66 half-length");
		check(DockArena.PROT_RZ == 53, "arena protection 53 half-width");
		check(DockArena.ARENA_TOP == 14, "arena protection 14 high");
		check(DockArena.PILLARS == 8, "arena has 8 torch pillars");
		check(DockBrain.chooseWeapon(3.0, false, true, false) == DockBrain.Weapon.AXE, "axe vs blocking target");
		check(DockBrain.chooseWeapon(20.0, false, false, true) == DockBrain.Weapon.CROSSBOW, "crossbow charged at range");
		check(DockBrain.chooseWeapon(20.0, false, false, false) == DockBrain.Weapon.BOW, "bow at range, crossbow not ready");
		check(DockBrain.chooseWeapon(5.0, false, false, false) == DockBrain.Weapon.SWORD, "sword in melee band");
		check(DockBrain.chooseWeaponScored(3.0, false, true) == DockBrain.Weapon.AXE, "scored axe wins vs blocker");
		check(DockBrain.scoreWeapon(DockBrain.Weapon.AXE, 3.0, false, true) == 100.0, "axe scores 100 vs blocker");
		check(DockBrain.shouldUseCrossbow(20.0), "crossbow beyond 10 blocks");
		check(!DockBrain.shouldUseCrossbow(5.0), "no crossbow in melee band");
		check(DockBrain.shouldJumpCrit(3.0, true, 10000, 0), "jump crit in melee range");
		check(!DockBrain.shouldJumpCrit(3.0, false, 10000, 0), "no jump crit mid-air");
		check(DockBrain.jumpCritWindowOpen(3, true), "crit window open while falling");
		check(!DockBrain.jumpCritWindowOpen(7, true), "crit window closed after 6 ticks");
		check(!DockBrain.jumpCritWindowOpen(3, false), "crit window needs falling");
		check(DockBrain.shouldEatFood(10, false, 10000, 0), "eat when hungry");
		check(!DockBrain.shouldEatFood(10, true, 10000, 0), "no eat mid-smash");
		check(!DockBrain.shouldEatFood(20, false, 10000, 0), "no eat when full");
		check(DockBrain.shouldSplashBuff(true, false, 40000, 0), "splash buff in fight");
		check(!DockBrain.shouldSplashBuff(true, true, 40000, 0), "no buff when active");
		check(DockBrain.shouldSplashHeal(5.0f, 20.0f, false, 40000, 0), "splash heal when hurt");
		check(DockBrain.shouldThrowXpBottle(0.2f, 30000, 0), "XP bottles when armour worn");
		check(!DockBrain.shouldThrowXpBottle(0.5f, 30000, 0), "no XP bottles when armour fine");
		check(DockBrain.shouldPlaceCobweb(5.0, true, 20000, 0), "cobweb on fleeing target");
		check(!DockBrain.shouldPlaceCobweb(10.0, true, 20000, 0), "no cobweb out of range");
		check(DockBrain.targetScore(10.0, true) > DockBrain.targetScore(2.0, false), "revenge beats distance");
		check(DockBrain.shouldRetarget(false, 5.0), "retarget when target dead");
		check(DockBrain.shouldRetarget(true, 60.0), "retarget when target out of range");
		check(!DockBrain.shouldRetarget(true, 5.0), "keep live close target");
		check(Math.abs(DockBrain.leadTicks(30.0) - 10.0) < 0.001, "arrow lead 30 blocks = 10 ticks");
		double[] predicted = DockBrain.predictPosition(0, 0, 0, 1, 0, 2, 10);
		check(predicted[0] == 10.0 && predicted[2] == 20.0, "predicted position leads velocity");
		check(DockBrain.isStuck(0.05, 25), "stuck when barely moved");
		check(!DockBrain.isStuck(1.0, 25), "not stuck when moving");
		check(DockBrain.shouldSwimUp(true), "swim up in water");
		check(DockBrain.shouldEscapeCobweb(true, 25), "escape cobweb when stuck");
		check(Math.abs(DockBrain.turnYaw(0, 90, 25) - 25.0) < 0.001, "turn steps at most 25 degrees");
		check(Math.abs(DockBrain.normaliseAngle(270) - (-90.0)) < 0.001, "angle normalised to [-180,180)");
		check(Math.abs(DockBrain.yawTo(0, 0, 0, 1) - 0.0) < 0.001, "yaw south is 0");
		check(DockBrain.shouldBlockMace(true, true, false), "block when mace falling");
		check(!DockBrain.shouldBlockMace(false, true, false), "no block without mace");
		check(DockBrain.targetIsBlocking(true), "target blocking detected");
		check(!DockBrain.shouldMiss(0.5), "miss chance 0 never misses");
		check(!DockBrain.shouldMistake(0.5), "mistake chance 0 never mistakes");
		check(DockBrain.shouldShieldBreak(0.3), "shield break rolls under 0.4");
		check(!DockBrain.shouldShieldBreak(0.5), "shield break fails over 0.4");
		check(DockBrain.isValidSpeed(0.35), "default speed valid");
		check(!DockBrain.isValidSpeed(0.9), "speed above 0.6 invalid");
		check(DockBrain.shouldPickWanderTarget(120), "pick wander target after 100 ticks");
		check(!DockBrain.shouldPickWanderTarget(50), "no wander pick before 100 ticks");
		check(DockBrain.shouldBunnyHop(true, true, false), "bunny hop sprinting on ground");
		check(!DockBrain.shouldBunnyHop(true, true, true), "no bunny hop mid-smash");

		// Fix round 2: PvP modes, shield/totem automation, crystal/anchor gates.
		check(DockPvpMode.parse("crystal") == DockPvpMode.Mode.CRYSTAL, "parse crystal mode");
		check(DockPvpMode.parse("MACE") == DockPvpMode.Mode.MACE, "parse mace mode (case-insensitive)");
		check(DockPvpMode.parse("all") == DockPvpMode.Mode.MIXED, "parse all as mixed");
		check(DockPvpMode.parse("sword") == DockPvpMode.Mode.SWORD, "parse sword mode");
		check(DockPvpMode.parse("axe") == DockPvpMode.Mode.AXE, "parse axe mode");
		check(DockPvpMode.parse("anchor") == DockPvpMode.Mode.ANCHOR, "parse anchor mode");
		check(DockPvpMode.parse("nope") == null, "unknown mode parses to null");
		check(DockPvpMode.DEFAULT == DockPvpMode.Mode.MIXED, "default mode is mixed");
		check(!DockPvpMode.displayName(DockPvpMode.Mode.CRYSTAL).isEmpty(), "mode display name");
		check(!DockPvpMode.description(DockPvpMode.Mode.CRYSTAL).isEmpty(), "mode description");
		check(DockPvpMode.usesCrystal(DockPvpMode.Mode.CRYSTAL), "crystal mode uses crystal");
		check(DockPvpMode.usesCrystal(DockPvpMode.Mode.MIXED), "mixed mode uses crystal");
		check(!DockPvpMode.usesCrystal(DockPvpMode.Mode.SWORD), "sword mode never uses crystal");
		check(DockPvpMode.usesAnchor(DockPvpMode.Mode.ANCHOR), "anchor mode uses anchor");
		check(!DockPvpMode.usesAnchor(DockPvpMode.Mode.MACE), "mace mode never uses anchor");
		check(DockPvpMode.isSingleWeapon(DockPvpMode.Mode.SWORD), "sword is a single-weapon mode");
		check(!DockPvpMode.isSingleWeapon(DockPvpMode.Mode.MIXED), "mixed is not single-weapon");
		check(DockBrain.chooseWeaponForMode(DockPvpMode.Mode.SWORD, 2.0, false, false, false)
				== DockBrain.Weapon.SWORD, "sword mode fights with the sword");
		check(DockBrain.chooseWeaponForMode(DockPvpMode.Mode.SWORD, 20.0, false, false, false)
				== DockBrain.Weapon.BOW, "sword mode bows at long range");
		check(DockBrain.chooseWeaponForMode(DockPvpMode.Mode.AXE, 2.0, false, true, false)
				== DockBrain.Weapon.AXE, "axe mode fights with the axe");
		check(DockBrain.chooseWeaponForMode(DockPvpMode.Mode.MACE, 5.0, true, false, false)
				== DockBrain.Weapon.MACE, "mace mode smashes when ready");
		check(DockBrain.chooseWeaponForMode(DockPvpMode.Mode.MACE, 5.0, false, false, false)
				== DockBrain.Weapon.SWORD, "mace mode follows up with the sword");
		check(DockBrain.chooseWeaponForMode(DockPvpMode.Mode.MIXED, 20.0, false, false, true)
				== DockBrain.Weapon.CROSSBOW, "mixed mode scores weapons");
		check(DockBrain.shouldBlock(2.0, true, false, 20.0f, 20.0f), "block close + attack ready");
		check(!DockBrain.shouldBlock(10.0, false, false, 20.0f, 20.0f), "no block far away, safe");
		check(DockBrain.shouldBlock(10.0, false, true, 20.0f, 20.0f), "block on mace threat at any range");
		check(DockBrain.shouldBlock(10.0, false, false, 5.0f, 20.0f), "block when low on HP");
		check(DockBrain.shouldAttemptCrystal(DockPvpMode.Mode.CRYSTAL, 5.0, true, false, 20000, 0),
				"crystal attempt in range, outside arena");
		check(!DockBrain.shouldAttemptCrystal(DockPvpMode.Mode.CRYSTAL, 5.0, true, true, 20000, 0),
				"no crystal inside the arena");
		check(!DockBrain.shouldAttemptCrystal(DockPvpMode.Mode.SWORD, 5.0, true, false, 20000, 0),
				"no crystal in sword mode");
		check(!DockBrain.shouldAttemptCrystal(DockPvpMode.Mode.CRYSTAL, 20.0, true, false, 20000, 0),
				"no crystal out of range");
		check(!DockBrain.shouldAttemptCrystal(DockPvpMode.Mode.CRYSTAL, 5.0, false, false, 20000, 0),
				"no crystal when target is airborne");
		check(!DockBrain.shouldAttemptCrystal(DockPvpMode.Mode.CRYSTAL, 5.0, true, false, 22000, 20000),
				"crystal on cooldown");
		check(DockBrain.shouldAttemptAnchor(DockPvpMode.Mode.ANCHOR, 5.0, true, false,
				20.0f, 20.0f, true, 20000, 0), "anchor attempt in range, overworld, healthy");
		check(!DockBrain.shouldAttemptAnchor(DockPvpMode.Mode.ANCHOR, 5.0, true, false,
				5.0f, 20.0f, true, 20000, 0), "no anchor when low on HP");
		check(!DockBrain.shouldAttemptAnchor(DockPvpMode.Mode.ANCHOR, 5.0, true, false,
				20.0f, 20.0f, false, 20000, 0), "no anchor outside the overworld");
		check(!DockBrain.shouldAttemptAnchor(DockPvpMode.Mode.ANCHOR, 5.0, true, true,
				20.0f, 20.0f, true, 20000, 0), "no anchor inside the arena");
		check(!DockBrain.shouldAttemptAnchor(DockPvpMode.Mode.MACE, 5.0, true, false,
				20.0f, 20.0f, true, 20000, 0), "no anchor in mace mode");
		check(DockBrain.safeToDetonate(6.0), "safe to detonate at 6 blocks");
		check(!DockBrain.safeToDetonate(3.0), "not safe to detonate at 3 blocks");
		check(DockBrain.shouldRetreatFromBlast(3.0), "retreat from blast at 3 blocks");
		check(!DockBrain.shouldRetreatFromBlast(6.0), "no retreat at 6 blocks");
		check(countOfMode(DockPvpMode.Mode.CRYSTAL, "minecraft:obsidian") == 64,
				"crystal kit has 64 obsidian");
		check(countOfMode(DockPvpMode.Mode.CRYSTAL, "minecraft:end_crystal") == 64,
				"crystal kit has 64 end crystals");
		check(countOfMode(DockPvpMode.Mode.ANCHOR, "minecraft:respawn_anchor") == 16,
				"anchor kit has 16 anchors");
		check(countOfMode(DockPvpMode.Mode.ANCHOR, "minecraft:glowstone") == 64,
				"anchor kit has 64 glowstone");
		check(countOfMode(DockPvpMode.Mode.MIXED, "minecraft:obsidian") == 16,
				"mixed kit carries some obsidian");
		check(countOfRefill("minecraft:ender_pearl") == 64, "refill tops pearls to 64");
		check(countOfRefill("minecraft:totem_of_undying") == 4, "refill tops totems to 4");
		System.out.println("All " + checks + " Dok tests passed.");
	}

	private static boolean hasEnchant(KitSpec.Entry e, String id, int level) {
		return e.enchants().stream().anyMatch(x -> x.id().equals(id) && x.level() == level);
	}

	private static int countOf(String itemId) {
		return KitSpec.KIT.stream().filter(e -> e.itemId().equals(itemId))
				.mapToInt(KitSpec.Entry::count).sum();
	}

	private static int countOfSplash(String potionId) {
		return KitSpec.SPLASH_POTIONS.stream().filter(e -> e.itemId().equals(potionId))
				.mapToInt(KitSpec.Entry::count).sum();
	}

	private static int countOfMode(DockPvpMode.Mode mode, String itemId) {
		return KitSpec.MODE_KIT_EXTRAS.getOrDefault(mode, List.of()).stream()
				.filter(e -> e.itemId().equals(itemId))
				.mapToInt(KitSpec.Entry::count).sum();
	}

	private static int countOfRefill(String itemId) {
		return KitSpec.REFILLABLE.stream().filter(e -> e.itemId().equals(itemId))
				.mapToInt(KitSpec.Entry::count).sum();
	}
}
