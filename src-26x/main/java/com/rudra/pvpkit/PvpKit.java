package com.rudra.pvpkit;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Prediction;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.alchemy.Potion;
import net.minecraft.world.item.alchemy.PotionContents;
import net.minecraft.world.item.enchantment.Enchantment;

/**
 * Builds and hands out the enchanted netherite PvP kit (26.x build).
 *
 * <p>The kit contents come from {@link KitSpec} (pure data); this class
 * only translates ids into real items using the server's registries.
 * The armour is <b>equipped on the player automatically</b> (any armour
 * already worn is moved into the inventory first, never deleted); the
 * rest goes into the inventory, and anything that does not fit is
 * dropped at the player's feet.</p>
 */
public final class PvpKit {
	private PvpKit() {
	}

	private static Holder<Enchantment> enchant(ServerLevel world, String id) {
		Registry<Enchantment> registry = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		return registry.get(Identifier.parse(id)).orElseThrow();
	}

	private static Holder<Potion> potion(ServerLevel world, String id) {
		Registry<Potion> registry = world.registryAccess().lookupOrThrow(Registries.POTION);
		return registry.get(Identifier.parse(id)).orElseThrow();
	}

	/** Build every kit stack (weapons, armour, consumables, potions). */
	public static List<ItemStack> build(ServerLevel world) {
		List<ItemStack> out = new ArrayList<>();
		for (KitSpec.Entry entry : KitSpec.KIT) {
			Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(entry.itemId()));
			if (item == null || item == Items.AIR) {
				DockMod.LOGGER.warn("[PvP Kit] Unknown kit item, skipped: {}", entry.itemId());
				continue;
			}
			ItemStack stack = new ItemStack(item, entry.count());
			for (KitSpec.Enchant ench : entry.enchants()) {
				stack.enchant(enchant(world, ench.id()), ench.level());
			}
			out.add(stack);
		}
		for (KitSpec.Entry entry : KitSpec.SPLASH_POTIONS) {
			ItemStack splash = PotionContents.createItemStack(Items.SPLASH_POTION,
					potion(world, entry.itemId()));
			splash.setCount(entry.count());
			out.add(splash);
		}
		return out;
	}

	/** Build one splash potion stack (used by the Dock shop). */
	public static ItemStack splashPotion(ServerLevel world, String potionId, int count) {
		ItemStack splash = PotionContents.createItemStack(Items.SPLASH_POTION, potion(world, potionId));
		splash.setCount(count);
		return splash;
	}

	/** The armour slot an item belongs in, or null if it is not armour. */
	private static EquipmentSlot armourSlot(Item item) {
		if (item == Items.NETHERITE_HELMET) {
			return EquipmentSlot.HEAD;
		}
		if (item == Items.NETHERITE_CHESTPLATE) {
			return EquipmentSlot.CHEST;
		}
		if (item == Items.NETHERITE_LEGGINGS) {
			return EquipmentSlot.LEGS;
		}
		if (item == Items.NETHERITE_BOOTS) {
			return EquipmentSlot.FEET;
		}
		return null;
	}

	/** Give the kit to a player, honouring the 10-second cooldown. */
	public static void give(ServerPlayer player) {
		UUID uuid = player.getUUID();
		long now = System.currentTimeMillis();
		long last = DockMod.KIT_COOLDOWNS.getOrDefault(uuid, 0L);
		if (!DockCooldown.canUse(last, now)) {
			long left = DockCooldown.secondsLeft(last, now);
			player.sendSystemMessage(Component.literal("§cPvP kit is on cooldown — wait " + left + "s."), false);
			return;
		}
		DockMod.KIT_COOLDOWNS.put(uuid, now);
		ServerLevel world = player.level();
		int given = 0;
		for (ItemStack stack : build(world)) {
			EquipmentSlot slot = armourSlot(stack.getItem());
			if (slot != null) {
				// Auto-equip: move whatever is worn into the inventory first.
				ItemStack worn = player.getItemBySlot(slot);
				if (!worn.isEmpty()) {
					if (!player.getInventory().add(worn)) {
						player.drop(worn, false, Prediction.SERVER_ONLY);
					}
				}
				player.setItemSlot(slot, stack);
			} else if (!player.getInventory().add(stack)) {
				player.drop(stack, false, Prediction.SERVER_ONLY);
			}
			given++;
		}
		// Offhand totem: if the offhand is free, move one totem there.
		if (player.getOffhandItem().isEmpty()) {
			for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
				ItemStack stack = player.getInventory().getItem(i);
				if (stack.is(Items.TOTEM_OF_UNDYING)) {
					stack.shrink(1);
					player.setItemSlot(EquipmentSlot.OFFHAND, new ItemStack(Items.TOTEM_OF_UNDYING));
					break;
				}
			}
		}
		player.sendSystemMessage(Component.literal(
				"§6§lPvP BOT §r§a— full enchanted netherite PvP kit received! Armour equipped. (" + given + " stacks)"), false);
		DockMod.LOGGER.info("[PvP Kit] Gave PvP kit to {}", player.getName().getString());
	}
}
