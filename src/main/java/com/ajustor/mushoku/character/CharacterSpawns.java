package com.ajustor.mushoku.character;

import com.ajustor.mushoku.registry.MkCharacters;
import com.ajustor.mushoku.world.DemonContinent;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.levelgen.Heightmap;

import java.util.ArrayList;
import java.util.List;

/**
 * Les personnages du roman apparaissent d'eux-mêmes, chacun là où le roman le place : la famille Greyrat
 * dans un village (Buena), Roxy en voyage, Ghislaine dans la jungle, Ruijerd, Badigadi et Kishirika au continent démon
 * (voir {@link DemonContinent}), Perugius sur les sommets, et Orsted n'importe où,
 * rarement, la nuit (ici ou au continent démon). Chacun est unique dans le monde : voir {@link CharacterRoster}.
 */
public final class CharacterSpawns {
	/** Tous les combien de ticks on tente une apparition près de chaque joueur. */
	private static final int PERIOD = 600;
	/** Les boss n'arrivent qu'après quelques jours. */
	private static final long BOSS_DAY = 3;

	private CharacterSpawns() {
	}

	public static void register() {
		ServerTickEvents.END_LEVEL_TICK.register(level -> {
			if (level.getGameTime() % PERIOD != 0 || !level.getGameRules().get(net.minecraft.world.level.gamerules.GameRules.SPAWN_MOBS)) {
				return;
			}
			for (ServerPlayer player : level.players()) {
				if (!player.isSpectator()) {
					trySpawn(level, player);
				}
			}
		});
	}

	private static void trySpawn(ServerLevel level, ServerPlayer player) {
		CharacterRoster roster = CharacterRoster.get(level.getServer());
		List<NovelCharacter> missing = new ArrayList<>();
		for (NovelCharacter c : NovelCharacter.values()) {
			if (c.unique() && !roster.isAlive(c)) {
				missing.add(c);
			}
		}
		if (missing.isEmpty()) {
			return;
		}
		NovelCharacter c = missing.get(level.getRandom().nextInt(missing.size()));
		boolean boss = c.is(NovelCharacter.Role.BOSS);
		if (boss && level.getOverworldClockTime() / 24000 < BOSS_DAY || level.getRandom().nextFloat() > (boss ? 0.04f : 0.12f)) {
			return;
		}
		// Un endroit à 24-48 blocs du joueur, hors de sa vue immédiate.
		double angle = level.getRandom().nextDouble() * Math.PI * 2;
		double dist = 24 + level.getRandom().nextDouble() * 24;
		int x = (int) Math.floor(player.getX() + Math.cos(angle) * dist);
		int z = (int) Math.floor(player.getZ() + Math.sin(angle) * dist);
		BlockPos pos = level.dimensionType().hasCeiling() ? null
				: level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, new BlockPos(x, 0, z));
		if (pos == null || !level.hasChunkAt(pos) || !level.getFluidState(pos).isEmpty()
				|| !level.getFluidState(pos.below()).isEmpty() || !fits(c, level, pos)) {
			return;
		}
		CharacterEntity entity = MkCharacters.type(c).create(level, EntitySpawnReason.NATURAL);
		if (entity == null) {
			return;
		}
		entity.snapTo(pos.getX() + 0.5, pos.getY(), pos.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
		if (!level.noCollision(entity)) {
			return;
		}
		entity.finalizeSpawn(level, level.getCurrentDifficultyAt(pos), EntitySpawnReason.NATURAL, null);
		level.addFreshEntity(entity);
	}

	/** Le lieu convient-il à ce personnage ? */
	private static boolean fits(NovelCharacter c, ServerLevel level, BlockPos pos) {
		Holder<Biome> biome = level.getBiome(pos);
		boolean overworld = level.dimension() == Level.OVERWORLD;
		boolean demon = level.dimension() == DemonContinent.LEVEL;
		return switch (c) {
			// La famille Greyrat vit au village de Buena.
			case PAUL, ZENITH, LILIA, NORN, AISHA, RUDEUS -> overworld && level.isCloseToVillage(pos, 2);
			// Roxy voyage : on la croise en forêt ou en plaine, ou chez les siens, au royaume démoniaque.
			case ROXY -> overworld && (biome.is(BiomeTags.IS_FOREST) || biome.is(BiomeTags.IS_TAIGA) || biome.is(Biomes.PLAINS))
					|| demon && biome.is(DemonContinent.KINGDOM);
			case SYLPHIE -> overworld && biome.is(BiomeTags.IS_FOREST);
			case ERIS -> overworld && (biome.is(Biomes.PLAINS) || biome.is(Biomes.SUNFLOWER_PLAINS) || biome.is(Biomes.MEADOW));
			case GHISLAINE -> overworld && (biome.is(BiomeTags.IS_JUNGLE) || biome.is(BiomeTags.IS_SAVANNA));
			// Le continent démon : Ruijerd dans les terres désolées, Badigadi et Kishirika au royaume.
			case RUIJERD -> demon && (biome.is(DemonContinent.WASTES) || biome.is(DemonContinent.HIGHLANDS));
			case BADIGADI -> demon && (biome.is(DemonContinent.KINGDOM) || biome.is(DemonContinent.HIGHLANDS));
			case KISHIRIKA -> demon && biome.is(DemonContinent.KINGDOM);
			case PERUGIUS -> overworld && biome.is(BiomeTags.IS_MOUNTAIN) && pos.getY() > 120;
			case ORSTED -> (overworld || demon) && level.isDarkOutside() && !level.getFluidState(pos).is(FluidTags.WATER);
			// Les peuples démons apparaissent par les règles des biomes, pas ici.
			case MIGURD, DEMON_WARRIOR, DEMON_BRUTE -> false;
			// La guilde vit dans son hall, placé avec lui.
			case GUILD_RECEPTIONIST, ADVENTURER_SWORDSMAN, ADVENTURER_MAGE -> false;
			// Les professeurs vivent dans l'académie ou l'école de magie, placés avec elles.
			case PROFESSOR_FIRE, PROFESSOR_WATER, PROFESSOR_WIND, PROFESSOR_EARTH, PROFESSOR_HEALING -> false;
		};
	}
}
