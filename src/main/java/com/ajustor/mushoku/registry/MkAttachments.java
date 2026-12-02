package com.ajustor.mushoku.registry;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.magic.MagicData;
import net.fabricmc.fabric.api.attachment.v1.AttachmentRegistry;
import net.fabricmc.fabric.api.attachment.v1.AttachmentSyncPredicate;
import net.fabricmc.fabric.api.attachment.v1.AttachmentType;
import net.minecraft.network.codec.ByteBufCodecs;

public final class MkAttachments {
	/** La magie du joueur : sauvegardée, gardée à la mort, envoyée à son seul client. */
	public static final AttachmentType<MagicData> MAGIC = AttachmentRegistry.<MagicData>builder()
			.persistent(MagicData.CODEC)
			.initializer(() -> MagicData.DEFAULT)
			.copyOnDeath()
			.syncWith(ByteBufCodecs.fromCodecWithRegistries(MagicData.CODEC), AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(Mushoku.id("magic"));

	private MkAttachments() {
	}

	public static void register() {
	}
}
