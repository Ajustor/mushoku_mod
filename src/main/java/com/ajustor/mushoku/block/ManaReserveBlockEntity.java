package com.ajustor.mushoku.block;

import com.ajustor.mushoku.registry.MkBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/** Le mana gardé dans une réserve, que le mage y a versé à la main. */
public class ManaReserveBlockEntity extends BlockEntity {
	public static final float CAPACITY = 1000f;

	private float mana;

	public ManaReserveBlockEntity(BlockPos pos, BlockState state) {
		super(MkBlocks.MANA_RESERVE_ENTITY, pos, state);
	}

	public float mana() {
		return mana;
	}

	public float room() {
		return CAPACITY - mana;
	}

	/** Verse du mana ; renvoie ce qui est entré. */
	public float fill(float amount) {
		float added = Math.clamp(amount, 0, room());
		set(mana + added);
		return added;
	}

	/** Puise du mana ; renvoie ce qui est sorti. */
	public float draw(float amount) {
		float taken = Math.clamp(amount, 0, mana);
		set(mana - taken);
		return taken;
	}

	private void set(float value) {
		mana = value;
		setChanged();
		if (level != null && !level.isClientSide()) {
			int fill = ManaReserveBlock.levelFor(mana);
			if (getBlockState().getValue(ManaReserveBlock.FILL) != fill) {
				level.setBlock(worldPosition, getBlockState().setValue(ManaReserveBlock.FILL, fill), 3);
			}
		}
	}

	@Override
	protected void saveAdditional(ValueOutput output) {
		super.saveAdditional(output);
		output.putFloat("mana", mana);
	}

	@Override
	protected void loadAdditional(ValueInput input) {
		super.loadAdditional(input);
		mana = input.getFloatOr("mana", 0f);
	}

	@Override
	public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
		return saveWithoutMetadata(registries);
	}

	@Override
	public Packet<ClientGamePacketListener> getUpdatePacket() {
		return ClientboundBlockEntityDataPacket.create(this);
	}
}
