package com.rudra.pvpkit;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.component.type.PotionContentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.EquippableComponent;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.potion.Potion;
import net.minecraft.registry.Registries;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Builds and hands out the enchanted netherite PvP kit.
 *
 * <p>The kit contents come from {@link KitSpec} (pure data); this class
 * only translates ids into real items using the server's registries.
 * Items are added to the player's inventory and anything that does not
 * fit is dropped at the player's feet ({@code offerOrDrop}).</p>
 */
public final class PvpKit {
	private PvpKit() {
	}

	private static RegistryEntry<Enchantment> enchant(ServerWorld world, String id) {
		RegistryKey<Enchantment> key = RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.of(id));
		Enchantment value = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).get(key);
		if (value == null) {
			throw new IllegalStateException("Unknown enchantment: " + id);
		}
		return world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getEntry(value);
	}

	private static RegistryEntry<Potion> potion(ServerWorld world, String id) {
		RegistryKey<Potion> key = RegistryKey.of(RegistryKeys.POTION, Identifier.of(id));
		Potion value = world.getRegistryManager().getOrThrow(RegistryKeys.POTION).get(key);
		if (value == null) {
			throw new IllegalStateException("Unknown potion: " + id);
		}
		return world.getRegistryManager().getOrThrow(RegistryKeys.POTION).getEntry(value);
	}

	/** Build every kit stack (weapons, armour, consumables, potions). */
	public static List<ItemStack> build(ServerWorld world) {
		List<ItemStack> out = new ArrayList<>();
		for (KitSpec.Entry entry : KitSpec.KIT) {
			Item item = Registries.ITEM.get(Identifier.of(entry.itemId()));
			if (item == Items.AIR) {
				DockMod.LOGGER.warn("[PvP Kit] Unknown kit item, skipped: {}", entry.itemId());
				continue;
			}
			ItemStack stack = new ItemStack(item, entry.count());
			for (KitSpec.Enchant ench : entry.enchants()) {
				stack.addEnchantment(enchant(world, ench.id()), ench.level());
			}
			out.add(stack);
		}
		for (KitSpec.Entry entry : KitSpec.SPLASH_POTIONS) {
			out.add(splashPotion(world, entry.itemId(), entry.count()));
		}
		return out;
	}

	/** One splash potion stack, used by the kit and by the Dok shop. */
	public static ItemStack splashPotion(ServerWorld world, String id, int count) {
		ItemStack splash = PotionContentsComponent.createStack(Items.SPLASH_POTION,
				potion(world, id));
		splash.setCount(count);
		return splash;
	}

	/** Give the kit to a player, honouring the 10-second cooldown. */
	public static void give(ServerPlayerEntity player) {
		UUID uuid = player.getUuid();
		long now = System.currentTimeMillis();
		long last = DockMod.KIT_COOLDOWNS.getOrDefault(uuid, 0L);
		if (!DockCooldown.canUse(last, now)) {
			long left = DockCooldown.secondsLeft(last, now);
			player.sendMessage(Text.literal("§cPvP kit is on cooldown — wait " + left + "s."), false);
			return;
		}
		DockMod.KIT_COOLDOWNS.put(uuid, now);
		giveNow(player);
	}

	/** Give the kit with no cooldown check (used by the respawn auto-restore). */
	public static void giveNow(ServerPlayerEntity player) {
		ServerWorld world = player.getServerWorld();
		int given = 0;
		for (ItemStack stack : build(world)) {
			// Armour goes straight onto the player, not into the inventory:
			// whatever was worn moves to the inventory first, never deleted.
			EquipmentSlot slot = null;
			EquippableComponent equippable = stack.get(DataComponentTypes.EQUIPPABLE);
			// Elytra is player-only and goes in the inventory, never
			// auto-equipped (it would replace the netherite chestplate).
			if (equippable != null && !stack.isOf(Items.ELYTRA)) {
				EquipmentSlot type = equippable.slot();
				if (type.getType() == EquipmentSlot.Type.HUMANOID_ARMOR) {
					slot = type;
				}
			}
			if (slot != null) {
				ItemStack worn = player.getEquippedStack(slot);
				if (!worn.isEmpty()) {
					player.getInventory().offerOrDrop(worn);
				}
				player.equipStack(slot, stack);
			} else {
				player.getInventory().offerOrDrop(stack);
			}
			given++;
		}
		// Offhand totem: if the offhand is free, move one totem there.
		if (player.getOffHandStack().isEmpty()) {
			for (int i = 0; i < player.getInventory().size(); i++) {
				ItemStack stack = player.getInventory().getStack(i);
				if (stack.isOf(Items.TOTEM_OF_UNDYING)) {
					stack.decrement(1);
					player.equipStack(net.minecraft.entity.EquipmentSlot.OFFHAND,
							new ItemStack(Items.TOTEM_OF_UNDYING));
					break;
				}
			}
		}
		player.sendMessage(Text.literal(
				"§6§lPvP BOT §r§a— full enchanted netherite PvP kit received! (" + given + " stacks)"), false);
		DockMod.LOGGER.info("[PvP Kit] Gave PvP kit to {}", player.getName().getString());
	}
}
