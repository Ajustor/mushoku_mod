package com.ajustor.mushoku.client.mixin;

import com.ajustor.mushoku.client.config.ModLanguage;
import net.minecraft.client.resources.language.ClientLanguage;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** Les textes du mod dans la langue choisie dans ses réglages, quelle que soit celle du jeu. */
@Mixin(ClientLanguage.class)
public class ClientLanguageMixin {
	@Inject(method = "getOrDefault", at = @At("HEAD"), cancellable = true)
	private void mushoku$override(String key, String fallback, CallbackInfoReturnable<String> cir) {
		String text = ModLanguage.lookup(key);
		if (text != null) {
			cir.setReturnValue(text);
		}
	}

	@Inject(method = "has", at = @At("HEAD"), cancellable = true)
	private void mushoku$has(String key, CallbackInfoReturnable<Boolean> cir) {
		if (ModLanguage.lookup(key) != null) {
			cir.setReturnValue(true);
		}
	}
}
