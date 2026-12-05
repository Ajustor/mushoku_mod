package com.ajustor.mushoku.world;

import com.ajustor.mushoku.Mushoku;
import com.mojang.datafixers.util.Pair;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;

/**
 * Le continent démon : une dimension à part, de l'autre côté de la mer, avec ses terres désolées, ses
 * hauts plateaux, sa forêt démoniaque et le royaume démoniaque où vivent les Migurd. Ruijerd, Badigadi et
 * Kishirika y vivent. On y va (et on en revient) en bateau, avec un billet de traversée.
 */
public final class DemonContinent {
	public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Mushoku.id("demon_continent"));
	public static final ResourceKey<Biome> WASTES = biome("demon_wastes");
	public static final ResourceKey<Biome> HIGHLANDS = biome("demon_highlands");
	public static final ResourceKey<Biome> FOREST = biome("demon_forest");
	public static final ResourceKey<Biome> KINGDOM = biome("demon_kingdom");
	public static final ResourceKey<Biome> SEA = biome("demon_sea");

	private DemonContinent() {
	}

	private static ResourceKey<Biome> biome(String name) {
		return ResourceKey.create(Registries.BIOME, Mushoku.id(name));
	}

	/**
	 * La traversée : de l'Overworld vers le continent démon, ou retour. On débarque à la même latitude, sur
	 * la terre ferme la plus proche (le port d'arrivée). Renvoie false si la traversée est impossible.
	 */
	public static boolean sail(ServerPlayer player) {
		ServerLevel from = player.level();
		boolean going = from.dimension() != LEVEL;
		ServerLevel to = player.level().getServer().getLevel(going ? LEVEL : Level.OVERWORLD);
		if (to == null) {
			return false;
		}
		BlockPos start = player.blockPosition();
		BlockPos land = start;
		if (going) {
			// Le continent est entouré de mer : on cherche la côte la plus proche.
			Pair<BlockPos, Holder<Biome>> found = to.findClosestBiome3d(b -> !b.is(SEA), start.atY(64), 3200, 32, 64);
			if (found == null) {
				return false;
			}
			land = found.getFirst();
		}
		to.getChunk(land.getX() >> 4, land.getZ() >> 4);
		BlockPos ground = to.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, land);
		Vec3 arrival = Vec3.atBottomCenterOf(ground);
		player.teleport(new TeleportTransition(to, arrival, Vec3.ZERO, player.getYRot(), player.getXRot(),
				TeleportTransition.DO_NOTHING));
		to.playSound(null, ground, SoundEvents.BOAT_PADDLE_WATER, SoundSource.PLAYERS, 1f, 0.8f);
		to.playSound(null, ground, SoundEvents.PLAYER_SPLASH, SoundSource.PLAYERS, 0.6f, 1f);
		return true;
	}
}
