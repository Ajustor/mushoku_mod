package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import net.minecraft.advancements.AdvancementHolder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;

/**
 * Les progrès du mod (data/mushoku/advancement) : ils guident le joueur d'une étape à l'autre. La plupart
 * n'ont pas de déclencheur du jeu ; le code les accorde au bon moment, sous le critère « done ».
 */
public final class MkAdvancements {
	private MkAdvancements() {
	}

	public static void award(Player player, String name) {
		if (!(player instanceof ServerPlayer sp) || sp.level().getServer() == null) {
			return;
		}
		AdvancementHolder holder = sp.level().getServer().getAdvancements().get(Mushoku.id(name));
		if (holder != null) {
			sp.getAdvancements().award(holder, "done");
		}
	}
}
