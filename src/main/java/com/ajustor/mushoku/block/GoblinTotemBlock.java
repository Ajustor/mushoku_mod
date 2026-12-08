package com.ajustor.mushoku.block;

import com.ajustor.mushoku.world.GoblinCamp;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Le totem du camp gobelin : un pieu sculpté d'une face grimaçante. Tant qu'il est debout, il appelle de
 * nouveaux gobelins (au gré des ticks aléatoires, voir {@link GoblinCamp#reinforce}). Abattu, il ne laisse rien.
 */
public class GoblinTotemBlock extends Block {
	private static final VoxelShape SHAPE = Block.box(4, 0, 4, 12, 16, 12);

	public GoblinTotemBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return SHAPE;
	}

	@Override
	protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
		GoblinCamp.reinforce(level, pos, random);
	}

	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (random.nextInt(4) == 0) {
			level.addParticle(ParticleTypes.SMOKE, pos.getX() + 0.5, pos.getY() + 1.05, pos.getZ() + 0.5, 0, 0.02, 0);
		}
	}
}
