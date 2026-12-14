package com.ajustor.mushoku.dungeon.portal;

import com.ajustor.mushoku.Mushoku;
import net.fabricmc.fabric.api.networking.v1.PayloadTypeRegistry;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.network.protocol.game.ClientboundLevelChunkWithLightPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.dimension.DimensionType;
import net.minecraft.world.phys.Vec3;

/**
 * Le monde d'en face, envoyé d'avance : tant qu'un joueur s'approche d'un passage ouvert, il reçoit les vrais
 * morceaux de monde (blocs et lumière) autour de l'arrivée, comme s'il y était déjà. Son client les garde
 * dans un second monde ; en franchissant le passage, il y bascule aussitôt, sans rien attendre.
 */
public final class RemoteChunks {
	/** Le rayon, en morceaux de monde, envoyé autour de l'arrivée. */
	public static final int RADIUS = 2;

	private RemoteChunks() {
	}

	/** Un morceau de monde d'une autre dimension que celle du joueur. */
	public record Chunk(ResourceKey<Level> dimension, ResourceKey<DimensionType> dimensionType, boolean flat, BlockPos center,
			ClientboundLevelChunkWithLightPacket packet) implements CustomPacketPayload {
		public static final Type<Chunk> TYPE = new Type<>(Mushoku.id("remote_chunk"));
		public static final StreamCodec<RegistryFriendlyByteBuf, Chunk> CODEC = StreamCodec.composite(
				ResourceKey.streamCodec(Registries.DIMENSION), Chunk::dimension,
				ResourceKey.streamCodec(Registries.DIMENSION_TYPE), Chunk::dimensionType,
				ByteBufCodecs.BOOL, Chunk::flat,
				BlockPos.STREAM_CODEC, Chunk::center,
				ClientboundLevelChunkWithLightPacket.STREAM_CODEC, Chunk::packet,
				Chunk::new);

		@Override
		public Type<? extends CustomPacketPayload> type() {
			return TYPE;
		}
	}

	public static void register() {
		PayloadTypeRegistry.clientboundPlay().register(Chunk.TYPE, Chunk.CODEC);
	}

	/** Envoie au joueur les morceaux de monde chargés autour de {@code dest}, dans {@code other}. Renvoie leur nombre. */
	public static int send(ServerPlayer player, ServerLevel other, Vec3 dest) {
		ResourceKey<DimensionType> type = other.dimensionTypeRegistration().unwrapKey().orElse(null);
		if (type == null || other == player.level()) {
			return 0;
		}
		BlockPos center = BlockPos.containing(dest);
		ChunkPos c = ChunkPos.containing(center);
		int sent = 0;
		for (int dx = -RADIUS; dx <= RADIUS; dx++) {
			for (int dz = -RADIUS; dz <= RADIUS; dz++) {
				LevelChunk chunk = other.getChunkSource().getChunkNow(c.x() + dx, c.z() + dz);
				if (chunk == null) {
					continue;
				}
				// Créé dans le contexte réseau du joueur, comme le fait le jeu : certains mods (Polymer) y adaptent les blocs.
				ClientboundLevelChunkWithLightPacket packet = net.fabricmc.fabric.api.networking.v1.context.PacketContext.supplyWithContext(
						player.connection, () -> new ClientboundLevelChunkWithLightPacket(chunk, other.getLightEngine(), null, null));
				ServerPlayNetworking.send(player, new Chunk(other.dimension(), type, other.isFlat(), center, packet));
				sent++;
			}
		}
		return sent;
	}
}
