package com.ajustor.mushoku.gametest;

import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.minecraft.client.Minecraft;
import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.minecraft.sounds.SoundSource;

/**
 * Les tests en jeu n'ont pas besoin de son : le volume principal est coupé dès le démarrage, et gardé
 * à zéro à chaque tick (les tests rechargent les options, qui le remettraient).
 */
public class MuteDuringTests implements ClientModInitializer {
	@Override
	public void onInitializeClient() {
		ClientLifecycleEvents.CLIENT_STARTED.register(MuteDuringTests::mute);
		ClientTickEvents.START_CLIENT_TICK.register(MuteDuringTests::mute);
	}

	private static void mute(Minecraft mc) {
		var master = mc.options.getSoundSourceOptionInstance(SoundSource.MASTER);
		if (master.get() != 0.0) {
			master.set(0.0);
		}
	}
}
