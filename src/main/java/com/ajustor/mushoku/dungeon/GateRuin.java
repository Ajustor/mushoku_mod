package com.ajustor.mushoku.dungeon;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.registry.MkBlocks;
import com.mojang.serialization.MapCodec;
import net.fabricmc.fabric.api.biome.v1.BiomeModifications;
import net.fabricmc.fabric.api.biome.v1.BiomeSelectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * Un portail ancien dans le monde : une dalle usée, quatre bornes brisées et, au centre, la pierre au
 * cercle à demi effacé. Rares, on les trouve en explorant.
 */
public record GateRuin() implements Feature {
	public static final MapCodec<GateRuin> CODEC = MapCodec.unit(new GateRuin());
	public static final ResourceKey<PlacedFeature> PLACED = ResourceKey.create(Registries.PLACED_FEATURE, Mushoku.id("dungeon_gate"));

	public static void register() {
		Registry.register(BuiltInRegistries.FEATURE_TYPE, Mushoku.id("dungeon_gate"), CODEC);
		BiomeModifications.addFeature(BiomeSelectors.foundInOverworld(), GenerationStep.Decoration.SURFACE_STRUCTURES, PLACED);
	}

	public static BlockState gate(DungeonRank rank) {
		return MkBlocks.DUNGEON_GATE.defaultBlockState().setValue(DungeonGateBlock.RANK, rank.ordinal());
	}

	@Override
	public MapCodec<? extends Feature> codec() {
		return CODEC;
	}

	@Override
	public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
		int y = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, origin.getX(), origin.getZ());
		for (int dx = -3; dx <= 3; dx += 3) {
			for (int dz = -3; dz <= 3; dz += 3) {
				int h = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, origin.getX() + dx, origin.getZ() + dz);
				if (Math.abs(h - y) > 2 || !level.getFluidState(new BlockPos(origin.getX() + dx, h - 1, origin.getZ() + dz)).isEmpty()) {
					return false;
				}
			}
		}
		BlockPos c = new BlockPos(origin.getX(), y - 1, origin.getZ());
		BlockState[] floor = {Blocks.STONE_BRICKS.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(),
				Blocks.MOSSY_STONE_BRICKS.defaultBlockState()};
		for (int dx = -3; dx <= 3; dx++) {
			for (int dz = -3; dz <= 3; dz++) {
				if ((Math.abs(dx) == 3 || Math.abs(dz) == 3) && random.nextFloat() < 0.4f) {
					continue;
				}
				level.setBlock(c.offset(dx, 0, dz), floor[random.nextInt(floor.length)], Block.UPDATE_CLIENTS);
				for (int h = 1; h <= 3; h++) {
					level.setBlock(c.offset(dx, h, dz), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
		for (int sx : new int[] {-2, 2}) {
			for (int sz : new int[] {-2, 2}) {
				int height = 1 + random.nextInt(2);
				for (int h = 1; h <= height; h++) {
					level.setBlock(c.offset(sx, h, sz), h == height ? Blocks.CHISELED_STONE_BRICKS.defaultBlockState()
							: Blocks.STONE_BRICK_WALL.defaultBlockState(), Block.UPDATE_CLIENTS);
				}
			}
		}
		// Le rang suit la distance au centre du monde ; un portail sur six est d'un rang au-dessus.
		DungeonRank rank = DungeonRank.byDistance(Math.sqrt((double) c.getX() * c.getX() + (double) c.getZ() * c.getZ()));
		if (random.nextInt(6) == 0) {
			rank = DungeonRank.of(rank.ordinal() + 1);
		}
		level.setBlock(c.above(), gate(rank), Block.UPDATE_CLIENTS);
		return true;
	}
}
