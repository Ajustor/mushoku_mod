package com.ajustor.mushoku.client.compat.create;

import com.ajustor.mushoku.compat.create.CreateContent;
import com.ajustor.mushoku.compat.create.ManaMotorBlock;
import com.zurrtum.create.client.AllBlockEntityBehaviours;
import com.zurrtum.create.client.AllBlockEntityRenders;
import com.zurrtum.create.client.AllPartialModels;
import com.zurrtum.create.client.content.kinetics.base.OrientedRotatingVisual;
import com.zurrtum.create.client.content.kinetics.motor.MotorValueBox;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.audio.KineticAudioBehaviour;
import com.zurrtum.create.client.foundation.blockEntity.behaviour.scrollValue.KineticScrollValueBehaviour;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;

/** Le côté client du moteur de mana : le réglage de vitesse de Create, l'arbre qui tourne, l'infobulle. */
public final class CreateClient {
	private CreateClient() {
	}

	public static void register() {
		AllBlockEntityBehaviours.add(CreateContent.MANA_MOTOR_ENTITY,
				ManaMotorTooltip::new,
				KineticAudioBehaviour::new,
				be -> new KineticScrollValueBehaviour(Component.translatable("block.mushoku.mana_motor.speed"), be, new MotorValueBox()));
		AllBlockEntityRenders.visual(CreateContent.MANA_MOTOR_ENTITY, ManaMotorRenderer::new,
				OrientedRotatingVisual.of(AllPartialModels.SHAFT_HALF));
		ManaMotorBlock.openScreen = pos -> Minecraft.getInstance().gui.setScreen(new ManaMotorScreen(pos));
	}
}
