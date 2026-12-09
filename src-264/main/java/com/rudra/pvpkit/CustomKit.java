package com.rudra.pvpkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.item.enchantment.ItemEnchantments;

/**
 * Custom kits — /pvpkit save / /pvpkit custom / /pvpkit default (26.x build).
 *
 * <p>{@code /pvpkit save} stores the player's current inventory, worn
 * armour and offhand exactly as they are — enchantments included — in
 * one file per player ({@code pvpkit_custom_kits/<uuid>.kit} in the
 * server folder), so the custom kit survives relogs and restarts.
 * {@code /pvpkit custom} loads it back into the same slots (armour is
 * equipped, like the standard kit). {@code /pvpkit default} gives the
 * standard enchanted netherite kit again. Loading a kit has the same
 * 10-second cooldown as /pvpkit. Durability is not stored: a saved kit
 * always comes back at full durability.</p>
 */
public final class CustomKit {
	private CustomKit() {
	}

	/** One saved stack: the inventory slot it came from, and the stack. */
	public static final class SlotStack {
		public final int slot;
		public final ItemStack stack;

		public SlotStack(int slot, ItemStack stack) {
			this.slot = slot;
			this.stack = stack;
		}
	}

	private static Path file(UUID uuid) {
		return Paths.get("pvpkit_custom_kits", uuid + ".kit");
	}

	private static Holder<Enchantment> enchant(ServerLevel world, String id) {
		Registry<Enchantment> registry = world.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		return registry.get(Identifier.parse(id)).orElseThrow();
	}

	/** Save the player's current inventory + armour + offhand. Returns false on I/O error. */
	public static boolean save(ServerPlayer player) {
		StringBuilder sb = new StringBuilder();
		for (int slot = 0; slot < player.getInventory().getContainerSize(); slot++) {
			ItemStack stack = player.getInventory().getItem(slot);
			if (stack.isEmpty()) {
				continue;
			}
			sb.append(slot).append('|')
					.append(BuiltInRegistries.ITEM.getKey(stack.getItem()))
					.append('|').append(stack.getCount()).append('|');
			ItemEnchantments enchants = EnchantmentHelper.getEnchantmentsForCrafting(stack);
			boolean first = true;
			for (Holder<Enchantment> e : enchants.keySet()) {
				String id = e.unwrapKey().map(k -> k.identifier().toString()).orElse(null);
				if (id == null) {
					continue;
				}
				if (!first) {
					sb.append(',');
				}
				sb.append(id).append(':').append(enchants.getLevel(e));
				first = false;
			}
			sb.append('\n');
		}
		try {
			Path f = file(player.getUUID());
			Files.createDirectories(f.getParent());
			Files.writeString(f, sb.toString());
		} catch (IOException e) {
			DockMod.LOGGER.warn("[CustomKit] Could not save custom kit for {}: {}",
					player.getName().getString(), e.toString());
			return false;
		}
		return true;
	}

	/** Load the saved custom kit, or null when nothing was ever saved. */
	public static List<SlotStack> load(ServerPlayer player) {
		Path f = file(player.getUUID());
		if (!Files.exists(f)) {
			return null;
		}
		ServerLevel world = player.level();
		List<SlotStack> out = new ArrayList<>();
		try {
			for (String line : Files.readAllLines(f)) {
				// One corrupt line (bad item id, unknown enchantment) must
				// never fail the whole /pvpkit custom — skip it and keep
				// loading the rest of the kit.
				try {
					String[] parts = line.split("\\|", -1);
					if (parts.length < 4) {
						continue;
					}
					int slot = Integer.parseInt(parts[0]);
					Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(parts[1]));
					if (item == null || item == Items.AIR) {
						continue;
					}
					ItemStack stack = new ItemStack(item, Integer.parseInt(parts[2]));
					if (!parts[3].isEmpty()) {
						for (String ench : parts[3].split(",")) {
							String[] kv = ench.split(":");
							if (kv.length == 2) {
								stack.enchant(enchant(world, kv[0]), Integer.parseInt(kv[1]));
							}
						}
					}
					out.add(new SlotStack(slot, stack));
				} catch (IllegalArgumentException | java.util.NoSuchElementException e) {
					DockMod.LOGGER.warn("[CustomKit] Skipping corrupt custom-kit line for {}: {}",
							player.getName().getString(), e.toString());
				}
			}
		} catch (IOException e) {
			DockMod.LOGGER.warn("[CustomKit] Could not load custom kit for {}: {}",
					player.getName().getString(), e.toString());
			return null;
		}
		return out;
	}

	/** True when this player has a saved custom kit. */
	public static boolean hasSavedKit(ServerPlayer player) {
		return Files.exists(file(player.getUUID()));
	}

	/** Give the saved custom kit, honouring the 10-second cooldown. */
	public static void give(ServerPlayer player) {
		List<SlotStack> kit = load(player);
		if (kit == null || kit.isEmpty()) {
			player.sendSystemMessage(Component.literal(
					"§cNo custom kit saved yet — hold the kit you want and use /pvpkit save first."), false);
			return;
		}
		UUID uuid = player.getUUID();
		long now = System.currentTimeMillis();
		long last = DockMod.KIT_COOLDOWNS.getOrDefault(uuid, 0L);
		if (!DockCooldown.canUse(last, now)) {
			long left = DockCooldown.secondsLeft(last, now);
			player.sendSystemMessage(Component.literal("§cPvP kit is on cooldown — wait " + left + "s."), false);
			return;
		}
		DockMod.KIT_COOLDOWNS.put(uuid, now);
		int given = 0;
		for (SlotStack ss : kit) {
			ItemStack stack = ss.stack;
			EquipmentSlot equip = null;
			if (ss.slot == 36) {
				equip = EquipmentSlot.FEET;
			} else if (ss.slot == 37) {
				equip = EquipmentSlot.LEGS;
			} else if (ss.slot == 38) {
				equip = EquipmentSlot.CHEST;
			} else if (ss.slot == 39) {
				equip = EquipmentSlot.HEAD;
			} else if (ss.slot == 40) {
				equip = EquipmentSlot.OFFHAND;
			}
			if (equip != null) {
				ItemStack worn = player.getItemBySlot(equip);
				if (!worn.isEmpty()) {
					// NEVER-DROP (fix round 3): only swap the armour
					// if the worn piece actually fits in the
					// inventory (add returns false when it does
					// not — armour is count 1, so this is
					// all-or-nothing). If it does not fit, keep the
					// old armour on and skip this piece.
					if (!player.getInventory().add(worn)) {
						continue;
					}
				}
				player.setItemSlot(equip, stack);
			} else if (ss.slot >= 0 && ss.slot < player.getInventory().getContainerSize()
					&& player.getInventory().getItem(ss.slot).isEmpty()) {
				player.getInventory().setItem(ss.slot, stack);
			} else {
				// NEVER-DROP: add only — whatever does not
				// fit is simply not given, never dropped.
				player.getInventory().add(stack);
			}
			given++;
		}
		player.sendSystemMessage(Component.literal(
				"§6§lPvP BOT §r§a— your custom kit is back! (" + given + " stacks)"), false);
		DockMod.LOGGER.info("[CustomKit] Gave custom kit to {}", player.getName().getString());
	}
}
