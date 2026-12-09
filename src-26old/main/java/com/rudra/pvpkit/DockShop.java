package com.rudra.pvpkit;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.Vec3;

/**
 * /dock shop — summons the diamond shopkeeper (26.x build).
 *
 * <p>A villager named "Dok Shop" who stands still (no AI wandering) and
 * always has stock: every trade has effectively unlimited uses, so he
 * never runs out and never needs restocking. Everything is priced in
 * diamonds. There is deliberately <b>no</b> trade that gives diamonds —
 * no free diamonds, you have to earn them.</p>
 */
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.enchantment.Enchantment;

public final class DockShop {
	private DockShop() {
	}

	public static final String SHOP_NAME = "Dok Shop";

	/** Summon the shopkeeper next to the player. */
	@SuppressWarnings("unchecked")
	public static Villager summon(ServerPlayer player) {
		ServerLevel world = player.level();
		EntityType<Villager> type = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE
				.getValue(Identifier.parse("minecraft:villager"));
		Villager shop = new Villager(type, world);
		BlockPos hall = DockArena.shopSpot();
		if (hall != null) {
			// Trading hall: stand at the shop spot inside the hall.
			shop.setPos(hall.getX() - 1.0, hall.getY() + 1.0, hall.getZ());
		} else {
			Vec3 pos = player.position();
			shop.setPos(pos.x + 2.0, pos.y, pos.z);
		}
		shop.setYRot(player.getYRot());
		shop.setCustomName(Component.literal("§b§l" + SHOP_NAME));
		shop.setCustomNameVisible(true);
		// No setPersistent() call: villagers never despawn naturally in 26.x.
		shop.setNoAi(true);
		shop.setVillagerData(new VillagerData(
				BuiltInRegistries.VILLAGER_TYPE.get(Identifier.parse("minecraft:plains")).orElseThrow(),
				BuiltInRegistries.VILLAGER_PROFESSION.get(Identifier.parse("minecraft:toolsmith")).orElseThrow(),
				5));

		MerchantOffers offers = new MerchantOffers();
		addOffer(offers, new ItemCost(Items.DIAMOND, 2), new ItemStack(Items.ENDER_PEARL, 16));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.GOLDEN_APPLE, 16));
		addOffer(offers, new ItemCost(Items.DIAMOND, 8), new ItemStack(Items.TOTEM_OF_UNDYING, 1));
		addOffer(offers, new ItemCost(Items.DIAMOND, 4), new ItemStack(Items.WIND_CHARGE, 16));
		addOffer(offers, new ItemCost(Items.DIAMOND, 3), new ItemStack(Items.ENCHANTED_GOLDEN_APPLE, 1));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.ARROW, 64));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.COOKED_BEEF, 64));
		addOffer(offers, new ItemCost(Items.DIAMOND, 2),
				PvpKit.splashPotion(world, "minecraft:strong_strength", 3));
		addOffer(offers, new ItemCost(Items.DIAMOND, 2),
				PvpKit.splashPotion(world, "minecraft:strong_swiftness", 3));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.COBBLESTONE, 64));
		addOffer(offers, new ItemCost(Items.DIAMOND, 5), new ItemStack(Items.NETHERITE_INGOT, 1));
		// Full PvP stock — every weapon, armour piece and consumable
		// a PvP player needs. All for diamonds, always stocked.
		addOffer(offers, new ItemCost(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_SWORD, 1, new String[][] {{"minecraft:sharpness", "5"}, {"minecraft:fire_aspect", "2"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 8), enchanted(world, Items.NETHERITE_AXE, 1, new String[][] {{"minecraft:sharpness", "5"}, {"minecraft:efficiency", "5"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 12), enchanted(world, Items.MACE, 1, new String[][] {{"minecraft:density", "5"}, {"minecraft:wind_burst", "1"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 8), enchanted(world, Items.BOW, 1, new String[][] {{"minecraft:power", "5"}, {"minecraft:infinity", "1"}, {"minecraft:flame", "1"}, {"minecraft:punch", "2"}, {"minecraft:unbreaking", "3"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 8), enchanted(world, Items.CROSSBOW, 1, new String[][] {{"minecraft:multishot", "1"}, {"minecraft:quick_charge", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 12), enchanted(world, Items.TRIDENT, 1, new String[][] {{"minecraft:loyalty", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 12), enchanted(world, Items.TRIDENT, 1, new String[][] {{"minecraft:channeling", "1"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_HELMET, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:respiration", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 12), enchanted(world, Items.NETHERITE_CHESTPLATE, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:thorns", "3"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_LEGGINGS, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 10), enchanted(world, Items.NETHERITE_BOOTS, 1, new String[][] {{"minecraft:protection", "4"}, {"minecraft:feather_falling", "4"}, {"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 4), enchanted(world, Items.SHIELD, 1, new String[][] {{"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 10), enchanted(world, Items.ELYTRA, 1, new String[][] {{"minecraft:unbreaking", "3"}, {"minecraft:mending", "1"}}));
		addOffer(offers, new ItemCost(Items.DIAMOND, 2), new ItemStack(Items.FIREWORK_ROCKET, 64));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.WATER_BUCKET, 1));
		addOffer(offers, new ItemCost(Items.DIAMOND, 2), new ItemStack(Items.LAVA_BUCKET, 1));
		addOffer(offers, new ItemCost(Items.DIAMOND, 2), new ItemStack(Items.OBSIDIAN, 16));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.OAK_PLANKS, 64));
		addOffer(offers, new ItemCost(Items.DIAMOND, 1), new ItemStack(Items.GOLDEN_CARROT, 64));
		addOffer(offers, new ItemCost(Items.DIAMOND, 2), PvpKit.splashPotion(world, "minecraft:strong_healing", 3));
		shop.setOffers(offers);

		world.addFreshEntity(shop);
		summonDiamondVillager(player, world);
		player.sendSystemMessage(Component.literal(
				"§b§lDok Shop §r§a— the shopkeepers are here! Right-click the item shopkeeper to trade, or Diamond Dok for unlimited diamonds (1 dirt = 64 diamonds)."), false);
		DockMod.LOGGER.info("[Dok] Summoned shopkeeper for {}", player.getName().getString());
		return shop;
	}

	/** Enchantment entry for the given id in this world. */
	private static Holder<Enchantment> enchant(ServerLevel world, String id) {
		Registry<Enchantment> registry = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		return registry.get(Identifier.parse(id)).orElseThrow();
	}

	/** An item stack with the given enchantments applied. */
	private static ItemStack enchanted(ServerLevel world, Item item, int count, String[][] enchants) {
		ItemStack stack = new ItemStack(item, count);
		for (String[] e : enchants) {
			stack.enchant(enchant(world, e[0]), Integer.parseInt(e[1]));
		}
		return stack;
	}

	/** The unlimited-diamond villager: 1 dirt -> 64 diamonds, never runs out. */
	public static final String DIAMOND_SHOP_NAME = "Diamond Dok";

	/** Summon the diamond villager inside the trading hall (or by the player). */
	private static void summonDiamondVillager(ServerPlayer player, ServerLevel world) {
		EntityType<Villager> type = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE
				.getValue(Identifier.parse("minecraft:villager"));
		Villager diamond = new Villager(type, world);
		BlockPos hall = DockArena.shopSpot();
		if (hall != null) {
			diamond.setPos(hall.getX() + 1.0, hall.getY() + 1.0, hall.getZ());
		} else {
			Vec3 pos = player.position();
			diamond.setPos(pos.x + 4.0, pos.y, pos.z);
		}
		diamond.setYRot(player.getYRot());
		diamond.setCustomName(Component.literal("§e§l" + DIAMOND_SHOP_NAME));
		diamond.setCustomNameVisible(true);
		diamond.setNoAi(true);
		diamond.setVillagerData(new VillagerData(
				BuiltInRegistries.VILLAGER_TYPE.get(Identifier.parse("minecraft:plains")).orElseThrow(),
				BuiltInRegistries.VILLAGER_PROFESSION.get(Identifier.parse("minecraft:armorer")).orElseThrow(),
				5));
		MerchantOffers offers = new MerchantOffers();
		// One dirt for a full stack of diamonds — effectively free, and the
		// trade never exhausts (maxUses = Integer.MAX_VALUE), so he keeps
		// giving diamonds again and again, forever. No restock needed.
		addOffer(offers, new ItemCost(Items.DIRT, 1), new ItemStack(Items.DIAMOND, 64));
		diamond.setOffers(offers);
		world.addFreshEntity(diamond);
		DockMod.LOGGER.info("[Dok] Summoned diamond villager for {}", player.getName().getString());
	}

	/** One trade with effectively unlimited stock. */
	private static void addOffer(MerchantOffers offers, ItemCost cost, ItemStack sell) {
		offers.add(new MerchantOffer(cost, sell, Integer.MAX_VALUE, 0, 0.0f));
	}
}
