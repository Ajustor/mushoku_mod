package com.ajustor.mushoku.dungeon;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;

/**
 * Le portail ancien : une pierre gravée d'un cercle de téléportation à demi effacé. Touché dans le monde,
 * il ouvre un donjon neuf et y emmène le groupe ; touché dans un donjon, il ramène dehors.
 */
public class DungeonGateBlock extends Block {
	public DungeonGateBlock(Properties properties) {
		super(properties);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer sp) {
			Dungeons.use(sp, pos);
		}
		return InteractionResult.SUCCESS;
	}
}
