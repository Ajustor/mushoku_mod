package com.ajustor.mushoku.client.compat.create;

import com.ajustor.mushoku.compat.create.ManaMotorBlockEntity;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.tooltip.GeneratingKineticTooltipBehaviour;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;

import java.util.List;

/** Les lunettes d'ingénieur sur un moteur de mana : son mage, son école et ce qu'il coûte. */
public class ManaMotorTooltip extends GeneratingKineticTooltipBehaviour<ManaMotorBlockEntity> {
	public ManaMotorTooltip(ManaMotorBlockEntity be) {
		super(be);
	}

	@Override
	public boolean addToGoggleTooltip(List<Component> tooltip, boolean isPlayerSneaking) {
		super.addToGoggleTooltip(tooltip, isPlayerSneaking);
		tooltip.add(Component.literal("    ").append(blockEntity.status()).withStyle(ChatFormatting.AQUA));
		return true;
	}
}
