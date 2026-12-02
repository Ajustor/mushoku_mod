package com.ajustor.mushoku.client.config;

import com.ajustor.mushoku.client.screen.OptionsScreen;
import com.terraformersmc.modmenu.api.ConfigScreenFactory;
import com.terraformersmc.modmenu.api.ModMenuApi;

/** Le bouton « Configurer » de Mod Menu ouvre les réglages du mod. */
public class ModMenuIntegration implements ModMenuApi {
	@Override
	public ConfigScreenFactory<?> getModConfigScreenFactory() {
		return OptionsScreen::new;
	}
}
