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
 * <p>A villager named "Dock Shop" who stands still (AI disabled) and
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
	public static VillagerEntity summon(ServerPlayerEntity player) {
		ServerWorld world = player.getEntityWorld();
		VillagerEntity shop = new VillagerEntity(EntityType.VILLAGER, world);
		Vec3d pos = new Vec3d(player.getX(), player.getY(), player.getZ());
		shop.refreshPositionAndAngles(pos.x + 2.0, pos.y, pos.z, player.getYaw(), 0.0f);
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
		shop.setOffers(offers);

		world.spawnEntity(shop);
		player.sendMessage(Text.literal(
				"§b§lDock Shop §r§a— the diamond shopkeeper is here! Right-click him to trade. (No free diamonds!)"), false);
		DockMod.LOGGER.info("[Dock] Summoned shopkeeper for {}", player.getName().getString());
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

	/** One trade with effectively unlimited stock. */
	private static void addOffer(TradeOfferList offers, ItemStack cost, ItemStack sell) {
		offers.add(new TradeOffer(new TradedItem(cost.getItem(), cost.getCount()), sell,
				Integer.MAX_VALUE, 0, 0.0f));
	}
}
