package com.rudra.pvpkit;

import net.minecraft.entity.EntityType;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.item.Items;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.Vec3d;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;
import net.minecraft.village.VillagerData;
import net.minecraft.village.VillagerProfession;
import net.minecraft.village.VillagerType;

/**
 * /dock shop — summons the diamond shopkeeper.
 *
 * <p>A villager named "Dok Shop" who stands still (AI disabled) and
 * always has stock: every trade has effectively unlimited uses, so he
 * never runs out and never needs restocking. Everything is priced in
 * diamonds. There is deliberately <b>no</b> trade that gives diamonds —
 * no free diamonds, you have to earn them.</p>
 */
import net.minecraft.enchantment.Enchantment;
import net.minecraft.item.Item;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;

public final class DockShop {
	private DockShop() {
	}

	public static final String SHOP_NAME = "Dok Shop";

	/** Summon the shopkeeper next to the player. */
	public static VillagerEntity summon(ServerPlayerEntity player) {
		ServerWorld world = player.getEntityWorld();
		VillagerEntity shop = new VillagerEntity(EntityType.VILLAGER, world);
		Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
		BlockPos hall = DockArena.shopSpot();
		if (hall != null) {
			// Trading hall: stand at the shop spot inside the hall.
			shop.refreshPositionAndAngles(hall.getX() - 1.0, hall.getY() + 1.0, hall.getZ(),
					player.getYaw(), 0.0f);
		} else {
			shop.refreshPositionAndAngles(pos.x + 2.0, pos.y, pos.z, player.getYaw(), 0.0f);
		}
		shop.setCustomName(Text.literal("§b§l" + SHOP_NAME));
		shop.setCustomNameVisible(true);
		shop.setPersistent();
		shop.setAiDisabled(true);
		shop.setVillagerData(new VillagerData(villagerType(world, VillagerType.PLAINS),
				villagerProfession(world, VillagerProfession.TOOLSMITH), 5));

		TradeOfferList offers = new TradeOfferList();
		addOffer(offers, new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.ENDER_PEARL, 16));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.GOLDEN_APPLE, 16));
		addOffer(offers, new ItemStack(Items.DIAMOND, 8), new ItemStack(Items.TOTEM_OF_UNDYING, 1));
		addOffer(offers, new ItemStack(Items.DIAMOND, 4), new ItemStack(Items.WIND_CHARGE, 16));
		addOffer(offers, new ItemStack(Items.DIAMOND, 3), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.ARROW, 64));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.COOKED_BEEF, 64));
		addOffer(offers, new ItemStack(Items.DIAMOND, 2),
				PvpKit.splashPotion(world, "minecraft:strong_strength", 3));
		addOffer(offers, new ItemStack(Items.DIAMOND, 2),
				PvpKit.splashPotion(world, "minecraft:strong_swiftness", 3));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.COBBLESTONE, 64));
		addOffer(offers, new ItemStack(Items.DIAMOND, 5), new ItemStack(Items.NETHERITE_INGOT, 1));
		// Full PvP stock — every weapon, armour piece and consumable
		// a PvP player needs. All for diamonds, always stocked.
		addOffer(offers, new ItemStack(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_SWORD, 1, new String[][] {{"minecraft:sharpness", "5"}, {"minecraft:fire_aspect", "2"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 8), enchanted(world, Items.NETHERITE_AXE, 1, new String[][] {{"minecraft:sharpness", "5"}, {"minecraft:efficiency", "5"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 12), enchanted(world, Items.MACE, 1, new String[][] {{"minecraft:density", "5"}, {"minecraft:wind_burst", "1"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 8), enchanted(world, Items.BOW, 1, new String[][] {{"minecraft:power", "5"}, {"minecraft:infinity", "1"}, {"minecraft:flame", "1"}, {"minecraft:punch", "2"}, {"minecraft:unbreaking", "3"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 8), enchanted(world, Items.CROSSBOW, 1, new String[][] {{"minecraft:multishot", "1"}, {"minecraft:quick_charge", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 12), enchanted(world, Items.TRIDENT, 1, new String[][] {{"minecraft:loyalty", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 12), enchanted(world, Items.TRIDENT, 1, new String[][] {{"minecraft:channeling", "1"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_HELMET, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:respiration", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 12), enchanted(world, Items.NETHERITE_CHESTPLATE, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:thorns", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_LEGGINGS, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_BOOTS, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:feather_falling", "4"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 4), enchanted(world, Items.SHIELD, 1, new String[][] {{"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 10), enchanted(world, Items.ELYTRA, 1, new String[][] {{"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.FIREWORK_ROCKET, 64));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.WATER_BUCKET, 1));
		addOffer(offers, new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.LAVA_BUCKET, 1));
		addOffer(offers, new ItemStack(Items.DIAMOND, 2), new ItemStack(Items.OBSIDIAN, 16));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.OAK_PLANKS, 64));
		addOffer(offers, new ItemStack(Items.DIAMOND, 1), new ItemStack(Items.GOLDEN_CARROT, 64));
		addOffer(offers, new ItemStack(Items.DIAMOND, 2), PvpKit.splashPotion(world, "minecraft:strong_healing", 3));
		shop.setOffers(offers);

		world.spawnEntity(shop);
		summonDiamondVillager(player, world);
		player.sendMessage(Text.literal(
				"§b§lDok Shop §r§a— the shopkeepers are here! Right-click the item shopkeeper to trade, or Diamond Dok for unlimited diamonds (1 dirt = 64 diamonds)."), false);
		DockMod.LOGGER.info("[Dok] Summoned shopkeeper for {}", player.getName().getString());
		return shop;
	}

	private static RegistryEntry<VillagerType> villagerType(ServerWorld world, RegistryKey<VillagerType> key) {
		Registry<VillagerType> registry = world.getRegistryManager().getOrThrow(RegistryKeys.VILLAGER_TYPE);
		VillagerType value = registry.get(key);
		if (value == null) {
			throw new IllegalStateException("Unknown villager type: " + key);
		}
		return registry.getEntry(value);
	}

	private static RegistryEntry<VillagerProfession> villagerProfession(ServerWorld world, RegistryKey<VillagerProfession> key) {
		Registry<VillagerProfession> registry = world.getRegistryManager().getOrThrow(RegistryKeys.VILLAGER_PROFESSION);
		VillagerProfession value = registry.get(key);
		if (value == null) {
			throw new IllegalStateException("Unknown villager profession: " + key);
		}
		return registry.getEntry(value);
	}

	/** The unlimited-diamond villager: 1 dirt -> 64 diamonds, never runs out. */
	public static final String DIAMOND_SHOP_NAME = "Diamond Dok";

	/** Summon the diamond villager inside the trading hall (or by the player). */
	private static void summonDiamondVillager(ServerPlayerEntity player, ServerWorld world) {
		VillagerEntity diamond = new VillagerEntity(EntityType.VILLAGER, world);
		BlockPos hall = DockArena.shopSpot();
		if (hall != null) {
			diamond.refreshPositionAndAngles(hall.getX() + 1.0, hall.getY() + 1.0, hall.getZ(),
					player.getYaw(), 0.0f);
		} else {
			Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
			diamond.refreshPositionAndAngles(pos.x + 4.0, pos.y, pos.z, player.getYaw(), 0.0f);
		}
		diamond.setCustomName(Text.literal("§e§l" + DIAMOND_SHOP_NAME));
		diamond.setCustomNameVisible(true);
		diamond.setPersistent();
		diamond.setAiDisabled(true);
		diamond.setVillagerData(new VillagerData(villagerType(world, VillagerType.PLAINS), villagerProfession(world, VillagerProfession.ARMORER), 5));
		TradeOfferList offers = new TradeOfferList();
		// One dirt for a full stack of diamonds — effectively free, and the
		// trade never exhausts (maxUses = Integer.MAX_VALUE), so he keeps
		// giving diamonds again and again, forever. No restock needed.
		addOffer(offers, new ItemStack(Items.DIRT, 1), new ItemStack(Items.DIAMOND, 64));
		diamond.setOffers(offers);
		world.spawnEntity(diamond);
		DockMod.LOGGER.info("[Dok] Summoned diamond villager for {}", player.getName().getString());
	}

	/** Enchantment entry for the given id in this world. */
	private static RegistryEntry<Enchantment> enchant(ServerWorld world, String id) {
		RegistryKey<Enchantment> key = RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.of(id));
		Enchantment value = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).get(key);
		if (value == null) {
			throw new IllegalStateException("Unknown enchantment: " + id);
		}
		return world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getEntry(value);
	}

	/** An item stack with the given enchantments applied. */
	private static ItemStack enchanted(ServerWorld world, Item item, int count, String[][] enchants) {
		ItemStack stack = new ItemStack(item, count);
		for (String[] e : enchants) {
			stack.addEnchantment(enchant(world, e[0]), Integer.parseInt(e[1]));
		}
		return stack;
	}

	/** One trade with effectively unlimited stock. */
	private static void addOffer(TradeOfferList offers, ItemStack cost, ItemStack sell) {
		offers.add(new TradeOffer(new TradedItem(cost.getItem(), cost.getCount()), sell,
				Integer.MAX_VALUE, 0, 0.0f));
	}
}
