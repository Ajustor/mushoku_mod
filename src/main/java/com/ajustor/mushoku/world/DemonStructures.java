package com.ajustor.mushoku.world;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.registry.MkBlocks;
import com.ajustor.mushoku.registry.MkCharacters;
import com.mojang.serialization.MapCodec;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.storage.loot.LootTable;

/**
 * Les lieux du continent démon, bâtis bloc à bloc à la génération :
 * <ul>
 * <li>les <b>villages Migurd</b>, des huttes de bois autour d'un feu, comme celui où Roxy a grandi ;</li>
 * <li>le <b>château de Kishirika</b>, l'impératrice démon : une enceinte noire, quatre tours, un donjon et
 * un trône, gardés par des guerriers démons ;</li>
 * <li>des <b>ruines anciennes</b> dans les terres désolées, avec un cercle magique encore actif et un coffre.</li>
 * </ul>
 */
public final class DemonStructures {
	public static final ResourceKey<LootTable> RUIN_LOOT = ResourceKey.create(Registries.LOOT_TABLE, Mushoku.id("chests/demon_ruin"));
	public static final ResourceKey<LootTable> CASTLE_LOOT = ResourceKey.create(Registries.LOOT_TABLE, Mushoku.id("chests/demon_castle"));

	private DemonStructures() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.FEATURE_TYPE, Mushoku.id("migurd_village"), Village.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, Mushoku.id("demon_castle"), Castle.CODEC);
		Registry.register(BuiltInRegistries.FEATURE_TYPE, Mushoku.id("demon_ruin"), Ruin.CODEC);
	}

	// ---- Outils ----------------------------------------------------------------------------------

	private static void set(WorldGenLevel level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
	}

	private static int surface(WorldGenLevel level, int x, int z) {
		return level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
	}

	/** Le terrain sous l'emprise est-il assez plat, et pas sous l'eau ? */
	private static boolean buildable(WorldGenLevel level, BlockPos center, int half, int maxStep) {
		int y = surface(level, center.getX(), center.getZ());
		for (int dx = -half; dx <= half; dx += Math.max(1, half / 2)) {
			for (int dz = -half; dz <= half; dz += Math.max(1, half / 2)) {
				int h = surface(level, center.getX() + dx, center.getZ() + dz);
				if (Math.abs(h - y) > maxStep || !level.getFluidState(new BlockPos(center.getX() + dx, h - 1, center.getZ() + dz)).isEmpty()) {
					return false;
				}
			}
		}
		return true;
	}

	/** Une dalle à la hauteur y : fondations jusqu'au sol, et de l'air au-dessus. */
	private static void platform(WorldGenLevel level, BlockPos center, int half, int y, BlockState floor, BlockState fill, int clear) {
		for (int dx = -half; dx <= half; dx++) {
			for (int dz = -half; dz <= half; dz++) {
				int x = center.getX() + dx, z = center.getZ() + dz;
				set(level, new BlockPos(x, y, z), floor);
				for (int d = 1; d <= 8; d++) {
					BlockPos below = new BlockPos(x, y - d, z);
					BlockState s = level.getBlockState(below);
					if (!s.isAir() && s.getFluidState().isEmpty() && !s.canBeReplaced()) {
						break;
					}
					set(level, below, fill);
				}
				for (int h = 1; h <= clear; h++) {
					set(level, new BlockPos(x, y + h, z), Blocks.AIR.defaultBlockState());
				}
			}
		}
	}

	private static void chest(WorldGenLevel level, BlockPos pos, Direction facing, ResourceKey<LootTable> loot, RandomSource random) {
		set(level, pos, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, facing));
		if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity chest) {
			chest.setLootTable(loot);
			chest.setLootTableSeed(random.nextLong());
		}
	}

	/** Une ruine sur HYDRA_CHANCE est gardée par une hydre de manatite. */
	public static final int HYDRA_CHANCE = 8;

	private static void spawnBeast(WorldGenLevel level, com.ajustor.mushoku.monster.Beast beast, BlockPos pos) {
		Entity e = com.ajustor.mushoku.registry.MkBeasts.type(beast).create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (e instanceof net.minecraft.world.entity.Mob mob) {
			mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
			mob.setPersistenceRequired();
			level.addFreshEntityWithPassengers(mob);
		}
	}

	private static void spawn(WorldGenLevel level, NovelCharacter c, BlockPos pos) {
		Entity e = MkCharacters.type(c).create(level.getLevel(), EntitySpawnReason.STRUCTURE);
		if (e != null) {
			e.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
			if (e instanceof net.minecraft.world.entity.Mob mob) {
				mob.setPersistenceRequired();
			}
			level.addFreshEntityWithPassengers(e);
		}
	}

	// ---- Le village Migurd -----------------------------------------------------------------------

	public record Village() implements Feature {
		public static final MapCodec<Village> CODEC = MapCodec.unit(new Village());

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			if (!buildable(level, origin, 10, 4)) {
				return false;
			}
			int y = surface(level, origin.getX(), origin.getZ()) - 1;
			BlockPos center = new BlockPos(origin.getX(), y, origin.getZ());
			// Au centre, le feu du village, cerclé de pierres.
			platform(level, center, 2, y, Blocks.COARSE_DIRT.defaultBlockState(), Blocks.DIRT.defaultBlockState(), 4);
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					if (dx != 0 || dz != 0) {
						set(level, center.offset(dx, 1, dz), Blocks.COBBLESTONE_SLAB.defaultBlockState());
					}
				}
			}
			set(level, center.above(), Blocks.CAMPFIRE.defaultBlockState());
			int huts = 3 + random.nextInt(3);
			double start = random.nextDouble() * Math.PI * 2;
			for (int i = 0; i < huts; i++) {
				double a = start + i * Math.PI * 2 / huts;
				int r = 8 + random.nextInt(3);
				int hx = origin.getX() + (int) Math.round(Math.cos(a) * r), hz = origin.getZ() + (int) Math.round(Math.sin(a) * r);
				int hy = surface(level, hx, hz) - 1;
				hut(level, new BlockPos(hx, hy, hz), Direction.fromYRot(Math.toDegrees(a) + 90).getOpposite(), random);
			}
			for (int i = 0; i < 2 + random.nextInt(3); i++) {
				spawn(level, NovelCharacter.MIGURD, center.offset(random.nextInt(7) - 3, 1, random.nextInt(7) - 3).atY(y + 1));
			}
			return true;
		}

		/** Une hutte de 5 × 5 : murs de planches, poteaux d'angle, toit de dalles en gradins, une porte vers le feu. */
		private static void hut(WorldGenLevel level, BlockPos c, Direction door, RandomSource random) {
			platform(level, c, 2, c.getY(), Blocks.SPRUCE_PLANKS.defaultBlockState(), Blocks.DIRT.defaultBlockState(), 6);
			for (int dx = -2; dx <= 2; dx++) {
				for (int dz = -2; dz <= 2; dz++) {
					boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
					boolean corner = Math.abs(dx) == 2 && Math.abs(dz) == 2;
					for (int h = 1; h <= 3; h++) {
						BlockPos p = c.offset(dx, h, dz);
						if (corner) {
							set(level, p, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState());
						} else if (edge) {
							boolean window = h == 2 && (dx == 0 || dz == 0);
							set(level, p, window ? Blocks.GLASS_PANE.defaultBlockState() : Blocks.SPRUCE_PLANKS.defaultBlockState());
						}
					}
				}
			}
			// La porte : une ouverture de deux blocs du côté du feu.
			BlockPos d = c.relative(door, 2);
			set(level, d.above(1), Blocks.AIR.defaultBlockState());
			set(level, d.above(2), Blocks.AIR.defaultBlockState());
			// Le toit : deux gradins de dalles sombres.
			for (int dx = -3; dx <= 3; dx++) {
				for (int dz = -3; dz <= 3; dz++) {
					set(level, c.offset(dx, 4, dz), Blocks.DARK_OAK_SLAB.defaultBlockState());
				}
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int dz = -1; dz <= 1; dz++) {
					set(level, c.offset(dx, 5, dz), Blocks.DARK_OAK_PLANKS.defaultBlockState());
				}
			}
			// Dedans : un tonneau, une lanterne.
			set(level, c.offset(1, 1, 1), Blocks.BARREL.defaultBlockState());
			set(level, c.offset(-1, 1, -1), random.nextBoolean() ? Blocks.CRAFTING_TABLE.defaultBlockState() : Blocks.COMPOSTER.defaultBlockState());
			set(level, c.offset(0, 3, 0), Blocks.LANTERN.defaultBlockState().setValue(net.minecraft.world.level.block.LanternBlock.HANGING, true));
		}
	}

	// ---- Le château de Kishirika -----------------------------------------------------------------

	public record Castle() implements Feature {
		public static final MapCodec<Castle> CODEC = MapCodec.unit(new Castle());
		private static final int HALF = 12;

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			if (!buildable(level, origin, HALF, 6)) {
				return false;
			}
			int y = surface(level, origin.getX(), origin.getZ()) - 1;
			BlockPos c = new BlockPos(origin.getX(), y, origin.getZ());
			BlockState wall = Blocks.POLISHED_BLACKSTONE_BRICKS.defaultBlockState();
			BlockState tower = Blocks.DEEPSLATE_BRICKS.defaultBlockState();
			BlockState glass = Blocks.STAINED_GLASS.purple().defaultBlockState();
			platform(level, c, HALF, y, Blocks.POLISHED_BLACKSTONE.defaultBlockState(), Blocks.BLACKSTONE.defaultBlockState(), 16);
			// L'enceinte, crénelée, percée d'une porte au sud.
			for (int i = -HALF; i <= HALF; i++) {
				for (int[] side : new int[][] {{i, -HALF}, {i, HALF}, {-HALF, i}, {HALF, i}}) {
					for (int h = 1; h <= 6; h++) {
						set(level, c.offset(side[0], h, side[1]), wall);
					}
					if (Math.floorMod(i, 2) == 0) {
						set(level, c.offset(side[0], 7, side[1]), wall);
					}
				}
			}
			for (int dx = -1; dx <= 1; dx++) {
				for (int h = 1; h <= 4; h++) {
					set(level, c.offset(dx, h, HALF), Blocks.AIR.defaultBlockState());
				}
			}
			// Quatre tours d'angle.
			for (int sx : new int[] {-1, 1}) {
				for (int sz : new int[] {-1, 1}) {
					BlockPos t = c.offset(sx * HALF, 0, sz * HALF);
					for (int dx = -2; dx <= 2; dx++) {
						for (int dz = -2; dz <= 2; dz++) {
							boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
							for (int h = 1; h <= 12; h++) {
								if (edge) {
									set(level, t.offset(dx, h, dz), h % 4 == 2 && (dx == 0 || dz == 0) ? glass : tower);
								} else if (h > 7) {
									set(level, t.offset(dx, h, dz), Blocks.AIR.defaultBlockState());
								}
							}
							if (edge && Math.floorMod(dx + dz, 2) == 0) {
								set(level, t.offset(dx, 13, dz), tower);
							}
						}
					}
					set(level, t.offset(0, 12, 0), Blocks.CRYING_OBSIDIAN.defaultBlockState());
				}
			}
			// Le donjon, et le trône de l'impératrice.
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -4; dz <= 4; dz++) {
					boolean edge = Math.abs(dx) == 4 || Math.abs(dz) == 4;
					for (int h = 1; h <= 9; h++) {
						if (edge) {
							set(level, c.offset(dx, h, dz), h % 4 == 2 && (Math.abs(dx) == 2 || Math.abs(dz) == 2) ? glass : wall);
						}
					}
					set(level, c.offset(dx, 10, dz), Blocks.POLISHED_BLACKSTONE_BRICK_SLAB.defaultBlockState());
				}
			}
			set(level, c.offset(0, 11, 0), Blocks.CRYING_OBSIDIAN.defaultBlockState());
			for (int h = 1; h <= 3; h++) {
				set(level, c.offset(0, h, 4), Blocks.AIR.defaultBlockState());
			}
			// Un tapis violet de la porte au trône.
			for (int z = HALF - 1; z >= -2; z--) {
				set(level, c.offset(0, 1, z), Blocks.CARPET.purple().defaultBlockState());
			}
			set(level, c.offset(0, 1, -3), Blocks.POLISHED_BLACKSTONE_STAIRS.defaultBlockState().setValue(StairBlock.FACING, Direction.SOUTH));
			set(level, c.offset(0, 2, -4), Blocks.AMETHYST_BLOCK.defaultBlockState());
			set(level, c.offset(-1, 1, -3), Blocks.SOUL_LANTERN.defaultBlockState());
			set(level, c.offset(1, 1, -3), Blocks.SOUL_LANTERN.defaultBlockState());
			chest(level, c.offset(2, 1, -3), Direction.SOUTH, CASTLE_LOOT, random);
			// Des gardes dans la cour.
			for (int i = 0; i < 3; i++) {
				spawn(level, NovelCharacter.DEMON_WARRIOR, c.offset(random.nextInt(9) - 4, 1, 6 + random.nextInt(4)));
			}
			return true;
		}
	}

	// ---- Les ruines anciennes --------------------------------------------------------------------

	public record Ruin() implements Feature {
		public static final MapCodec<Ruin> CODEC = MapCodec.unit(new Ruin());

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			if (!buildable(level, origin, 4, 3)) {
				return false;
			}
			int y = surface(level, origin.getX(), origin.getZ()) - 1;
			BlockPos c = new BlockPos(origin.getX(), y, origin.getZ());
			BlockState[] floor = {Blocks.STONE_BRICKS.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(),
					Blocks.MOSSY_STONE_BRICKS.defaultBlockState()};
			for (int dx = -4; dx <= 4; dx++) {
				for (int dz = -4; dz <= 4; dz++) {
					// Le dallage est usé : il manque des pierres sur les bords.
					boolean rim = Math.abs(dx) >= 3 || Math.abs(dz) >= 3;
					if (rim && random.nextFloat() < 0.35f) {
						continue;
					}
					set(level, c.offset(dx, 0, dz), floor[random.nextInt(floor.length)]);
					set(level, c.offset(dx, 1, dz), Blocks.AIR.defaultBlockState());
					set(level, c.offset(dx, 2, dz), Blocks.AIR.defaultBlockState());
				}
			}
			// Quatre colonnes brisées, de hauteurs inégales.
			for (int sx : new int[] {-3, 3}) {
				for (int sz : new int[] {-3, 3}) {
					int height = 1 + random.nextInt(4);
					for (int h = 1; h <= height; h++) {
						set(level, c.offset(sx, h, sz), h == height ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
								: Blocks.STONE_BRICK_WALL.defaultBlockState());
					}
				}
			}
			// Au centre, le cercle des anciens mages, encore actif ; une fois sur quatre, un portail ancien de
			// haut rang, vers un donjon.
			if (random.nextInt(4) == 0) {
				set(level, c.above(), com.ajustor.mushoku.dungeon.GateRuin.gate(random.nextInt(3) == 0
						? com.ajustor.mushoku.dungeon.DungeonRank.SAINT : com.ajustor.mushoku.dungeon.DungeonRank.ADVANCED));
			} else {
				set(level, c.above(), random.nextBoolean() ? MkBlocks.AMPLIFICATION_CIRCLE.defaultBlockState()
						: MkBlocks.SEAL_CIRCLE.defaultBlockState());
			}
			chest(level, c.offset(0, 1, -3), Direction.SOUTH, RUIN_LOOT, random);
			// Parfois, une hydre de manatite garde encore les lieux, comme celle du labyrinthe de téléportation.
			if (random.nextInt(HYDRA_CHANCE) == 0) {
				spawnBeast(level, com.ajustor.mushoku.monster.Beast.MANATITE_HYDRA, c.offset(0, 1, 6));
			}
			return true;
		}
	}
}
