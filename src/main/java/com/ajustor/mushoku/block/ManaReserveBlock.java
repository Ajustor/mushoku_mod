package com.ajustor.mushoku.block;

import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.BlockHitResult;

/**
 * La réserve de mana : un cristal où le mage verse son mana à la main (clic droit), pour qu'une machine
 * qui en a besoin (le moteur de mana) tourne quand il n'est pas là. Elle luit d'autant plus qu'elle est pleine.
 */
public class ManaReserveBlock extends net.minecraft.world.level.block.Block implements net.minecraft.world.level.block.EntityBlock {
	public static final IntegerProperty FILL = IntegerProperty.create("fill", 0, 4);
	/** Ce qu'un clic verse. */
	public static final float POUR = 25f;

	public ManaReserveBlock(Properties properties) {
		super(properties);
		registerDefaultState(stateDefinition.any().setValue(FILL, 0));
	}

	public static int levelFor(float mana) {
		return mana <= 0 ? 0 : Math.min(4, 1 + (int) (mana / ManaReserveBlockEntity.CAPACITY * 4));
	}

	@Override
	protected void createBlockStateDefinition(StateDefinition.Builder<net.minecraft.world.level.block.Block, BlockState> builder) {
		builder.add(FILL);
	}

	@Override
	public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
		return new ManaReserveBlockEntity(pos, state);
	}

	@Override
	protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
		if (player instanceof ServerPlayer sp && level.getBlockEntity(pos) instanceof ManaReserveBlockEntity reserve) {
			if (sp.isShiftKeyDown()) {
				// Puiser : le mana du cristal revient au mage.
				MagicData data = MagicState.get(sp);
				float drawn = reserve.draw(Math.min(POUR, data.maxMana() - data.mana()));
				if (drawn > 0) {
					MagicState.set(sp, data.withMana(data.mana() + drawn));
					level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1f, 1.4f);
				}
			} else {
				// Verser : le mana passe du mage au cristal, sans l'épuisement qui entraîne (ce n'est pas un sort).
				MagicData data = MagicState.get(sp);
				float poured = reserve.fill(Math.min(POUR, data.mana()));
				if (poured > 0) {
					MagicState.set(sp, data.withMana(data.mana() - poured));
					level.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 1f, 0.6f + reserve.mana() / ManaReserveBlockEntity.CAPACITY);
				}
			}
			sp.sendOverlayMessage(Component.translatable("block.mushoku.mana_reserve.content", Math.round(reserve.mana()),
					Math.round(ManaReserveBlockEntity.CAPACITY)));
		}
		return InteractionResult.SUCCESS;
	}
}
