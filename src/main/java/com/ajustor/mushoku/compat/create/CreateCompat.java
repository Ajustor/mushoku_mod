package com.ajustor.mushoku.compat.create;

import net.fabricmc.loader.api.FabricLoader;

/**
 * Create (le portage Fabric, Create Fly) n'est pas requis. Seule cette classe le nomme sans le charger :
 * tout ce qui touche à Create est dans {@link CreateContent}, appelé seulement s'il est installé.
 */
public final class CreateCompat {
	private static final boolean LOADED = FabricLoader.getInstance().isModLoaded("create");

	private CreateCompat() {
	}

	public static boolean loaded() {
		return LOADED;
	}

	public static void register() {
		if (LOADED) {
			CreateContent.register();
		}
	}
}
