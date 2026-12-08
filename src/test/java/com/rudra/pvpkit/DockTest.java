package com.rudra.pvpkit;

import java.util.HashSet;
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
		check(!items.contains("minecraft:crossbow"), "kit has no crossbow (removed in v1.0.0 update)");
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
		check(KitSpec.BOT_MAX_HEALTH == 80.0f, "Dock has 80 HP (40 hearts)");
		check(KitSpec.BOT_MOVEMENT_SPEED > 0.23, "Dock is faster than a husk");
		check(KitSpec.BOT_ATTACK_DAMAGE > 5.0, "Dock hits harder than a husk");
		check(DockBot.BOT_NAME.equals("Dock"), "bot is named Dock");

		System.out.println("All " + checks + " Dock tests passed.");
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
}
