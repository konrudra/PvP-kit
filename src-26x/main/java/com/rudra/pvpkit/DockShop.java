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
 * <p>A villager named "Dock Shop" who stands still (no AI wandering) and
 * always has stock: every trade has effectively unlimited uses, so he
 * never runs out and never needs restocking. Everything is priced in
 * diamonds. There is deliberately <b>no</b> trade that gives diamonds —
 * no free diamonds, you have to earn them.</p>
 */
public final class DockShop {
	private DockShop() {
	}

	public static final String SHOP_NAME = "Dock Shop";

	/** Summon the shopkeeper next to the player. */
	@SuppressWarnings("unchecked")
	public static Villager summon(ServerPlayer player) {
		ServerLevel world = player.level();
		EntityType<Villager> type = (EntityType<Villager>) BuiltInRegistries.ENTITY_TYPE
				.getValue(Identifier.parse("minecraft:villager"));
		Villager shop = new Villager(type, world);
		Vec3 pos = player.position();
		shop.setPos(pos.x + 2.0, pos.y, pos.z);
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
		shop.setOffers(offers);

		world.addFreshEntity(shop);
		player.sendSystemMessage(Component.literal(
				"§b§lDock Shop §r§a— the diamond shopkeeper is here! Right-click him to trade. (No free diamonds!)"), false);
		DockMod.LOGGER.info("[Dock] Summoned shopkeeper for {}", player.getName().getString());
		return shop;
	}

	/** One trade with effectively unlimited stock. */
	private static void addOffer(MerchantOffers offers, ItemCost cost, ItemStack sell) {
		offers.add(new MerchantOffer(cost, sell, Integer.MAX_VALUE, 0, 0.0f));
	}
}
