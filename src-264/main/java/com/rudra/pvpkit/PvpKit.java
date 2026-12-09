package com.rudra.pvpkit;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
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
 * already worn is moved into the inventory first, never deleted).</p>
 *
 * <p>NEVER-DROP (fix round 3): items are added with
 * {@code add} only — anything that does not fit is simply
 * not given, never dropped at the player's feet (the old code
 * dropped the overflow when the inventory was full). Worn armour
 * is only swapped when the old piece actually fits in the
 * inventory, so it is never deleted either.</p>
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

	/** Build every kit stack (weapons, armour, consumables, potions) — the PLAYER kit. */
	public static List<ItemStack> build(ServerLevel world) {
		return buildFrom(world, KitSpec.KIT);
	}

	/** Build Dok's kit: the player kit MINUS cobwebs (fix round 3 — Dok must never have one to place). */
	public static List<ItemStack> buildBot(ServerLevel world) {
		return buildFrom(world, KitSpec.BOT_KIT);
	}

	/** Build kit stacks from one entry list (player kit or Dok's kit). */
	private static List<ItemStack> buildFrom(ServerLevel world, List<KitSpec.Entry> entries) {
		List<ItemStack> out = new ArrayList<>();
		for (KitSpec.Entry entry : entries) {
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
			out.add(splashPotion(world, entry.itemId(), entry.count()));
		}
		return out;
	}

	/** Build one splash potion stack (used by the Dok shop). */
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
		giveNow(player);
	}

	/** Give the kit with no cooldown check (used by the respawn auto-restore). */
	public static void giveNow(ServerPlayer player) {
		ServerLevel world = player.level();
		int given = 0;
		for (ItemStack stack : build(world)) {
			EquipmentSlot slot = armourSlot(stack.getItem());
			if (slot != null) {
				// Auto-equip: move whatever is worn into the inventory first.
				ItemStack worn = player.getItemBySlot(slot);
				if (!worn.isEmpty()) {
					// NEVER-DROP: only swap the armour if the worn
					// piece actually fits in the inventory
					// (add returns false when it does not).
					// Armour stacks are count 1, so this is all-or-
					// nothing — if it does not fit, keep the old
					// armour on and skip this piece (never delete
					// the worn item, never drop it).
					if (!player.getInventory().add(worn)) {
						continue;
					}
				}
				player.setItemSlot(slot, stack);
			} else {
				// NEVER-DROP: add only — whatever does not fit
				// is simply not given, never dropped at the
				// player's feet.
				player.getInventory().add(stack);
			}
			given++;
		}
		// One firework rocket (fix round 3): exactly 1, for the
		// user's own elytra flight. Bots never get this — Dok's kit
		// comes from buildBot(), never from giveNow().
		giveFireworkIfMissing(player);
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

	/**
	 * Exactly ONE firework rocket for the user's own elytra flight
	 * (fix round 3). Only if he does not already have one anywhere
	 * in his inventory or offhand — never a stack, never refilled
	 * (fireworks are NOT in {@link KitSpec#REFILLABLE}, so no refill
	 * tops it up; DockRestore's player refill does not touch it
	 * either). add only: if his inventory is full it is
	 * simply not given, never dropped. Dok never calls this — his
	 * kit comes from {@link #buildBot}, which has no firework, and
	 * he never flies.
	 */
	private static void giveFireworkIfMissing(ServerPlayer player) {
		for (int i = 0; i < player.getInventory().getContainerSize(); i++) {
			if (player.getInventory().getItem(i).is(Items.FIREWORK_ROCKET)) {
				return;
			}
		}
		if (player.getOffhandItem().is(Items.FIREWORK_ROCKET)) {
			return;
		}
		player.getInventory().add(new ItemStack(Items.FIREWORK_ROCKET, 1));
	}
}
