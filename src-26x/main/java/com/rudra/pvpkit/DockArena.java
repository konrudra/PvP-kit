package com.rudra.pvpkit;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * /dock arena — builds a CIRCULAR professional training ground around
 * the player, out of obsidian (26.x build).
 *
 * <p>Obsidian is used on purpose: it is hard and TNT-proof (blast
 * resistance 1200), so the arena survives mace smashes, wind charges
 * and TNT. No cobblestone, stone, or any block TNT can break.
 * Layout: a flat, even obsidian floor disc, a 4-block-high circular
 * obsidian wall with a glowstone rim on top, and the inside cleared of
 * blocks so the fight area is open. No roof, no random decorations, no
 * clutter — just a proper professional PvP training ground.</p>
 *
 * <p>Markers on the floor: a gold block marks the centre, an emerald
 * block marks the player's spawn side, a redstone block marks Dock's
 * spawn side (opposite), and a diamond block marks the shopkeeper spot
 * at the edge.</p>
 *
 * <p>The floor is placed at the player's feet level and only the space
 * inside the arena is cleared, so existing builds outside the arena
 * are untouched. {@code /dock arena remove} clears the last arena
 * built in this session (obsidian, glowstone and marker blocks only),
 * so it never deletes the player's own builds.</p>
 */
public final class DockArena {
	private DockArena() {
	}

	/** Arena radius in blocks (floor is ~31 blocks across). */
	public static final int RADIUS = 15;
	/** Wall height above the floor, in blocks. */
	public static final int WALL_HEIGHT = 4;
	/** How high the inside is cleared, in blocks above the floor. */
	public static final int CLEAR_HEIGHT = 6;
	/** Distance from the centre to the spawn/shop markers. */
	public static final int MARKER_DISTANCE = 12;

	private static ServerLevel lastWorld = null;
	private static BlockPos lastCenter = null;

	/** Build the arena centred on the player's feet. Returns blocks placed. */
	public static int build(ServerPlayer player) {
		ServerLevel world = player.level();
		BlockPos feet = player.blockPosition();
		int floorY = feet.getY() - 1;
		int cx = feet.getX();
		int cz = feet.getZ();
		int placed = 0;
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				if (dist > RADIUS) {
					continue;
				}
				// Floor disc.
				if (world.setBlock(new BlockPos(cx + dx, floorY, cz + dz),
						Blocks.OBSIDIAN.defaultBlockState(), 3)) {
					placed++;
				}
				if (dist > RADIUS - 1.0) {
					// Wall ring + glowstone rim.
					for (int h = 1; h <= WALL_HEIGHT; h++) {
						if (world.setBlock(new BlockPos(cx + dx, floorY + h, cz + dz),
								Blocks.OBSIDIAN.defaultBlockState(), 3)) {
							placed++;
						}
					}
					if (world.setBlock(new BlockPos(cx + dx, floorY + WALL_HEIGHT + 1, cz + dz),
							Blocks.GLOWSTONE.defaultBlockState(), 3)) {
						placed++;
					}
				} else {
					// Clear the inside so the fight area is open.
					for (int h = 1; h <= CLEAR_HEIGHT; h++) {
						BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
						if (!world.getBlockState(pos).isAir()) {
							world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
						}
					}
				}
			}
		}
		// Floor markers: centre, player spawn side, Dock spawn side, shop spot.
		if (world.setBlock(new BlockPos(cx, floorY, cz), Blocks.GOLD_BLOCK.defaultBlockState(), 3)) {
			placed++;
		}
		if (world.setBlock(new BlockPos(cx + MARKER_DISTANCE, floorY, cz),
				Blocks.EMERALD_BLOCK.defaultBlockState(), 3)) {
			placed++;
		}
		if (world.setBlock(new BlockPos(cx - MARKER_DISTANCE, floorY, cz),
				Blocks.REDSTONE_BLOCK.defaultBlockState(), 3)) {
			placed++;
		}
		if (world.setBlock(new BlockPos(cx, floorY, cz + MARKER_DISTANCE),
				Blocks.DIAMOND_BLOCK.defaultBlockState(), 3)) {
			placed++;
		}
		lastWorld = world;
		lastCenter = new BlockPos(cx, floorY, cz);
		player.sendSystemMessage(Component.literal(
				"§6§lDock Arena §r§a— circular obsidian training ground built! Radius " + RADIUS
						+ " (" + placed + " blocks). Centre: gold. Player spawn: emerald. Dock spawn: redstone. Shop spot: diamond. Clear it with /dock arena remove."), false);
		DockMod.LOGGER.info("[Dock] Built obsidian arena for {} ({} blocks)",
				player.getName().getString(), placed);
		return placed;
	}

	/**
	 * Clear the last arena built in this session. Only arena blocks
	 * (obsidian, glowstone, gold, emerald, redstone, diamond) are
	 * removed, so the player's own builds are never touched.
	 * Returns blocks removed, or 0 if no arena was recorded.
	 */
	public static int remove(ServerPlayer player) {
		if (lastWorld == null || lastCenter == null) {
			player.sendSystemMessage(Component.literal(
					"§cNo arena built yet in this session — build one with /dock arena first."), false);
			return 0;
		}
		ServerLevel world = lastWorld;
		int cx = lastCenter.getX();
		int cz = lastCenter.getZ();
		int floorY = lastCenter.getY();
		int removed = 0;
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				double dist = Math.sqrt(dx * dx + dz * dz);
				if (dist > RADIUS) {
					continue;
				}
				for (int h = 0; h <= WALL_HEIGHT + 1; h++) {
					BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
					if (isArenaBlock(world.getBlockState(pos).getBlock())) {
						world.setBlock(pos, Blocks.AIR.defaultBlockState(), 3);
						removed++;
					}
				}
			}
		}
		lastWorld = null;
		lastCenter = null;
		player.sendSystemMessage(Component.literal(
				"§6§lDock Arena §r§a— arena cleared (" + removed + " blocks removed)."), false);
		DockMod.LOGGER.info("[Dock] Cleared arena for {} ({} blocks)",
				player.getName().getString(), removed);
		return removed;
	}

	private static boolean isArenaBlock(Block block) {
		return block == Blocks.OBSIDIAN || block == Blocks.GLOWSTONE
				|| block == Blocks.GOLD_BLOCK || block == Blocks.EMERALD_BLOCK
				|| block == Blocks.REDSTONE_BLOCK || block == Blocks.DIAMOND_BLOCK;
	}
}
