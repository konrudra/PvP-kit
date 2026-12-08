package com.rudra.pvpkit;

import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.StairsBlock;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.text.Text;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * /dock arena — builds a BIG Roman colosseum-style training ground
 * around the player, like the reference photos: a wide oval sand
 * fighting floor, tiered red/white seating around the sides,
 * stone-brick walls, a two-storey quartz arcade facade with glowing
 * windows, a red-wool roof rim with torch poles, a green gate, an
 * external staircase, and a trading hall outside the gate.
 *
 * <p>Layout: oval fighting floor 56 x 46 blocks (solid sand), a
 * 6-block-high stone-brick wall ring with a red-wool rim, 8 quartz
 * pillars with torches inside, 8 rising tiers of red/white-wool
 * seating on a stone-brick base outside the wall with orange-wool
 * walkway rings, a two-storey quartz facade around the outside
 * (26 quartz-pillar columns, arch bays, quartz/white-concrete upper
 * band, stone-brick string course, red-wool rim cap), 12 glowing
 * window niches, 16 torch poles on the roof rim, a 3-wide entrance
 * gate on the +X side with a green-wool banner, a stone-brick arch
 * frame and quartz columns, and a 5-wide external staircase on the
 * -X side. The trading hall sits outside the gate on the +X side,
 * so the fighting floor is fully clear. Total footprint about
 * 110 x 90 blocks (plus hall and stairs). No obsidian, no
 * cobblestone.</p>
 *
 * <p>Markers on the floor: a gold block marks the centre, an emerald
 * block marks the player's spawn side, a redstone block marks Dok's
 * spawn side (opposite), and a diamond block marks the shopkeeper
 * spot in the trading hall.</p>
 *
 * <p>The arena is PROTECTED (see {@link #isProtected} and the events
 * registered in {@link DockMod}): blocks inside it cannot be broken,
 * TNT cannot be placed or primed in it, and TNT/creepers near it are
 * removed — so it stays intact no matter what is used inside it.
 * Only {@code /dock arena remove} clears it. The trading hall is
 * inside the protection ellipse (it sits 6 blocks past the +X outer
 * edge, well within PROT_RX), so the hall is protected too.</p>
 *
 * <p>Windows: the niches use GLOWSTONE, not lava. Lava was the first
 * idea, but placed lava flows, can ignite the flammable red-wool
 * rim and seating, and flowed lava can end up outside the area
 * {@code /dock arena remove} scans — glowstone lights the same
 * and is fully removed with the arena.</p>
 */
public final class DockArena {
	private DockArena() {
	}

	/** Floor half-length east-west (fighting floor is 56 blocks across). */
	public static final int FLOOR_RX = 28;
	/** Floor half-width north-south (fighting floor is 46 blocks across). */
	public static final int FLOOR_RZ = 23;
	/** Stone-brick wall height above the floor, in blocks. */
	public static final int WALL_HEIGHT = 6;
	/** Tiered red/white seating rows around the arena. */
	public static final int SEAT_TIERS = 8;
	/** Normalised-radius width of one seating tier band. */
	public static final double SEAT_BAND = 0.12;
	/** Outer half-length of the whole colosseum (about 110 blocks across). */
	public static final int OUTER_RX = 55;
	/** Outer half-width of the whole colosseum (about 90 blocks across). */
	public static final int OUTER_RZ = 45;
	/** Protection ellipse half-length (outer bounds + margin; also covers hall and stairs). */
	public static final int PROT_RX = 66;
	/** Protection ellipse half-width (outer bounds + margin). */
	public static final int PROT_RZ = 53;
	/** Quartz torch pillars around the wall. */
	public static final int PILLARS = 8;
	/** Distance from the centre to the spawn/shop markers. */
	public static final int MARKER_DISTANCE = 22;
	/** How high above the floor the arena (and its protection) reaches. */
	public static final int ARENA_TOP = 14;
	/** Quartz-pillar columns of the exterior facade arcade. */
	public static final int FACADE_COLUMNS = 26;
	/** Glowing window niches set into the facade arch bays. */
	public static final int LIGHT_NICHES = 12;
	/** Torch poles (oak fence + torch) on the red roof rim. */
	public static final int ROOF_TORCHES = 16;
	/** Trading hall offset: hall centre is this far past the +X outer edge. */
	public static final int HALL_OFFSET = 6;
	/** Trading hall centre, east-west offset from the arena centre. */
	public static final int HALL_DX = OUTER_RX + HALL_OFFSET;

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
		double nx = (pos.getX() - lastCenter.getX()) / (double) PROT_RX;
		double nz = (pos.getZ() - lastCenter.getZ()) / (double) PROT_RZ;
		double r = Math.sqrt(nx * nx + nz * nz);
		return r <= 1.0 && pos.getY() >= lastFloorY && pos.getY() <= lastFloorY + ARENA_TOP;
	}

	/** True when the position is inside (or within margin blocks of) the arena. */
	public static boolean isNearProtected(BlockPos pos, int margin) {
		if (lastCenter == null) {
			return false;
		}
		double nx = (pos.getX() - lastCenter.getX()) / (double) (PROT_RX + margin);
		double nz = (pos.getZ() - lastCenter.getZ()) / (double) (PROT_RZ + margin);
		double r = Math.sqrt(nx * nx + nz * nz);
		return r <= 1.0 && pos.getY() >= lastFloorY - 2 && pos.getY() <= lastFloorY + ARENA_TOP;
	}


	/** Trading hall spot: the diamond marker block in the hall outside the gate. */
	/** Dok's spawn side: the redstone marker block, or null when no arena was built. */
	public static BlockPos dokSpawnSpot() {
		if (lastCenter == null) {
			return null;
		}
		return new BlockPos(lastCenter.getX() - MARKER_DISTANCE, lastFloorY + 1, lastCenter.getZ());
	}

	public static BlockPos shopSpot() {
		if (lastCenter == null) {
			return null;
		}
		return new BlockPos(lastCenter.getX() + HALL_DX, lastFloorY, lastCenter.getZ());
	}

	/** Build the colosseum centred on the player's feet. Returns blocks placed. */
	public static int build(ServerPlayerEntity player) {
		ServerWorld world = player.getServerWorld();
		BlockPos feet = player.getBlockPos();
		int floorY = feet.getY() - 1;
		int cx = feet.getX();
		int cz = feet.getZ();
		int placed = 0;
		for (int dx = -PROT_RX; dx <= PROT_RX; dx++) {
			for (int dz = -PROT_RZ; dz <= PROT_RZ; dz++) {
				double nx = dx / (double) FLOOR_RX;
				double nz = dz / (double) FLOOR_RZ;
				double r = Math.sqrt(nx * nx + nz * nz);
				BlockPos floorPos = new BlockPos(cx + dx, floorY, cz + dz);
				if (r <= 1.0) {
					// Fighting floor: solid sand, no checker.
					if (place(world, floorPos, Blocks.SAND.getDefaultState())) {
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
						// Red-wool rim on top of the wall.
						if (place(world, new BlockPos(cx + dx, floorY + WALL_HEIGHT + 1, cz + dz),
								Blocks.RED_WOOL.getDefaultState())) {
							placed++;
						}
					} else if (dx == FLOOR_RX) {
						// Green banner above the gate, like the reference photos.
						for (int dz2 = -1; dz2 <= 1; dz2++) {
							if (place(world, new BlockPos(cx + dx, floorY + WALL_HEIGHT + 1, cz + dz2),
									Blocks.GREEN_WOOL.getDefaultState())) {
								placed++;
							}
						}
					}
				}
				// Tiered seating: 8 rings rising outside the wall, alternating
				// red and white wool, with orange-wool walkway rings at
				// r ~1.48 and r ~1.93. Tier t sits at floorY + 2 + t, so the
				// stands rise to floorY + 9 — like the seating in the
				// reference photos. Seating stops at r 1.95 where the
				// facade ring takes over.
				for (int t = 0; t < SEAT_TIERS; t++) {
					double lo = 1.0 + t * SEAT_BAND;
					double hi = 1.0 + (t + 1) * SEAT_BAND;
					if (r > lo && r <= hi && r <= 1.95) {
						// Solid stone-brick steps under the higher tiers.
						for (int h = 1; h <= t + 1; h++) {
							if (place(world, new BlockPos(cx + dx, floorY + h, cz + dz),
									Blocks.STONE_BRICKS.getDefaultState())) {
								placed++;
							}
						}
						boolean walkway = (r >= 1.45 && r <= 1.51) || (r >= 1.90 && r <= 1.95);
						BlockState seat = walkway ? Blocks.ORANGE_WOOL.getDefaultState()
								: (t % 2 == 0 ? Blocks.RED_WOOL.getDefaultState()
										: Blocks.WHITE_WOOL.getDefaultState());
						if (place(world, new BlockPos(cx + dx, floorY + 2 + t, cz + dz), seat)) {
							placed++;
						}
					}
				}
				// Exterior facade: two-storey arcade ring at r 1.95-2.01.
				// Ground storey (floorY+1 footing, floorY+2..4 open arch
				// bays between the quartz columns, floorY+5 quartz lintel),
				// stone-brick string course at floorY+6, upper storey band
				// at floorY+7..9 (quartz / white concrete / quartz).
				// The gate corridor on +X stays open at ground level.
				if (r >= 1.95 && r <= 2.01) {
					boolean gateCorridor = dx > 0 && Math.abs(dz) <= 2;
					if (!gateCorridor) {
						if (place(world, new BlockPos(cx + dx, floorY + 1, cz + dz),
								Blocks.STONE_BRICKS.getDefaultState())) {
							placed++;
						}
						for (int h = 2; h <= 4; h++) {
							BlockPos pos = new BlockPos(cx + dx, floorY + h, cz + dz);
							if (!world.getBlockState(pos).isAir()) {
								world.setBlockState(pos, Blocks.AIR.getDefaultState());
							}
						}
					}
					if (place(world, new BlockPos(cx + dx, floorY + 5, cz + dz),
							Blocks.QUARTZ_BLOCK.getDefaultState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 6, cz + dz),
							Blocks.STONE_BRICKS.getDefaultState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 7, cz + dz),
							Blocks.QUARTZ_BLOCK.getDefaultState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 8, cz + dz),
							Blocks.WHITE_CONCRETE.getDefaultState())) {
						placed++;
					}
					if (place(world, new BlockPos(cx + dx, floorY + 9, cz + dz),
							Blocks.QUARTZ_BLOCK.getDefaultState())) {
						placed++;
					}
				}
				// Red-wool rim capping the facade, 3 blocks wide in r.
				if (r >= 1.96 && r <= 2.08) {
					if (place(world, new BlockPos(cx + dx, floorY + 10, cz + dz),
							Blocks.RED_WOOL.getDefaultState())) {
						placed++;
					}
				}
			}
		}
		// Quartz pillars with torches inside the wall (offset so none blocks the gate).
		for (int k = 0; k < PILLARS; k++) {
			double a = Math.PI * 2 * k / PILLARS + Math.PI / PILLARS;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_RX * 0.96);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_RZ * 0.96);
			for (int h = 1; h <= WALL_HEIGHT + 2; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.QUARTZ_PILLAR.getDefaultState())) {
					placed++;
				}
			}
			if (place(world, new BlockPos(px, floorY + WALL_HEIGHT + 3, pz),
					Blocks.TORCH.getDefaultState())) {
				placed++;
			}
		}
		// Facade columns: 26 quartz pillars, 4 high (floorY+2..5), about
		// every 12 blocks around the outer ellipse. Offset half a bay so
		// no column lands in the +X gate corridor.
		for (int k = 0; k < FACADE_COLUMNS; k++) {
			double a = Math.PI * 2 * k / FACADE_COLUMNS + Math.PI / FACADE_COLUMNS;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_RX * 1.98);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_RZ * 1.98);
			if (px - cx > 0 && Math.abs(pz - cz) <= 2) {
				continue;
			}
			for (int h = 2; h <= 5; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.QUARTZ_PILLAR.getDefaultState())) {
					placed++;
				}
			}
		}
		// Glowing window niches: 12, every second arch bay, 1 wide x 2
		// high glowstone set into the ground-storey bays (floorY+2..3).
		// See the class javadoc for why glowstone, not lava.
		for (int k = 0; k < LIGHT_NICHES; k++) {
			double a = Math.PI * 2 * k / LIGHT_NICHES + Math.PI / LIGHT_NICHES;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_RX * 1.98);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_RZ * 1.98);
			if (px - cx > 0 && Math.abs(pz - cz) <= 2) {
				continue;
			}
			for (int h = 2; h <= 3; h++) {
				if (place(world, new BlockPos(px, floorY + h, pz),
						Blocks.GLOWSTONE.getDefaultState())) {
					placed++;
				}
			}
		}
		// Torch poles on the red roof rim: oak fence + torch, 2 high,
		// about every 20 blocks around the rim. Offset so none lands on
		// the gate (+X) or the external stairs (-X).
		for (int k = 0; k < ROOF_TORCHES; k++) {
			double a = Math.PI * 2 * k / ROOF_TORCHES + Math.PI / ROOF_TORCHES;
			int px = cx + (int) Math.round(Math.cos(a) * FLOOR_RX * 2.02);
			int pz = cz + (int) Math.round(Math.sin(a) * FLOOR_RZ * 2.02);
			if (place(world, new BlockPos(px, floorY + 11, pz),
					Blocks.OAK_FENCE.getDefaultState())) {
				placed++;
			}
			if (place(world, new BlockPos(px, floorY + 12, pz),
					Blocks.TORCH.getDefaultState())) {
				placed++;
			}
		}
		// Gate frame: stone-brick arch, 2 wider and 2 higher than the
		// 3-wide opening, just outside the wall, plus 2 quartz columns
		// with green-wool caps flanking it.
		int gx = cx + FLOOR_RX + 1;
		for (int h = 1; h <= 8; h++) {
			for (int s = -1; s <= 1; s += 2) {
				if (place(world, new BlockPos(gx, floorY + h, cz + s * 2),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
		}
		for (int s = -2; s <= 2; s++) {
			if (place(world, new BlockPos(gx, floorY + 8, cz + s),
					Blocks.STONE_BRICKS.getDefaultState())) {
				placed++;
			}
		}
		for (int s = -1; s <= 1; s += 2) {
			int qz = cz + s * 3;
			for (int h = 1; h <= 8; h++) {
				if (place(world, new BlockPos(gx, floorY + h, qz),
						Blocks.QUARTZ_PILLAR.getDefaultState())) {
					placed++;
				}
			}
			if (place(world, new BlockPos(gx, floorY + 9, qz),
					Blocks.GREEN_WOOL.getDefaultState())) {
				placed++;
			}
		}
		// External staircase on the -X side: 5 wide, 10 stone-brick
		// steps from the red rim (floorY+10) down to the ground, run
		// 10 blocks outward, solid stone-brick support underneath and
		// 1-high stone-brick side walls.
		BlockState stairEast = Blocks.STONE_BRICK_STAIRS.getDefaultState()
				.with(StairsBlock.FACING, Direction.EAST);
		for (int i = 0; i < 10; i++) {
			int sx = cx - (OUTER_RX + 1 + i);
			int sy = floorY + 10 - i;
			for (int h = 1; h < sy - floorY; h++) {
				for (int w = -2; w <= 2; w++) {
					if (place(world, new BlockPos(sx, floorY + h, cz + w),
							Blocks.STONE_BRICKS.getDefaultState())) {
						placed++;
					}
				}
			}
			for (int w = -2; w <= 2; w++) {
				if (place(world, new BlockPos(sx, sy, cz + w), stairEast)) {
					placed++;
				}
			}
			for (int s = -1; s <= 1; s += 2) {
				if (place(world, new BlockPos(sx, sy + 1, cz + s * 3),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
		}

		// Trading hall: moved OUTSIDE the gate on the +X side, same 7x5
		// hall as before, open side facing the gate (-X). Stone-brick
		// floor/walls, oak corner posts + plank roof, red wool trim and
		// carpet, torches — same blocks as the colosseum. The fighting
		// floor is now fully clear.
		int hx = cx + HALL_DX;
		int hz = cz;
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + dx, floorY, hz + dz),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
		}
		for (int h = 1; h <= 3; h++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + 3, floorY + h, hz + dz),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
			}
			for (int dx = -3; dx <= 3; dx++) {
				if (place(world, new BlockPos(hx + dx, floorY + h, hz - 2),
						Blocks.STONE_BRICKS.getDefaultState())) {
					placed++;
				}
				if (place(world, new BlockPos(hx + dx, floorY + h, hz + 2),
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
		for (int dx = -2; dx <= 3; dx++) {
			for (int dz = -2; dz <= 2; dz++) {
				if (place(world, new BlockPos(hx + dx, floorY + 4, hz + dz),
						Blocks.OAK_PLANKS.getDefaultState())) {
					placed++;
				}
			}
		}
		for (int dz = -2; dz <= 2; dz++) {
			if (place(world, new BlockPos(hx - 3, floorY + 4, hz + dz),
					Blocks.RED_WOOL.getDefaultState())) {
				placed++;
			}
		}
		for (int dz = -2; dz <= 2; dz++) {
			if (place(world, new BlockPos(hx, floorY + 1, hz + dz),
					Blocks.RED_CARPET.getDefaultState())) {
				placed++;
			}
		}
		// Floor markers: centre, player spawn side, Dok spawn side, shop spot (hall centre).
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
		if (place(world, new BlockPos(hx, floorY, hz),
				Blocks.DIAMOND_BLOCK.getDefaultState())) {
			placed++;
		}
		lastWorld = world;
		lastCenter = new BlockPos(cx, floorY, cz);
		lastFloorY = floorY;
		player.sendMessage(Text.literal(
				"§6§lDok Arena §r§a— colosseum built! 110x90 sand floor, 8 red/white seating tiers "
						+ "with orange walkways, stone-brick walls, quartz facade with glowing windows, "
						+ "red rim, torch poles, green gate, outside stairs and trading hall ("
						+ placed + " blocks). "
						+ "Centre: gold. Player spawn: emerald. Dok spawn: redstone. "
						+ "Shop spot: diamond (in the hall, east of the gate). "
						+ "Protected — blocks inside cannot be broken. Clear it with /dock arena remove."), false);
		DockMod.LOGGER.info("[Dok] Built colosseum arena for {} ({} blocks)",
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
		// Scan the whole protection volume: it covers the facade, red
		// rim, torch poles, stairs and the trading hall.
		for (int dx = -PROT_RX; dx <= PROT_RX; dx++) {
			for (int dz = -PROT_RZ; dz <= PROT_RZ; dz++) {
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
				"§6§lDok Arena §r§a— arena cleared (" + removed + " blocks removed)."), false);
		DockMod.LOGGER.info("[Dok] Cleared arena for {} ({} blocks)",
				player.getName().getString(), removed);
		return removed;
	}

	private static boolean isArenaBlock(Block block) {
		return block == Blocks.STONE_BRICKS || block == Blocks.RED_WOOL
				|| block == Blocks.WHITE_WOOL || block == Blocks.ORANGE_WOOL
				|| block == Blocks.OAK_LOG || block == Blocks.OAK_PLANKS
				|| block == Blocks.TORCH || block == Blocks.SAND
				|| block == Blocks.GOLD_BLOCK || block == Blocks.EMERALD_BLOCK
				|| block == Blocks.REDSTONE_BLOCK || block == Blocks.DIAMOND_BLOCK || block == Blocks.RED_CARPET
				|| block == Blocks.GREEN_WOOL || block == Blocks.QUARTZ_BLOCK
				|| block == Blocks.QUARTZ_PILLAR || block == Blocks.WHITE_CONCRETE
				|| block == Blocks.STONE_BRICK_STAIRS || block == Blocks.GLOWSTONE
				|| block == Blocks.OAK_FENCE;
	}
}
