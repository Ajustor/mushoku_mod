package com.ajustor.mushoku.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.multiplayer.ClientPacketListener;
import net.minecraft.network.protocol.game.ClientboundLightUpdatePacketData;
import net.minecraft.world.level.chunk.LevelChunk;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;
import org.spongepowered.asm.mixin.gen.Invoker;

/** De quoi verser des morceaux de monde dans un second monde du client (voir {@code RemoteLevels}). */
@Mixin(ClientPacketListener.class)
public interface ClientPacketListenerAccessor {
	@Accessor("level")
	ClientLevel mushoku$level();

	@Accessor("level")
	void mushoku$setLevel(ClientLevel level);

	@Accessor("levelData")
	ClientLevel.ClientLevelData mushoku$levelData();

	@Accessor("levelData")
	void mushoku$setLevelData(ClientLevel.ClientLevelData data);

	@Accessor("serverChunkRadius")
	int mushoku$serverChunkRadius();

	@Accessor("serverSimulationDistance")
	int mushoku$serverSimulationDistance();

	@Invoker("applyLightData")
	void mushoku$applyLightData(int x, int z, ClientboundLightUpdatePacketData lightData, boolean scheduleRebuild);

	@Invoker("enableChunkLight")
	void mushoku$enableChunkLight(LevelChunk chunk, int x, int z);

	@Invoker("notifyPlayerLoaded")
	void mushoku$notifyPlayerLoaded();
}
