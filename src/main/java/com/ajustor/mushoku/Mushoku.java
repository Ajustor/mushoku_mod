package com.ajustor.mushoku;

import com.ajustor.mushoku.command.MushokuCommand;
import com.ajustor.mushoku.magic.Casting;
import com.ajustor.mushoku.magic.Mana;
import com.ajustor.mushoku.network.MkNetwork;
import com.ajustor.mushoku.race.RaceEffects;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.registry.MkComponents;
import com.ajustor.mushoku.registry.MkEntities;
import com.ajustor.mushoku.registry.MkItems;
import com.ajustor.mushoku.registry.MkLoot;
import com.ajustor.mushoku.world.TemporaryBlocks;
import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.command.v2.CommandRegistrationCallback;
import net.minecraft.resources.Identifier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * Mushoku : la magie du roman Mushoku Tensei dans Minecraft. Races jouables, mana qui grandit à
 * force d'être vidé, sorts appris dans des manuels et des parchemins, incantations dites au micro, et
 * lancer sans incantation (muei) pour qui maîtrise assez un sort.
 */
public final class Mushoku implements ModInitializer {
	public static final String MOD_ID = "mushoku";
	public static final Logger LOG = LoggerFactory.getLogger(MOD_ID);

	public static Identifier id(String path) {
		return Identifier.fromNamespaceAndPath(MOD_ID, path);
	}

	@Override
	public void onInitialize() {
		MkComponents.register();
		MkAttachments.register();
		com.ajustor.mushoku.sword.SwordArts.register();
		com.ajustor.mushoku.magic.DemonEye.register();
		com.ajustor.mushoku.particle.MkParticles.register();
		com.ajustor.mushoku.registry.MkBlocks.register();
		com.ajustor.mushoku.circle.MagicCircles.register();
		com.ajustor.mushoku.world.DemonStructures.register();
		com.ajustor.mushoku.world.GoblinCamp.register();
		com.ajustor.mushoku.dungeon.GateRuin.register();
		com.ajustor.mushoku.dungeon.Dungeons.register();
		com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity.register();
		MkEntities.register();
		com.ajustor.mushoku.registry.MkCharacters.register();
		com.ajustor.mushoku.compat.hearthborn.HearthbornCompat.registerCompanions();
		com.ajustor.mushoku.registry.MkBeasts.register();
		com.ajustor.mushoku.character.CharacterSpawns.register();
		com.ajustor.mushoku.character.CompanionHomes.register();
		com.ajustor.mushoku.guild.Guild.register();
		com.ajustor.mushoku.guild.GuildHalls.register();
		com.ajustor.mushoku.academy.Academies.register();
		com.ajustor.mushoku.story.StoryQuests.register();
		MkItems.register();
		com.ajustor.mushoku.compat.create.CreateCompat.register();
		MkLoot.register();
		MkNetwork.register();
		Mana.register();
		com.ajustor.mushoku.magic.ElementalMovement.register();
		Casting.register();
		RaceEffects.register();
		TemporaryBlocks.register();
		com.ajustor.mushoku.world.MagicWeather.register();
		com.ajustor.mushoku.world.MagicTasks.register();
		com.ajustor.mushoku.world.BlockFx.register();
		CommandRegistrationCallback.EVENT.register((dispatcher, registries, environment) ->
				MushokuCommand.register(dispatcher));
	}
}
