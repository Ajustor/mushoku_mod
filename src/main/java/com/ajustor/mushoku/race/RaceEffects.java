package com.ajustor.mushoku.race;

import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayConnectionEvents;
import net.fabricmc.fabric.api.networking.v1.ServerPlayNetworking;
import net.minecraft.core.Holder;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

/**
 * Le corps de chaque race : des modificateurs d'attributs (vie, vitesse, taille, force), remis à
 * chaque connexion et chaque réapparition, et quelques dons (les hommes-bêtes voient la nuit).
 */
public final class RaceEffects {
	private static final Identifier MODIFIER = Mushoku.id("race");

	private RaceEffects() {
	}

	public static void register() {
		ServerPlayConnectionEvents.JOIN.register((handler, sender, server) -> {
			ServerPlayer player = handler.player;
			apply(player);
			if (!MagicState.get(player).raceChosen()) {
				ServerPlayNetworking.send(player, new MkNetwork.OpenRaceScreen());
			}
		});
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> apply(newPlayer));
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 100 != 0) {
				return;
			}
			for (ServerPlayer player : server.getPlayerList().getPlayers()) {
				if (MagicState.get(player).race() == Race.BEASTFOLK) {
					// Assez long pour ne jamais clignoter (sous 10 s, la vision nocturne vacille).
					player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false, false));
				}
			}
		});
	}

	public static void apply(ServerPlayer player) {
		Race race = MagicState.get(player).race();
		if (MagicState.get(player).raceChosen()) {
			com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.syncRace(player, race);
		}
		set(player, Attributes.MAX_HEALTH, race.extraHealth(), AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.MOVEMENT_SPEED, race.speed(), AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		// Avec Hearthborn, la taille de la race borne son gène de taille : pas de second modificateur.
		set(player, Attributes.SCALE, com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.loaded() ? 0 : race.scale() - 1,
				AttributeModifier.Operation.ADD_MULTIPLIED_BASE);
		set(player, Attributes.ATTACK_DAMAGE, race.attack(), AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.MINING_EFFICIENCY, race == Race.DWARF ? 3 : 0, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.JUMP_STRENGTH, race == Race.BEASTFOLK ? 0.08 : 0, AttributeModifier.Operation.ADD_VALUE);
		set(player, Attributes.SAFE_FALL_DISTANCE, race == Race.BEASTFOLK ? 3 : 0, AttributeModifier.Operation.ADD_VALUE);
		if (race != Race.BEASTFOLK) {
			MobEffectInstance vision = player.getEffect(MobEffects.NIGHT_VISION);
			if (vision != null && vision.isAmbient()) {
				player.removeEffect(MobEffects.NIGHT_VISION);
			}
		}
		if (player.getHealth() > player.getMaxHealth()) {
			player.setHealth(player.getMaxHealth());
		}
	}

	private static void set(ServerPlayer player, Holder<Attribute> attribute, double amount,
			AttributeModifier.Operation operation) {
		AttributeInstance instance = player.getAttribute(attribute);
		if (instance == null) {
			return;
		}
		if (amount == 0) {
			instance.removeModifier(MODIFIER);
		} else {
			instance.addOrUpdateTransientModifier(new AttributeModifier(MODIFIER, amount, operation));
		}
	}
}
