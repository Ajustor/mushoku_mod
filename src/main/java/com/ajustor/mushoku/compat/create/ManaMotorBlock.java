package com.ajustor.mushoku.compat.create;

import com.zurrtum.create.AllShapes;
import com.zurrtum.create.content.kinetics.base.DirectionalKineticBlock;
import com.zurrtum.create.foundation.block.IBE;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.function.Consumer;

/**
 * Le moteur de mana : la forme et le réglage du moteur créatif de Create, mais il tourne au mana de son
 * mage (ou d'une réserve posée contre lui). Accroupi, clic droit : choisir l'école qui l'anime et s'y lier.
 */
public class ManaMotorBlock extends DirectionalKineticBlock implements IBE<ManaMotorBlockEntity> {
	/** Ouvre le choix de l'école (côté client ; posé par le client si Create est là). */
	public static Consumer<BlockPos> openScreen = pos -> {
	};

	public ManaMotorBlock(Properties properties) {
		super(properties);
	}

	@Override
	public VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
		return AllShapes.MOTOR_BLOCK.get(state.getValue(FACING));
	}

	@Override
	public BlockState getStateForPlacement(BlockPlaceContext context) {
		Direction preferred = getPreferredFacing(context);
		if (context.getPlayer() != null && context.getPlayer().isShiftKeyDown() || preferred == null) {
			return super.getStateForPlacement(context);
		}
		return defaultBlockState().setValue(FACING, preferred);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player.isShiftKeyDown()) {
			if (level.isClientSide()) {
				openScreen.accept(pos);
			}
			return InteractionResult.SUCCESS;
		}
		if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof ManaMotorBlockEntity motor) {
			sp.sendOverlayMessage(motor.status());
		}
		return InteractionResult.SUCCESS;
	}

	@Override
	public boolean hasShaftTowards(LevelReader level, BlockPos pos, BlockState state, Direction face) {
		return face == state.getValue(FACING);
	}

	@Override
	public Direction.Axis getRotationAxis(BlockState state) {
		return state.getValue(FACING).getAxis();
	}

	@Override
	public boolean hideStressImpact() {
		return true;
	}

	@Override
	protected boolean isPathfindable(BlockState state, PathComputationType type) {
		return false;
	}

	@Override
	public Class<ManaMotorBlockEntity> getBlockEntityClass() {
		return ManaMotorBlockEntity.class;
	}

	@Override
	public BlockEntityType<? extends ManaMotorBlockEntity> getBlockEntityType() {
		return CreateContent.MANA_MOTOR_ENTITY;
	}
}
