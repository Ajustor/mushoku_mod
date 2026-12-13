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

	/** La race choisie, visible de tous : le client en tire l'apparence du joueur (oreilles, queue, joyau...). */
	public static final AttachmentType<com.ajustor.mushoku.race.Race> RACE = AttachmentRegistry.<com.ajustor.mushoku.race.Race>builder()
			.persistent(com.ajustor.mushoku.race.Race.CODEC)
			.copyOnDeath()
			.syncWith(ByteBufCodecs.fromCodec(com.ajustor.mushoku.race.Race.CODEC), AttachmentSyncPredicate.all())
			.buildAndRegister(Mushoku.id("race"));

	/** Le portail par lequel le joueur est entré dans un donjon : on l'y ramène en sortant. */
	public static final AttachmentType<net.minecraft.core.GlobalPos> DUNGEON_RETURN = AttachmentRegistry.<net.minecraft.core.GlobalPos>builder()
			.persistent(net.minecraft.core.GlobalPos.CODEC)
			.copyOnDeath()
			.buildAndRegister(Mushoku.id("dungeon_return"));

	/** L'œil démoniaque de prévoyance, offert par Kishirika : pour toujours, même après la mort. */
	public static final AttachmentType<Boolean> DEMON_EYE = AttachmentRegistry.<Boolean>builder()
			.persistent(com.mojang.serialization.Codec.BOOL)
			.copyOnDeath()
			.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(Mushoku.id("demon_eye"));

	/** Le dossier d'aventurier du joueur à la guilde : gardé à la mort, envoyé à son seul client. */
	/** Les quêtes racontées par les personnages : en cours et finies. */
	public static final AttachmentType<com.ajustor.mushoku.story.StoryData> STORY =
			AttachmentRegistry.<com.ajustor.mushoku.story.StoryData>builder()
					.persistent(com.ajustor.mushoku.story.StoryData.CODEC)
					.initializer(() -> com.ajustor.mushoku.story.StoryData.DEFAULT)
					.copyOnDeath()
					.syncWith(ByteBufCodecs.fromCodec(com.ajustor.mushoku.story.StoryData.CODEC), AttachmentSyncPredicate.targetOnly())
					.buildAndRegister(Mushoku.id("story"));

	public static final AttachmentType<com.ajustor.mushoku.guild.AdventurerData> ADVENTURER =
			AttachmentRegistry.<com.ajustor.mushoku.guild.AdventurerData>builder()
					.persistent(com.ajustor.mushoku.guild.AdventurerData.CODEC)
					.initializer(() -> com.ajustor.mushoku.guild.AdventurerData.DEFAULT)
					.copyOnDeath()
					.syncWith(ByteBufCodecs.fromCodec(com.ajustor.mushoku.guild.AdventurerData.CODEC), AttachmentSyncPredicate.targetOnly())
					.buildAndRegister(Mushoku.id("adventurer"));

	/** Les traités de magie que le joueur a étudiés : pour toujours, même après la mort. */
	public static final AttachmentType<java.util.List<String>> THEORY = AttachmentRegistry.<java.util.List<String>>builder()
			.persistent(com.mojang.serialization.Codec.STRING.listOf())
			.copyOnDeath()
			.syncWith(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(Mushoku.id("theory"));

	/** Les techniques d'épée du joueur et leur maîtrise : gardées à la mort, envoyées à son seul client. */
	public static final AttachmentType<com.ajustor.mushoku.sword.SwordData> SWORD = AttachmentRegistry.<com.ajustor.mushoku.sword.SwordData>builder()
			.persistent(com.ajustor.mushoku.sword.SwordData.CODEC)
			.copyOnDeath()
			.syncWith(ByteBufCodecs.fromCodec(com.ajustor.mushoku.sword.SwordData.CODEC), AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(Mushoku.id("sword"));

	/**
	 * Les cases de la roue de choix rapide : un sort (son id) ou une technique (« sword:&lt;id&gt; »), vide si
	 * la case est libre. Gardée par monde, car les sorts créés n'ont pas le même id d'un monde à l'autre.
	 */
	public static final AttachmentType<java.util.List<String>> WHEEL = AttachmentRegistry.<java.util.List<String>>builder()
			.persistent(com.mojang.serialization.Codec.STRING.listOf())
			.copyOnDeath()
			.syncWith(ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list()), AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(Mushoku.id("wheel"));

	/**
	 * Le vol que le vent maîtrisé donne au joueur (et non le créatif ou un autre mod) : gardé, pour le
	 * lui retirer à coup sûr s'il n'y a plus droit, même après un arrêt brutal du serveur.
	 */
	/** Vrai si le joueur épargne le terrain : ses sorts ne creusent ni ne brûlent plus rien pour de bon. */
	public static final AttachmentType<Boolean> SPARE_TERRAIN = AttachmentRegistry.<Boolean>builder()
			.persistent(com.mojang.serialization.Codec.BOOL)
			.copyOnDeath()
			.syncWith(ByteBufCodecs.BOOL, AttachmentSyncPredicate.targetOnly())
			.buildAndRegister(Mushoku.id("spare_terrain"));

	public static final AttachmentType<Boolean> WIND_FLIGHT = AttachmentRegistry.<Boolean>builder()
			.persistent(com.mojang.serialization.Codec.BOOL)
			.copyOnDeath()
			.buildAndRegister(Mushoku.id("wind_flight"));

	/** Les usages de la maîtrise (pilier de terre, chute amortie, vol) dont le joueur a déjà été prévenu. */
	public static final AttachmentType<Integer> MOVEMENT_ARTS = AttachmentRegistry.<Integer>builder()
			.persistent(com.mojang.serialization.Codec.INT)
			.copyOnDeath()
			.buildAndRegister(Mushoku.id("movement_arts"));

	private MkAttachments() {
	}

	public static void register() {
	}
}
