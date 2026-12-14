package com.ajustor.mushoku.client.portal;

import com.ajustor.mushoku.client.mixin.ClientPacketListenerAccessor;
import com.ajustor.mushoku.dungeon.portal.RemoteChunks;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import org.jspecify.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;

/**
 * Les autres mondes que le client garde à côté du sien : ceux qu'on voit par les passages, reçus d'avance
 * (voir {@link RemoteChunks}). Quand on franchit un passage, le client bascule dans le monde déjà prêt au lieu
 * d'en bâtir un vide et d'attendre qu'il se remplisse.
 */
public final class RemoteLevels {
	private static final Map<ResourceKey<Level>, ClientLevel> LEVELS = new HashMap<>();

	private RemoteLevels() {
	}

	public static void receive(RemoteChunks.Chunk payload) {
		Minecraft mc = Minecraft.getInstance();
		ClientPacketListener listener = mc.getConnection();
		if (listener == null || mc.level == null || mc.level.dimension() == payload.dimension()) {
			return;
		}
		ClientPacketListenerAccessor access = (ClientPacketListenerAccessor) listener;
		ClientLevel level = LEVELS.get(payload.dimension());
		if (level == null) {
			Holder<DimensionType> type = listener.registryAccess().lookupOrThrow(Registries.DIMENSION_TYPE).get(payload.dimensionType()).orElse(null);
			if (type == null) {
				return;
			}
			ClientLevel.ClientLevelData data = new ClientLevel.ClientLevelData(access.mushoku$levelData().getDifficulty(),
					access.mushoku$levelData().isHardcore(), payload.flat());
			level = new ClientLevel(listener, data, payload.dimension(), type, access.mushoku$serverChunkRadius(),
					access.mushoku$serverSimulationDistance(), mc.levelExtractor, false, 0L, 63);
			LEVELS.put(payload.dimension(), level);
		}
		ChunkPos center = ChunkPos.containing(payload.center());
		level.getChunkSource().updateViewCenter(center.x(), center.z());
		// Les gestionnaires du jeu travaillent sur « le » monde du client : on leur prête le second, le temps d'y verser le morceau.
		ClientboundLevelChunkWithLightPacket packet = payload.packet();
		ClientLevel main = access.mushoku$level();
		access.mushoku$setLevel(level);
		try {
			level.getChunkSource().replaceWithPacketData(packet.x(), packet.z(), packet.chunkData());
			access.mushoku$applyLightData(packet.x(), packet.z(), packet.lightData(), false);
			LevelChunk chunk = level.getChunkSource().getChunk(packet.x(), packet.z(), false);
			if (chunk != null) {
				access.mushoku$enableChunkLight(chunk, packet.x(), packet.z());
			}
			level.getChunkSource().getLightEngine().runLightUpdates();
		} finally {
			access.mushoku$setLevel(main);
		}
	}

	/** Le monde déjà prêt pour cette dimension, s'il y en a un : il quitte la réserve, il devient celui du joueur. */
	public static @Nullable ClientLevel take(ResourceKey<Level> dimension) {
		return LEVELS.remove(dimension);
	}

	public static boolean has(ResourceKey<Level> dimension) {
		return LEVELS.containsKey(dimension);
	}

	public static @Nullable ClientLevel get(ResourceKey<Level> dimension) {
		return LEVELS.get(dimension);
	}

	public static void clear() {
		LEVELS.clear();
	}
}
