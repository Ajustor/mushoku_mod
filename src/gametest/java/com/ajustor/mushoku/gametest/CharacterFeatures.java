package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.CharacterRoster;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.entity.SpellProjectile;
import com.ajustor.mushoku.magic.DemonEye;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.registry.MkCharacters;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.MerchantScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.monster.Vex;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Vérifie en jeu le commerce des habitants, l'œil de Kishirika et les pouvoirs des boss : les familiers de
 * Perugius, la magie de perturbation d'Orsted, l'immortalité de Badigadi, et le registre des personnages.
 */
public class CharacterFeatures implements FabricClientGameTest {
	private static final AABB AREA = new AABB(-100, -70, -100, 100, 0, 100);

	private static CharacterEntity find(MinecraftServer server, NovelCharacter c) {
		List<CharacterEntity> found = server.overworld().getEntities(MkCharacters.type(c), AREA, e -> true);
		if (found.isEmpty()) {
			throw new AssertionError(c.id() + " introuvable");
		}
		return found.getFirst();
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static void trade(ClientGameTestContext context, TestSingleplayerContext world, NovelCharacter c) {
		world.getServer().runOnServer(server -> {
			CharacterEntity e = find(server, c);
			ServerPlayer player = server.getPlayerList().getPlayers().getFirst();
			check(!e.getOffers().isEmpty(), c.id() + " n'a rien à vendre");
			e.setTradingPlayer(player);
			e.openTradingScreen(player, e.getDisplayName(), 0);
		});
		context.waitForScreen(MerchantScreen.class);
		context.waitTicks(5);
		context.takeScreenshot("trade_" + c.id());
		context.setScreen(() -> null);
		context.waitTicks(5);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty normal");
			server.runCommand("gamemode creative @a");
			server.runCommand("summon mushoku:lilia 0 -60 4 {NoAI:1b}");
			server.runCommand("summon mushoku:kishirika 3 -60 4 {NoAI:1b}");
			server.runCommand("summon mushoku:badigadi 30 -60 4 {NoAI:1b}");
			server.runCommand("summon mushoku:perugius 50 -60 4");
			server.runCommand("summon mushoku:orsted 70 -60 4");
			server.runCommand("summon armor_stand 52 -60 10 {NoGravity:1b}");
			server.runCommand("summon armor_stand 72 -60 10 {NoGravity:1b}");
			context.waitTicks(40);
			context.setScreen(() -> null);
			server.runCommand("tp @a 1.5 -60 0 0 10");
			context.waitTicks(10);

			// Le commerce.
			trade(context, world, NovelCharacter.LILIA);
			trade(context, world, NovelCharacter.KISHIRIKA);

			// L'œil de prévoyance, offert pour toujours, et son icône à l'écran.
			server.runOnServer(s -> DemonEye.give(s.getPlayerList().getPlayers().getFirst()));
			context.waitTicks(10);
			check(context.computeOnClient(mc -> DemonEye.has(mc.player)), "L'œil n'est pas arrivé au client");
			context.takeScreenshot("foresight_hud");

			// Perugius et Orsted visent chacun leur mannequin.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				for (NovelCharacter c : new NovelCharacter[]{NovelCharacter.PERUGIUS, NovelCharacter.ORSTED}) {
					CharacterEntity boss = find(s, c);
					ArmorStand dummy = level.getEntitiesOfClass(ArmorStand.class, AREA).stream()
							.min(java.util.Comparator.comparingDouble(boss::distanceToSqr)).orElseThrow();
					boss.setTarget(dummy);
				}
			});
			// Orsted défait un sort lancé près de lui.
			int[] shotId = new int[1];
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				CharacterEntity orsted = find(s, NovelCharacter.ORSTED);
				ServerPlayer player = s.getPlayerList().getPlayers().getFirst();
				SpellProjectile shot = new SpellProjectile(level, player, Element.FIRE, SpellForm.BALL, 1, 4);
				shot.snapTo(orsted.getX() + 4, orsted.getY() + 1, orsted.getZ());
				level.addFreshEntity(shot);
				shotId[0] = shot.getId();
			});
			context.waitTicks(6);
			check(server.computeOnServer(s -> s.overworld().getEntity(shotId[0]) == null), "Orsted n'a pas défait le sort");

			// Perugius appelle ses familiers.
			server.waitFor(s -> !s.overworld().getEntitiesOfClass(Vex.class, AREA).isEmpty(), 400);
			server.runCommand("tp @a 50.5 -60 -2 0 10");
			context.waitTicks(10);
			context.takeScreenshot("perugius_familiars");

			// Badigadi se relève une fois, puis meurt pour de bon.
			server.runCommand("damage @e[type=mushoku:badigadi,limit=1] 2000 minecraft:mob_attack by @p");
			context.waitTicks(5);
			check(server.computeOnServer(s -> find(s, NovelCharacter.BADIGADI).isAlive()), "Badigadi n'est pas revenu");
			check(server.computeOnServer(s -> CharacterRoster.get(s).isAlive(NovelCharacter.BADIGADI)), "Badigadi absent du registre");
			server.runCommand("tp @a 30.5 -60 -2 0 10");
			context.waitTicks(5);
			context.takeScreenshot("badigadi_revived");
			// Il est invulnérable trois secondes après s'être relevé.
			context.waitTicks(70);
			server.runCommand("damage @e[type=mushoku:badigadi,limit=1] 2000 minecraft:mob_attack by @p");
			context.waitTicks(40);
			check(!server.computeOnServer(s -> CharacterRoster.get(s).isAlive(NovelCharacter.BADIGADI)),
					"Badigadi mort mais toujours au registre");
			check(server.computeOnServer(s -> CharacterRoster.get(s).isAlive(NovelCharacter.LILIA)), "Lilia absente du registre");
		}
	}
}
