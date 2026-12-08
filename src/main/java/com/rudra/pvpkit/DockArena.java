package com.rudra.pvpkit;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;

/**
 * /dock arena — builds a BIG Roman colosseum-style training ground
 * around the player, like the reference images: a wide oval dirt/stone
 * fighting floor, tiered red seating around the sides, stone-brick
 * walls, oak wood beams/trim and torches, and an entrance gate.
 *
 * <p>Layout: oval floor 68 x 52 blocks (dirt/stone checker), a
 * 6-block-high stone-brick wall ring with an oak-plank rim, 8 oak-log
 * pillars with torches, 3 rising tiers of red-wool seating on a
 * stone-brick base outside the wall, and a 3-wide entrance gate on
 * the +X side. No obsidian, no cobblestone.</p>
 *
 * <p>Markers on the floor: a gold block marks the centre, an emerald
 * block marks the player's spawn side, a redstone block marks Dock's
 * spawn side (opposite), and a diamond block marks the shopkeeper spot
 * at the edge.</p>
 *
 * <p>The arena is PROTECTED (see {@link #isProtected} and the events
 * registered in {@link DockMod}): blocks inside it cannot be broken,
 * TNT cannot be placed or primed in it, and TNT/creepers near it are
 * removed — so it stays intact no matter what is used inside it.
 * Only {@code /dock arena remove} clears it.</p>
 */
public final class DockArena {
	private DockArena() {
	}

	/** Floor half-length east-west (floor is 68 blocks across). */
	public static final int FLOOR_RX = 34;
	/** Floor half-width north-south (floor is 52 blocks across). */
	public static final int FLOOR_RZ = 26;
	/** Stone-brick wall height above the floor, in blocks. */
	public static final int WALL_HEIGHT = 6;
	/** Tiered red seating rows around the arena. */
	public static final int SEAT_TIERS = 3;
	/** Distance from the centre to the spawn/shop markers. */
	public static final int MARKER_DISTANCE = 22;
	/** How high above the floor the arena (and its protection) reaches. */
	public static final int ARENA_TOP = 12;

	private static ServerWorld lastWorld = null;
	private static BlockPos lastCenter = null;
	private static int lastFloorY = 0;

	private static boolean place(ServerWorld world, BlockPos pos, BlockState state) {
		return world.setBlockState(pos, state);
	}

	/** True when the position is inside the protected arena volume. */
	public static boolean isProtected(BlockPos pos) {
		if (lastCenter == null) {
			return false;
		}
		double nx = (pos.getX() - lastCenter.getX()) / (double) (FLOOR_RX + 8);
		double nz = (pos.getZ() - lastCenter.getZ()) / (double) (FLOOR_RZ + 8);
		double r = Math.sqrt(nx * nx + nz * nz);
		return r <= 1.0 && pos.getY() >= lastFloorY && pos.getY() <= lastFloorY + ARENA_TOP;
	}

	/** True when the position is inside (or within margin blocks of) the arena. */
	public static boolean isNearProtected(BlockPos pos, int margin) {
		if (lastCenter == null) {
			return false;
		}
		double nx = (pos.getX() - lastCenter.getX()) / (double) (FLOOR_RX + 8 + margin);
		double nz = (pos.getZ() - lastCenter.getZ()) / (double) (FLOOR_RZ + 8 + margin);
		double r = Math.sqrt(nx * nx + nz * nz);
		return r <= 1.0 && pos.getY() >= lastFloorY - 2 && pos.getY() <= lastFloorY + ARENA_TOP;
	}


	/** Trading hall spot: the diamond marker block, or null when no arena was built. */
	public static BlockPos shopSpot() {
		if (lastCenter == null) {
			return null;
		}
		return new BlockPos(lastCenter.getX(), lastFloorY, lastCenter.getZ() + 20);
	}

