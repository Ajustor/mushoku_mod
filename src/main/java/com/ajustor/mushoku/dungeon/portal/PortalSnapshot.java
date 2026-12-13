package com.ajustor.mushoku.dungeon.portal;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.BlockPos;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Ce qu'on voit à travers un portail : une copie des blocs (et de leur lumière) de l'autre côté, prise au
 * serveur et envoyée aux joueurs qui regardent. Le client ne charge que le monde où il se trouve ; c'est
 * cette copie qu'il dessine derrière le portail.
 *
 * @param origin le coin bas de la boîte copiée, dans le monde d'en face
 * @param states l'identifiant de chaque bloc (x, puis z, puis y)
 * @param light  la lumière de chaque bloc : celle des blocs dans les 4 bits hauts, celle du ciel dans les bas
 * @param sky    la couleur du fond, là où rien n'est dessiné (le ciel ou le noir des abîmes)
 */
public record PortalSnapshot(BlockPos origin, int sizeX, int sizeY, int sizeZ, int[] states, byte[] light, int sky) {
	public static final StreamCodec<ByteBuf, PortalSnapshot> CODEC = StreamCodec.of(PortalSnapshot::write, PortalSnapshot::read);

	public static PortalSnapshot capture(ServerLevel level, BlockPos min, BlockPos max, int sky) {
		int sx = max.getX() - min.getX() + 1, sy = max.getY() - min.getY() + 1, sz = max.getZ() - min.getZ() + 1;
		int[] states = new int[sx * sy * sz];
		byte[] light = new byte[states.length];
		BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
		int i = 0;
		for (int y = 0; y < sy; y++) {
			for (int z = 0; z < sz; z++) {
				for (int x = 0; x < sx; x++, i++) {
					pos.set(min.getX() + x, min.getY() + y, min.getZ() + z);
					states[i] = Block.getId(level.getBlockState(pos));
					int block = level.getBrightness(LightLayer.BLOCK, pos);
					int skyLight = level.getBrightness(LightLayer.SKY, pos);
					light[i] = (byte) (block << 4 | skyLight);
				}
			}
		}
		return new PortalSnapshot(min, sx, sy, sz, states, light, sky);
	}

	private int index(int x, int y, int z) {
		return (y * sizeZ + z) * sizeX + x;
	}

	public boolean contains(BlockPos pos) {
		int x = pos.getX() - origin.getX(), y = pos.getY() - origin.getY(), z = pos.getZ() - origin.getZ();
		return x >= 0 && y >= 0 && z >= 0 && x < sizeX && y < sizeY && z < sizeZ;
	}

	public BlockState state(BlockPos pos) {
		if (!contains(pos)) {
			return Blocks.AIR.defaultBlockState();
		}
		return Block.stateById(states[index(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ())]);
	}

	public int blockLight(BlockPos pos) {
		return contains(pos) ? (light[index(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ())] >> 4) & 15 : 0;
	}

	public int skyLight(BlockPos pos) {
		return contains(pos) ? light[index(pos.getX() - origin.getX(), pos.getY() - origin.getY(), pos.getZ() - origin.getZ())] & 15 : 15;
	}

	private static void write(ByteBuf buf, PortalSnapshot s) {
		BlockPos.STREAM_CODEC.encode(buf, s.origin);
		ByteBufCodecs.VAR_INT.encode(buf, s.sizeX);
		ByteBufCodecs.VAR_INT.encode(buf, s.sizeY);
		ByteBufCodecs.VAR_INT.encode(buf, s.sizeZ);
		for (int state : s.states) {
			ByteBufCodecs.VAR_INT.encode(buf, state);
		}
		buf.writeBytes(s.light);
		buf.writeInt(s.sky);
	}

	private static PortalSnapshot read(ByteBuf buf) {
		BlockPos origin = BlockPos.STREAM_CODEC.decode(buf);
		int sx = ByteBufCodecs.VAR_INT.decode(buf), sy = ByteBufCodecs.VAR_INT.decode(buf), sz = ByteBufCodecs.VAR_INT.decode(buf);
		int n = sx * sy * sz;
		if (n < 0 || n > 64 * 64 * 64) {
			throw new IllegalArgumentException("Copie de portail trop grande : " + n);
		}
		int[] states = new int[n];
		for (int i = 0; i < n; i++) {
			states[i] = ByteBufCodecs.VAR_INT.decode(buf);
		}
		byte[] light = new byte[n];
		buf.readBytes(light);
		return new PortalSnapshot(origin, sx, sy, sz, states, light, buf.readInt());
	}
}
