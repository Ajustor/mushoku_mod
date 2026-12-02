package com.ajustor.mushoku.magic;

import com.ajustor.mushoku.registry.MkAttachments;
import net.minecraft.world.entity.player.Player;

import java.util.function.UnaryOperator;

/** Lire et changer la magie d'un joueur. */
public final class MagicState {
	private MagicState() {
	}

	public static MagicData get(Player player) {
		MagicData data = player.getAttached(MkAttachments.MAGIC);
		return data == null ? MagicData.DEFAULT : data;
	}

	public static MagicData set(Player player, MagicData data) {
		player.setAttached(MkAttachments.MAGIC, data);
		return data;
	}

	public static MagicData update(Player player, UnaryOperator<MagicData> change) {
		return set(player, change.apply(get(player)));
	}
}