	/** Build the colosseum centred on the player's feet. Returns blocks placed. */
	public static int build(ServerPlayerEntity player) {
		ServerWorld world = player.getServerWorld();
		BlockPos feet = player.getBlockPos();
		int floorY = feet.getY() - 1;
		int cx = feet.getX();
		int cz = feet.getZ();
		int placed = 0;
		for (int dx = -(FLOOR_RX + 9); dx <= FLOOR_RX + 9; dx++) {
			for (int dz = -(FLOOR_RZ + 9); dz <= FLOOR_RZ + 9; dz++) {
				double nx = dx / (double) FLOOR_RX;
				double nz = dz / (double) FLOOR_RZ;
				double r = Math.sqrt(nx * nx + nz * nz);
				BlockPos floorPos = new BlockPos(cx + dx, floorY, cz + dz);
				if (r <= 1.0) {
					// Fighting floor: dirt/stone checker, like the reference images.
					BlockState floor = ((dx + dz) & 1) == 0
							? Blocks.DIRT.getDefaultState() : Blocks.STONE.getDefaultState();
					if (place(world, floorPos, floor)) {
						placed++;
					}
					// Clear the inside so the fight area is open.
					for (int h = 1; h <= 6; h++) {
						BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
						if (!world.getBlockState(pos).isAir()) {
							world.setBlockState(pos, Blocks.AIR.getDefaultState());
						}
					}
				} else if (r <= 1.22) {
					// Stone-brick skirt the seating stands on.
					if (place(world, floorPos, Blocks.STONE_BRICKS.getDefaultState())) {
						placed++;
					}
				}
				if (r > 0.93 && r <= 1.0) {
					// Wall ring, with a 3-wide entrance gate on the +X side.
					boolean gate = dx > 0 && Math.abs(dz) <= 1;
					if (!gate) {
						for (int h = 1; h <= WALL_HEIGHT; h++) {
							if (place(world, new BlockPos(cx + dx, floorY + h, cz + dz),
									Blocks.STONE_BRICKS.getDefaultState())) {
								placed++;
							}
						}
						// Oak plank rim on top of the wall.
						if (place(world, new BlockPos(cx + dx, floorY + WALL_HEIGHT + 1, cz + dz),
								Blocks.OAK_PLANKS.getDefaultState())) {
							placed++;
						}
					}
				}
				// Tiered red seating: rings rising outside the wall.
				for (int t = 0; t < SEAT_TIERS; t++) {
					double lo = 1.0 + t * 0.07;
					double hi = 1.0 + (t + 1) * 0.07;
					if (r > lo && r <= hi) {
						// Solid stone-brick steps under the higher tiers.
						for (int h = 1; h <= t; h++) {
							if (place(world, new BlockPos(cx + dx, floorY + h, cz + dz),
									Blocks.STONE_BRICKS.getDefaultState())) {
								placed++;
							}
						}
						if (place(world, new BlockPos(cx + dx, floorY + 1 + t, cz + dz),
								Blocks.RED_WOOL.getDefaultState())) {
							placed++;
						}
					}
				}
			}
		}
		// Oak pillars with torches around the wall (offset so none blocks the gate).
		for (int k = 0; k < 8; k++) {
			double a = Math.PI * k / 4.0 + Math.PI / 8.0;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_RX * 0.96);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_RZ * 0.96);
			for (int h = 1; h <= WALL_HEIGHT + 2; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.OAK_LOG.getDefaultState())) {
					placed++;
				}
			}
			if (place(world, new BlockPos(px, floorY + WALL_HEIGHT + 3, pz),
					Blocks.TORCH.getDefaultState())) {
				placed++;
			}
		}
		// Oak gate posts at the +X entrance.
		for (int s = -1; s <= 1; s += 2) {
			int gx = cx + FLOOR_RX;
			int gz = cz + s * 2;
			for (int h = 1; h <= WALL_HEIGHT + 2; h++) {
				if (place(world, new BlockPos(gx, floorY + h, gz),
						Blocks.OAK_LOG.getDefaultState())) {
					placed++;
				}
			}
		}

		// Trading hall: a small shop by the diamond marker (shop spot).
		// Stone-brick floor/walls, oak corner posts + plank roof, red
		// wool trim and carpet, torches — same blocks as the colosseum.
		int hx = cx;
		int hz = cz + 20;
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + dx, floorY, hz + dz),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
		}
		for (int h = 1; h <= 3; h++) {
			for (int dx = -3; dx <= 3; dx++) {
				if (place(world, new BlockPos(hx + dx, floorY + h, hz + 2),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx - 3, floorY + h, hz + dz),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
				if (place(world, new BlockPos(hx + 3, floorY + h, hz + dz),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
		}
		for (int sx = -3; sx <= 3; sx += 6) {
			for (int sz = -2; sz <= 2; sz += 4) {
				for (int h = 1; h <= 4; h++) {
					if (place(world, new BlockPos(hx + sx, floorY + h, hz + sz),
							Blocks.OAK_LOG.getDefaultState())) {
						placed++;
					}
				}
				if (place(world, new BlockPos(hx + sx, floorY + 5, hz + sz),
						Blocks.TORCH.getDefaultState())) {
					placed++;
				}
			}
		}
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -1; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + dx, floorY + 4, hz + dz),
						Blocks.OAK_PLANKS.getDefaultState())) {
					placed++;
				}
			}
			if (place(world, new BlockPos(hx + dx, floorY + 4, hz - 2),
					Blocks.RED_WOOL.getDefaultState())) {
				placed++;
			}
		}
		for (int dx = -2; dx <= 2; dx++) {
			if (place(world, new BlockPos(hx + dx, floorY + 1, hz),
					Blocks.RED_CARPET.getDefaultState())) {
				placed++;
			}
		}
		// Floor markers: centre, player spawn side, Dock spawn side, shop spot.
		if (place(world, new BlockPos(cx, floorY, cz), Blocks.GOLD_BLOCK.getDefaultState())) {
			placed++;
		}
		if (place(world, new BlockPos(cx + MARKER_DISTANCE, floorY, cz),
				Blocks.EMERALD_BLOCK.getDefaultState())) {
			placed++;
		}
		if (place(world, new BlockPos(cx - MARKER_DISTANCE, floorY, cz),
				Blocks.REDSTONE_BLOCK.getDefaultState())) {
			placed++;
		}
		if (place(world, new BlockPos(cx, floorY, cz + 20),
				Blocks.DIAMOND_BLOCK.getDefaultState())) {
			placed++;
		}
		lastWorld = world;
		lastCenter = new BlockPos(cx, floorY, cz);
		lastFloorY = floorY;
		player.sendMessage(Text.literal(
				"§6§lDock Arena §r§a— colosseum built! 68x52 dirt/stone floor, 3 red seating tiers, "
						+ "stone-brick walls, oak trim, torches, entrance gate (" + placed + " blocks). "
						+ "Centre: gold. Player spawn: emerald. Dock spawn: redstone. Shop spot: diamond. "
						+ "Protected — blocks inside cannot be broken. Clear it with /dock arena remove."), false);
		DockMod.LOGGER.info("[Dock] Built colosseum arena for {} ({} blocks)",
				player.getName().getString(), placed);
		return placed;
	}

	/**
	 * Clear the last arena built in this session. Only arena blocks are
	 * removed, so the player's own builds are never touched.
	 * Returns blocks removed, or 0 if no arena was recorded.
	 */
	public static int remove(ServerPlayerEntity player) {
		if (lastWorld == null || lastCenter == null) {
			player.sendMessage(Text.literal(
					"§cNo arena built yet in this session — build one with /dock arena first."), false);
			return 0;
		}
		ServerWorld world = lastWorld;
		int cx = lastCenter.getX();
		int cz = lastCenter.getZ();
		int floorY = lastFloorY;
		int removed = 0;
		for (int dx = -(FLOOR_RX + 9); dx <= FLOOR_RX + 9; dx++) {
			for (int dz = -(FLOOR_RZ + 9); dz <= FLOOR_RZ + 9; dz++) {
				for (int h = 0; h <= ARENA_TOP; h++) {
					BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
					if (isArenaBlock(world.getBlockState(pos).getBlock())) {
						world.setBlockState(pos, Blocks.AIR.getDefaultState());
						removed++;
					}
				}
			}
		}
		lastWorld = null;
		lastCenter = null;
		player.sendMessage(Text.literal(
				"§6§lDock Arena §r§a— arena cleared (" + removed + " blocks removed)."), false);
		DockMod.LOGGER.info("[Dock] Cleared arena for {} ({} blocks)",
				player.getName().getString(), removed);
		return removed;
	}

	private static boolean isArenaBlock(Block block) {
		return block == Blocks.STONE_BRICKS || block == Blocks.RED_WOOL
				|| block == Blocks.OAK_LOG || block == Blocks.OAK_PLANKS
				|| block == Blocks.TORCH || block == Blocks.DIRT || block == Blocks.STONE
				|| block == Blocks.GOLD_BLOCK || block == Blocks.EMERALD_BLOCK
				|| block == Blocks.REDSTONE_BLOCK || block == Blocks.DIAMOND_BLOCK || block == Blocks.RED_CARPET;
	}
}
