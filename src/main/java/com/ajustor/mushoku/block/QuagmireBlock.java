package com.ajustor.mushoku.block;

import com.ajustor.mushoku.particle.MkParticles;
import net.minecraft.core.BlockPos;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.InsideBlockEffectApplier;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * La boue du Bourbier : elle n'a pas de fond solide. Ce qui marche dessus s'y enfonce lentement,
 * jusqu'à la taille (la couche du dessous, elle, tient), avance à peine et ne peut plus sauter.
 * La surface bouillonne, et chaque mouvement fait gicler la boue.
 */
public class QuagmireBlock extends Block {
	public static final int MUD_COLOR = 0x4A3524;

	public QuagmireBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected void entityInside(BlockState state, Level level, BlockPos pos, Entity entity,
			InsideBlockEffectApplier effects, boolean precise) {
		if (!(entity instanceof LivingEntity living) || entity.isSpectator()) {
			return;
		}
		// On avance à peine, on s'enfonce doucement, et sauter ne mène nulle part.
		entity.makeStuckInBlock(state, new Vec3(0.28, 0.1, 0.28));
		RandomSource random = level.getRandom();
		if (level.isClientSide()) {
			boolean moving = entity.getDeltaMovement().horizontalDistanceSqr() > 1e-4;
			if (random.nextFloat() < (moving ? 0.5f : 0.15f)) {
				double x = entity.getX() + (random.nextDouble() - 0.5) * entity.getBbWidth() * 1.6;
				double z = entity.getZ() + (random.nextDouble() - 0.5) * entity.getBbWidth() * 1.6;
				level.addParticle(MkParticles.splash(MUD_COLOR, 0.18f, 18), x, pos.getY() + 0.9, z,
						(random.nextDouble() - 0.5) * 0.1, 0.12 + random.nextDouble() * 0.12, (random.nextDouble() - 0.5) * 0.1);
			}
			if (random.nextFloat() < 0.08f) {
				level.addParticle(MkParticles.ripple(MUD_COLOR, 0.9f, 20), entity.getX(), pos.getY() + 0.885, entity.getZ(), 0, 0, 0);
			}
		} else if (random.nextFloat() < 0.03f) {
			level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.MUD_STEP, SoundSource.BLOCKS,
					0.8f, 0.6f + random.nextFloat() * 0.3f);
		}
	}

	/** La surface du bourbier bouillonne d'elle-même : bulles qui crèvent, rides. */
	@Override
	public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
		if (!level.getBlockState(pos.above()).isAir()) {
			return;
		}
		double x = pos.getX() + 0.15 + random.nextDouble() * 0.7;
		double z = pos.getZ() + 0.15 + random.nextDouble() * 0.7;
		if (random.nextFloat() < 0.35f) {
			// Une bulle qui crève : un ploc de boue, et une ride.
			level.addParticle(MkParticles.splash(MUD_COLOR, 0.13f, 14), x, pos.getY() + 0.9, z,
					0, 0.06 + random.nextDouble() * 0.08, 0);
			level.addParticle(MkParticles.ripple(MUD_COLOR, 0.5f + random.nextFloat() * 0.5f, 18), x,
					pos.getY() + 0.885, z, 0, 0, 0);
			if (random.nextFloat() < 0.12f) {
				level.playLocalSound(x, pos.getY() + 1, z, SoundEvents.MUD_STEP, SoundSource.BLOCKS, 0.4f,
						0.5f + random.nextFloat() * 0.4f, false);
			}
		}
	}
}
