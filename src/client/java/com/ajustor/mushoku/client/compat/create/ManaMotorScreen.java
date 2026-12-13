package com.ajustor.mushoku.client.compat.create;

import com.ajustor.mushoku.compat.create.CreateContent;
import com.ajustor.mushoku.compat.create.ManaMotorBlockEntity;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.ElementalMovement;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.machine.ManaMotorRules;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;

/**
 * Choisir l'école qui anime le moteur, parmi celles que le mage maîtrise : chacune donne au moteur sa
 * force (capacité) et son appétit (mana par seconde).
 */
public class ManaMotorScreen extends Screen {
	private static final int WIDTH = 260;
	private final BlockPos pos;

	public ManaMotorScreen(BlockPos pos) {
		super(Component.translatable("block.mushoku.mana_motor.choose"));
		this.pos = pos;
	}

	private ManaMotorBlockEntity motor() {
		return minecraft.level != null && minecraft.level.getBlockEntity(pos) instanceof ManaMotorBlockEntity m ? m : null;
	}

	@Override
	protected void init() {
		int x = (width - WIDTH) / 2;
		int y = height / 2 - 50;
		boolean creative = minecraft.player != null && minecraft.player.isCreative();
		for (Element school : ManaMotorRules.SCHOOLS) {
			boolean mastered = creative || minecraft.player != null
					&& ElementalMovement.masteredRank(MagicState.get(minecraft.player), school) != null;
			Component label = Component.translatable("block.mushoku.mana_motor.school", school.displayName(),
					Math.round(ManaMotorRules.capacityPerRpm(school) * ManaMotorRules.MAX_SPEED),
					String.format(java.util.Locale.ROOT, "%.1f", ManaMotorRules.manaPerSecond(school, ManaMotorRules.MAX_SPEED, false)));
			Button button = Button.builder(label, b -> {
				ClientPlayNetworking.send(new CreateContent.BindMotor(pos, school.getSerializedName()));
				onClose();
			}).bounds(x, y, WIDTH, 20).build();
			button.active = mastered;
			if (!mastered) {
				button.setTooltip(net.minecraft.client.gui.components.Tooltip.create(
						Component.translatable("block.mushoku.mana_motor.not_mastered", school.displayName())));
			}
			addRenderableWidget(button);
			y += 24;
		}
		addRenderableWidget(Button.builder(Component.translatable("gui.back"), b -> onClose())
				.bounds(x + WIDTH / 2 - 50, y + 6, 100, 20).build());
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick) {
		super.extractRenderState(graphics, mouseX, mouseY, partialTick);
		int y = height / 2 - 50;
		graphics.centeredText(font, title, width / 2, y - 34, 0xFFFFD35C);
		ManaMotorBlockEntity motor = motor();
		Component state = motor == null ? Component.empty() : motor.status();
		graphics.centeredText(font, state, width / 2, y - 20, 0xFFB8D8FF);
		graphics.centeredText(font, Component.translatable("block.mushoku.mana_motor.hint"), width / 2, y - 9, 0xFF9A9AA8);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
