package com.ajustor.mushoku.gametest;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.sounds.SoundSource;

/** Les tests en jeu n'ont pas besoin de son : on coupe le volume principal dès le démarrage. */
public class MuteDuringTests implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientLifecycleEvents.CLIENT_STARTED.register(mc -> mc.options.getSoundSourceOptionInstance(SoundSource.MASTER).set(0.0));
	}
}
