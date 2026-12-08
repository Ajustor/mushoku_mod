package com.ajustor.mushoku.world;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.monster.BeastEntity;
import com.ajustor.mushoku.registry.MkBeasts;
import com.ajustor.mushoku.registry.MkBlocks;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.phys.AABB;

/**
 * Le camp gobelin, dans les plaines, les savanes et les prairies : une clairière de terre battue fermée par une
 * palissade de pieux (quelques crânes plantés dessus), des tentes autour d'un feu, un coffre de butin et un
 * <b>totem</b>. Toute une bande y vit : des gobelins, des archers, un chaman et un hobgobelin, leur chef.
 *
 * <p>Tant que le totem est debout, de nouveaux gobelins arrivent par petits groupes quand un joueur est dans
 * les parages, jusqu'à {@link #CAP} autour du camp. Abattre le totem tarit le camp.
 */
public final class GoblinCamp {
	public static final ResourceKey<LootTable> LOOT = ResourceKey.create(Registries.LOOT_TABLE, Mushoku.id("chests/goblin_camp"));
	public static final ResourceKey<PlacedFeature> PLACED = ResourceKey.create(Registries.PLACED_FEATURE, Mushoku.id("goblin_camp"));
	/** Le nombre de gobelins au-delà duquel le totem n'en appelle plus. */
	public static final int CAP = 8;
	/** Le rayon où l'on compte les gobelins du camp. */
	public static final int RANGE = 24;
	/** Un joueur doit être à cette distance pour que le totem appelle des gobelins. */
	public static final int PLAYER_RANGE = 48;
	private static final int PALISADE = 10;

	@SuppressWarnings("unchecked")
	public static final ResourceKey<Biome>[] BIOMES = new ResourceKey[] {Biomes.PLAINS, Biomes.SUNFLOWER_PLAINS, Biomes.SAVANNA,
			Biomes.SAVANNA_PLATEAU, Biomes.MEADOW};

	private GoblinCamp() {
	}

	public static void register() {
		Registry.register(BuiltInRegistries.FEATURE_TYPE, Mushoku.id("goblin_camp"), Camp.CODEC);
		BiomeModifications.addFeature(BiomeSelectors.includeByKey(BIOMES), GenerationStep.Decoration.VEGETAL_DECORATION, PLACED);
	}

	// ---- Outils ----------------------------------------------------------------------------------

	private static void set(LevelAccessor level, BlockPos pos, BlockState state) {
		level.setBlock(pos, state, Block.UPDATE_CLIENTS);
	}

