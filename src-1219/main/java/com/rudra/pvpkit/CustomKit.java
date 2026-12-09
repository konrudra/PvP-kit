package com.rudra.pvpkit;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.enchantment.EnchantmentHelper;
import net.minecraft.entity.EquipmentSlot;
import net.minecraft.item.Item;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.RegistryKey;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.Identifier;

/**
 * Custom kits — /pvpkit save / /pvpkit custom / /pvpkit default.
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

	private static RegistryEntry<Enchantment> enchant(ServerWorld world, String id) {
		RegistryKey<Enchantment> key = RegistryKey.of(RegistryKeys.ENCHANTMENT, Identifier.of(id));
		Enchantment value = world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).get(key);
		if (value == null) {
			throw new IllegalStateException("Unknown enchantment: " + id);
		}
		return world.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT).getEntry(value);
	}

	/** Save the player's current inventory + armour + offhand. Returns false on I/O error. */
	public static boolean save(ServerPlayerEntity player) {
		StringBuilder sb = new StringBuilder();
		for (int slot = 0; slot < player.getInventory().size(); slot++) {
			ItemStack stack = player.getInventory().getStack(slot);
			if (stack.isEmpty()) {
				continue;
			}
			sb.append(slot).append('|')
					.append(Registries.ITEM.getId(stack.getItem()))
					.append('|').append(stack.getCount()).append('|');
			ItemEnchantmentsComponent enchants = EnchantmentHelper.getEnchantments(stack);
			boolean first = true;
			for (RegistryEntry<Enchantment> e : enchants.getEnchantments()) {
				String id = e.getKey().map(k -> k.getValue().toString()).orElse(null);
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
			Path f = file(player.getUuid());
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
	public static List<SlotStack> load(ServerPlayerEntity player) {
		Path f = file(player.getUuid());
		if (!Files.exists(f)) {
			return null;
		}
		ServerWorld world = player.getEntityWorld();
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
					Item item = Registries.ITEM.get(Identifier.of(parts[1]));
					if (item == null || item == Items.AIR) {
						continue;
					}
					ItemStack stack = new ItemStack(item, Integer.parseInt(parts[2]));
					if (!parts[3].isEmpty()) {
						for (String ench : parts[3].split(",")) {
							String[] kv = ench.split(":");
							if (kv.length == 2) {
								stack.addEnchantment(enchant(world, kv[0]), Integer.parseInt(kv[1]));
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
	public static boolean hasSavedKit(ServerPlayerEntity player) {
		return Files.exists(file(player.getUuid()));
	}

	/** Give the saved custom kit, honouring the 10-second cooldown. */
	public static void give(ServerPlayerEntity player) {
		List<SlotStack> kit = load(player);
		if (kit == null || kit.isEmpty()) {
			player.sendMessage(Text.literal(
					"§cNo custom kit saved yet — hold the kit you want and use /pvpkit save first."), false);
			return;
		}
		UUID uuid = player.getUuid();
		long now = System.currentTimeMillis();
		long last = DockMod.KIT_COOLDOWNS.getOrDefault(uuid, 0L);
		if (!DockCooldown.canUse(last, now)) {
			long left = DockCooldown.secondsLeft(last, now);
			player.sendMessage(Text.literal("§cPvP kit is on cooldown — wait " + left + "s."), false);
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
				ItemStack worn = player.getEquippedStack(equip);
				if (!worn.isEmpty()) {
					// NEVER-DROP (fix round 3): only swap the armour
					// if the worn piece actually fits in the
					// inventory (insertStack returns false when it
					// does not — armour is count 1, so this is
					// all-or-nothing). If it does not fit, keep the
					// old armour on and skip this piece.
					if (!player.getInventory().insertStack(worn)) {
						continue;
					}
				}
				player.equipStack(equip, stack);
			} else if (ss.slot >= 0 && ss.slot < player.getInventory().size()
					&& player.getInventory().getStack(ss.slot).isEmpty()) {
				player.getInventory().setStack(ss.slot, stack);
			} else {
				// NEVER-DROP: insertStack only — whatever does not
				// fit is simply not given, never dropped.
				player.getInventory().insertStack(stack);
			}
			given++;
		}
		player.sendMessage(Text.literal(
				"§6§lPvP BOT §r§a— your custom kit is back! (" + given + " stacks)"), false);
		DockMod.LOGGER.info("[CustomKit] Gave custom kit to {}", player.getName().getString());
	}
}
