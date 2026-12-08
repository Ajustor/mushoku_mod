package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.registry.MkCharacters;
import com.ajustor.mushoku.story.StoryData;
import com.ajustor.mushoku.story.StoryQuests;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;

/**
 * Les quêtes racontées par les personnages : Paul propose sa quête sans empêcher le commerce, la chasse
 * avance (et l'hydre compte pour qui l'abat), la quête se rend contre récompense, la suivante s'ouvre, tout
 * survit à la mort ; Roxy enseigne toujours avec une quête en cours, et les Migurd reçoivent le message ;
 * Ghislaine prend les livres qu'on lui rapporte.
 */
public class StoryQuestTest implements FabricClientGameTest {
	private static final AABB AREA = new AABB(-100, -70, -100, 100, 0, 100);

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static void click(TestServerContext server, NovelCharacter c) {
		server.runOnServer(s -> {
			CharacterEntity e = s.overworld().getEntities(MkCharacters.type(c), AREA, x -> true).getFirst();
			e.interact(player(s), InteractionHand.MAIN_HAND, net.minecraft.world.phys.Vec3.ZERO);
		});
	}

	private static StoryData data(TestServerContext server) {
		return server.computeOnServer(s -> StoryQuests.data(player(s)));
	}

	private static int count(TestServerContext server, net.minecraft.world.item.Item item) {
		return server.computeOnServer(s -> player(s).getInventory().countItem(item));
	}

	private static void kill(ClientGameTestContext context, TestServerContext server, String type, int n) {
		for (int i = 0; i < n; i++) {
			server.runCommand("summon " + type + " 0 -60 12 {NoAI:1b}");
			server.runCommand("damage @e[type=" + type + ",limit=1,sort=nearest] 9999 minecraft:player_attack by @p");
			context.waitTicks(3);
		}
		context.waitTicks(5);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty normal");
			server.runCommand("gamemode survival @a");
			server.runCommand("summon mushoku:paul -2 -60 4 {NoAI:1b}");
			server.runCommand("summon mushoku:roxy 0 -60 4 {NoAI:1b}");
			server.runCommand("summon mushoku:ghislaine 2 -60 4 {NoAI:1b}");
			server.runCommand("summon mushoku:migurd 4 -60 4 {NoAI:1b}");
			server.runCommand("tp @a 0.5 -60 0.5 0 10");
			context.waitTicks(30);

			// Paul propose sa quête... et ouvre quand même son étal.
			click(server, NovelCharacter.PAUL);
			context.waitForScreen(MerchantScreen.class);
			check(data(server).active().containsKey("paul_buena"), "Paul n'a pas proposé sa quête");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.takeScreenshot("story_offer");

			// La chasse avance, puis il ne reste qu'à revenir le voir.
			kill(context, server, "minecraft:zombie", 8);
			check(data(server).active().get("paul_buena").step() == 1, "La chasse n'a pas avancé : " + data(server));
			int emeralds = count(server, Items.EMERALD);
			click(server, NovelCharacter.PAUL);
			context.waitTicks(5);
			check(data(server).done().contains("paul_buena"), "La quête n'a pas été rendue");
			check(count(server, Items.EMERALD) - emeralds == 12, "Pas d'émeraudes");
			check(count(server, Items.IRON_SWORD) == 1, "Pas d'épée");
			context.setScreen(() -> null);

			// La quête suivante : l'hydre, abattue par le joueur, compte pour lui.
			click(server, NovelCharacter.PAUL);
			context.waitTicks(5);
			context.setScreen(() -> null);
			check(data(server).active().containsKey("paul_zenith"), "Paul n'a pas proposé la quête de Zenith");
			kill(context, server, "mushoku:manatite_hydra", 1);
			check(data(server).active().get("paul_zenith").step() == 1, "L'hydre n'a pas compté : " + data(server));

			// Tout survit à la mort.
			server.runCommand("kill @a");
			context.waitTicks(20);
			context.runOnClient(mc -> mc.player.respawn());
			context.waitFor(mc -> mc.player != null && mc.player.isAlive());
			context.waitTicks(20);
			context.takeScreenshot("story_respawn");
			check(data(server).active().get("paul_zenith").step() == 1, "La quête est perdue à la mort");
			check(data(server).done().contains("paul_buena"), "Les quêtes finies sont perdues à la mort");
			server.runCommand("tp @a 0.5 -60 0.5 0 10");
			context.waitTicks(10);

			// Roxy enseigne d'abord ; sa quête vient quand on connaît la boule d'eau, et elle enseigne encore.
			click(server, NovelCharacter.ROXY);
			context.waitTicks(5);
			check(server.computeOnServer(s -> MagicState.get(player(s)).spell("water_ball").isPresent()), "Roxy n'a pas enseigné");
			check(!data(server).active().containsKey("roxy_home"), "Roxy a proposé sa quête trop tôt");
			click(server, NovelCharacter.ROXY);
			context.waitTicks(5);
			check(data(server).active().containsKey("roxy_home"), "Roxy n'a pas proposé sa quête");
			server.runCommand("mushoku mastery @a water_ball 30");
			click(server, NovelCharacter.ROXY);
			context.waitTicks(5);
			check(server.computeOnServer(s -> MagicState.get(player(s)).spell("waterfall").isPresent()),
					"Roxy n'enseigne plus quand une quête est en cours");
			click(server, NovelCharacter.MIGURD);
			context.waitTicks(5);
			check(data(server).active().get("roxy_home").step() == 1, "Le Migurd n'a pas reçu le message");
			click(server, NovelCharacter.ROXY);
			context.waitTicks(5);
			check(data(server).done().contains("roxy_home"), "La quête de Roxy n'a pas été rendue");

			// Ghislaine prend les livres.
			click(server, NovelCharacter.GHISLAINE);
			context.waitTicks(5);
			check(data(server).active().containsKey("ghislaine_reading"), "Ghislaine n'a pas proposé sa quête");
			server.runCommand("give @a minecraft:book 3");
			context.waitTicks(5);
			click(server, NovelCharacter.GHISLAINE);
			context.waitTicks(5);
			check(data(server).done().contains("ghislaine_reading"), "Ghislaine n'a pas pris les livres");
			check(count(server, Items.BOOK) == 0, "Les livres n'ont pas été pris");
			check(count(server, Items.DIAMOND_SWORD) == 1, "Pas d'épée de Ghislaine");
			context.setScreen(() -> null);
			context.waitTicks(5);
			context.takeScreenshot("story_chat");
		}
	}
}