	/** Le dernier bloc solide d'une colonne (feuillage exclu). */
	private static int ground(LevelAccessor level, int x, int z) {
		return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z) - 1;
	}

	private static boolean flat(WorldGenLevel level, BlockPos center, int half, int maxStep) {
		int y = ground(level, center.getX(), center.getZ());
		for (int dx = -half; dx <= half; dx += 3) {
			for (int dz = -half; dz <= half; dz += 3) {
				int h = ground(level, center.getX() + dx, center.getZ() + dz);
				if (Math.abs(h - y) > maxStep || !level.getFluidState(new BlockPos(center.getX() + dx, h, center.getZ() + dz)).isEmpty()
						|| !level.getFluidState(new BlockPos(center.getX() + dx, h + 1, center.getZ() + dz)).isEmpty()) {
					return false;
				}
			}
		}
		return true;
	}

	private static Beast pick(RandomSource random) {
		int r = random.nextInt(20);
		return r < 12 ? Beast.GOBLIN : r < 17 ? Beast.GOBLIN_ARCHER : Beast.GOBLIN_SHAMAN;
	}

	/** Les gobelins autour d'un point. */
	public static int census(ServerLevel level, BlockPos center) {
		return level.getEntitiesOfClass(BeastEntity.class, new AABB(center).inflate(RANGE, 12, RANGE),
				e -> e.isAlive() && e.beast().goblin()).size();
	}

	private static BeastEntity spawn(ServerLevel level, LevelAccessor writer, Beast beast, BlockPos pos, EntitySpawnReason reason,
			RandomSource random) {
		EntityType<BeastEntity> type = MkBeasts.type(beast);
		BeastEntity mob = type.create(level, reason);
		if (mob == null) {
			return null;
		}
		mob.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, random.nextFloat() * 360, 0);
		if (writer instanceof WorldGenLevel gen) {
			mob.setPersistenceRequired();
			gen.addFreshEntityWithPassengers(mob);
		} else {
			level.addFreshEntity(mob);
		}
		return mob;
	}

	/**
	 * Le totem appelle un petit groupe de gobelins si un joueur rôde et que le camp n'est pas plein. Rend le
	 * nombre de gobelins arrivés.
	 */
	public static int reinforce(ServerLevel level, BlockPos totem, RandomSource random) {
		if (level.getDifficulty() == Difficulty.PEACEFUL
				|| level.getNearestPlayer(totem.getX() + 0.5, totem.getY(), totem.getZ() + 0.5, PLAYER_RANGE, false) == null) {
			return 0;
		}
		int room = CAP - census(level, totem);
		int n = Math.min(room, 2 + random.nextInt(2));
		int arrived = 0;
		for (int i = 0; i < n * 4 && arrived < n; i++) {
			int x = totem.getX() + random.nextInt(13) - 6, z = totem.getZ() + random.nextInt(13) - 6;
			BlockPos pos = new BlockPos(x, ground(level, x, z) + 1, z);
			Beast beast = pick(random);
			if (!level.getFluidState(pos).isEmpty() || !level.noCollision(MkBeasts.type(beast).getSpawnAABB(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5))) {
				continue;
			}
			if (spawn(level, level, beast, pos, EntitySpawnReason.EVENT, random) != null) {
				arrived++;
				level.sendParticles(ParticleTypes.CAMPFIRE_COSY_SMOKE, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.3, 0.3, 0.3, 0.01);
			}
		}
		if (arrived > 0) {
			level.playSound(null, totem, SoundEvents.RAID_HORN.value(), SoundSource.HOSTILE, 0.5f, 1.8f);
		}
		return arrived;
	}

	// ---- Le camp ---------------------------------------------------------------------------------

	public record Camp() implements Feature {
		public static final MapCodec<Camp> CODEC = MapCodec.unit(new Camp());

		@Override
		public MapCodec<? extends Feature> codec() {
			return CODEC;
		}

		@Override
		public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
			if (!flat(level, origin, 9, 3)) {
				return false;
			}
			int cx = origin.getX(), cz = origin.getZ();
			int cy = ground(level, cx, cz);
			// La clairière : terre battue, et plus d'herbe ni d'arbuste.
			for (int dx = -PALISADE; dx <= PALISADE; dx++) {
				for (int dz = -PALISADE; dz <= PALISADE; dz++) {
					double d = Math.sqrt(dx * dx + dz * dz);
					if (d > PALISADE + 0.5) {
						continue;
					}
					int x = cx + dx, z = cz + dz, y = ground(level, x, z);
					for (int h = 1; h <= 6; h++) {
						BlockPos p = new BlockPos(x, y + h, z);
						if (!level.getBlockState(p).isAir()) {
							set(level, p, Blocks.AIR.defaultBlockState());
						}
					}
					BlockPos top = new BlockPos(x, y, z);
					BlockState was = level.getBlockState(top);
					if (d < PALISADE - 1 && (was.is(Blocks.GRASS_BLOCK) || was.is(Blocks.DIRT) || was.is(Blocks.COARSE_DIRT))) {
						int r = random.nextInt(10);
						set(level, top, (r < 5 ? Blocks.COARSE_DIRT : r < 8 ? Blocks.DIRT_PATH : Blocks.GRASS_BLOCK).defaultBlockState());
					}
				}
			}
			palisade(level, cx, cz, random);
			// Au centre, le feu, et des rondins pour s'asseoir.
			BlockPos fire = new BlockPos(cx, cy + 1, cz);
			set(level, fire, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
			for (Direction d : Direction.Plane.HORIZONTAL) {
				BlockPos seat = new BlockPos(cx + d.getStepX() * 3, 0, cz + d.getStepZ() * 3);
				seat = seat.atY(ground(level, seat.getX(), seat.getZ()) + 1);
				set(level, seat, Blocks.STRIPPED_SPRUCE_LOG.defaultBlockState().setValue(RotatedPillarBlock.AXIS,
						d.getAxis() == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X));
			}
			// Le totem, près du feu.
			BlockPos totem = new BlockPos(cx + 2, 0, cz + 2);
			set(level, totem.atY(ground(level, totem.getX(), totem.getZ()) + 1), MkBlocks.GOBLIN_TOTEM.defaultBlockState());
			// Les tentes autour du feu ; le coffre est dans la première, celle du chef.
			double start = random.nextDouble() * Math.PI * 2;
			int tents = 3 + random.nextInt(2);
			net.minecraft.world.item.DyeColor[] cloth = {net.minecraft.world.item.DyeColor.BROWN, net.minecraft.world.item.DyeColor.GREEN,
					net.minecraft.world.item.DyeColor.LIGHT_GRAY};
			for (int i = 0; i < tents; i++) {
				double a = start + i * Math.PI * 2 / tents;
				int tx = cx + (int) Math.round(Math.cos(a) * 5), tz = cz + (int) Math.round(Math.sin(a) * 5);
				Direction out = Direction.fromYRot(Math.toDegrees(a) - 90);
				tent(level, new BlockPos(tx, ground(level, tx, tz), tz), out, cloth[random.nextInt(cloth.length)], i == 0, random);
			}
			// Du bric-à-brac : bottes de foin, tonneaux, os.
			BlockState[] clutter = {Blocks.HAY_BLOCK.defaultBlockState(), Blocks.BARREL.defaultBlockState(), Blocks.BONE_BLOCK.defaultBlockState()};
			for (int i = 0; i < 4; i++) {
				double a = random.nextDouble() * Math.PI * 2;
				int r = 7 + random.nextInt(2);
				int x = cx + (int) Math.round(Math.cos(a) * r), z = cz + (int) Math.round(Math.sin(a) * r);
				BlockPos p = new BlockPos(x, ground(level, x, z) + 1, z);
				if (level.getBlockState(p).isAir()) {
					set(level, p, clutter[random.nextInt(clutter.length)]);
				}
			}
			// La bande.
			ServerLevel server = level.getLevel();
			spawn(server, level, Beast.HOBGOBLIN, new BlockPos(cx - 2, cy + 1, cz - 1), EntitySpawnReason.STRUCTURE, random);
			spawn(server, level, Beast.GOBLIN_SHAMAN, new BlockPos(cx + 1, cy + 1, cz - 2), EntitySpawnReason.STRUCTURE, random);
			int band = 4 + random.nextInt(3);
			for (int i = 0; i < band; i++) {
				int x = cx + random.nextInt(9) - 4, z = cz + random.nextInt(9) - 4;
				if (x == cx && z == cz) {
					x++;
				}
				spawn(server, level, i < 2 ? Beast.GOBLIN_ARCHER : Beast.GOBLIN, new BlockPos(x, ground(level, x, z) + 1, z),
						EntitySpawnReason.STRUCTURE, random);
			}
			return true;
		}

		/** Une palissade de pieux, deux entrées face à face, des crânes plantés sur quelques pieux. */
		private static void palisade(WorldGenLevel level, int cx, int cz, RandomSource random) {
			double gate = random.nextDouble() * Math.PI;
			for (int dx = -PALISADE - 1; dx <= PALISADE + 1; dx++) {
				for (int dz = -PALISADE - 1; dz <= PALISADE + 1; dz++) {
					double d = Math.sqrt(dx * dx + dz * dz);
					if (d < PALISADE - 0.5 || d >= PALISADE + 0.5) {
						continue;
					}
					double a = Math.atan2(dz, dx);
					double off = Math.abs(Math.IEEEremainder(a - gate, Math.PI));
					if (off < 0.22) {
						continue;
					}
					int x = cx + dx, z = cz + dz, y = ground(level, x, z);
					int h = 2 + Math.floorMod(dx * 31 + dz * 17, 2);
					for (int k = 1; k <= h; k++) {
						set(level, new BlockPos(x, y + k, z), Blocks.SPRUCE_LOG.defaultBlockState());
					}
					if (random.nextInt(9) == 0) {
						set(level, new BlockPos(x, y + h + 1, z), Blocks.SKELETON_SKULL.defaultBlockState());
					}
				}
			}
		}

		/** Une tente en A : deux pans de laine, ouverte vers le feu, fermée au fond. */
		private static void tent(WorldGenLevel level, BlockPos base, Direction out, net.minecraft.world.item.DyeColor color, boolean chief,
				RandomSource random) {
			Direction side = out.getClockWise();
			BlockState wool = Blocks.WOOL.pick(color).defaultBlockState();
			BlockState stairs = Blocks.WOOL_STAIRS.pick(color).defaultBlockState();
			for (int k = 0; k < 4; k++) {
				BlockPos row = base.relative(out, k);
				// Les deux pans montent vers le faîte.
				set(level, row.relative(side, -1).above(), stairs.setValue(net.minecraft.world.level.block.StairBlock.FACING, side));
				set(level, row.relative(side, 1).above(), stairs.setValue(net.minecraft.world.level.block.StairBlock.FACING, side.getOpposite()));
				set(level, row.above(2), wool);
				set(level, row.above(), k == 3 ? wool : Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN).defaultBlockState());
			}
			if (chief) {
				BlockPos chest = base.relative(out, 2).above();
				set(level, chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, out.getOpposite()));
				if (level.getBlockEntity(chest) instanceof RandomizableContainerBlockEntity c) {
					c.setLootTable(LOOT);
					c.setLootTableSeed(random.nextLong());
				}
			}
		}
	}
}
