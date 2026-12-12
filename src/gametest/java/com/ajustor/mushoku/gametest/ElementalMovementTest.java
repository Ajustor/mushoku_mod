package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.magic.ElementalMovement;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkAttachments;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.block.Blocks;

/**
 * La maîtrise hors des sorts : sans la terre, pas de pilier ; la terre maîtrisée en dresse un qui soulève
 * le mage. Le vent intermédiaire amortit les chutes (et pas avant) ; le vent avancé donne le vol, qui
 * se retire quand le mana manque.
 */
public class ElementalMovementTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static void master(MinecraftServer s, String spell) {
		ServerPlayer p = player(s);
		MagicState.set(p, MagicState.get(p).learn(spell).withMastery(spell, 60).withMana(Float.MAX_VALUE));
	}

	/** Tombe de 12 blocs et renvoie la vie perdue. */
	private static float fall(ClientGameTestContext context, TestSingleplayerContext world, double x) {
		var server = world.getServer();
		server.runOnServer(s -> player(s).setHealth(20));
		server.runCommand("tp @a " + x + " -48 0.5");
		context.waitTicks(60);
		return server.computeOnServer(s -> 20 - player(s).getHealth());
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);

			// Sans maîtrise de la terre, rien ne se dresse.
			server.runOnServer(s -> ElementalMovement.raisePillar(player(s)));
			context.waitTicks(20);
			check(server.computeOnServer(s -> player(s).getY()) < -59.5, "Un pilier sans maîtrise de la terre");

			// La terre maîtrisée : un pilier de quatre blocs soulève le mage.
			server.runOnServer(s -> master(s, Spells.EARTH_WALL.id()));
			server.runOnServer(s -> ElementalMovement.raisePillar(player(s)));
			context.waitTicks(30);
			double top = server.computeOnServer(s -> player(s).getY());
			check(top > -56.5, "Le pilier n'a pas soulevé le mage (y=" + top + ")");
			check(server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(0, -60, 0)).is(Blocks.PACKED_MUD)),
					"Pas de terre tassée à la base du pilier");
			check(server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(0, -57, 0)).is(Blocks.MUD_BRICKS)),
					"Pas de briques au sommet du pilier");
			check(server.computeOnServer(s -> MagicState.get(player(s)).mana() < MagicState.get(player(s)).maxMana()),
					"Le pilier n'a pas coûté de mana");

			// Une chute de douze blocs blesse... sauf qui maîtrise le vent.
			check(fall(context, world, 10.5) > 2, "La chute n'a pas blessé sans maîtrise du vent");
			server.runOnServer(s -> master(s, Spells.GALE.id()));
			context.waitTicks(15);
			float hurt = fall(context, world, 14.5);
			check(hurt == 0, "Le vent n'a pas amorti la chute (" + hurt + " de dégâts)");
			check(!server.computeOnServer(s -> player(s).getAbilities().mayfly), "Le vol donné au rang intermédiaire");

			// Le vent avancé donne le vol...
			server.runOnServer(s -> master(s, Spells.TORNADO.id()));
			context.waitTicks(25);
			check(server.computeOnServer(s -> player(s).getAbilities().mayfly), "Pas de vol avec le vent avancé");
			check(server.computeOnServer(s -> Boolean.TRUE.equals(player(s).getAttached(MkAttachments.WIND_FLIGHT))),
					"Le vol du vent n'est pas marqué");
			// ... qui boit le mana, et se retire quand il manque.
			server.runCommand("tp @a 20.5 -50 0.5");
			context.waitTicks(2);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getAbilities().flying = true;
				p.onUpdateAbilities();
				MagicState.set(p, MagicState.get(p).withMana(8));
			});
			context.waitTicks(10);
			check(server.computeOnServer(s -> MagicState.get(player(s)).mana()) < 8, "Le vol n'a pas consommé de mana");
			context.waitTicks(40);
			check(!server.computeOnServer(s -> player(s).getAbilities().mayfly), "Le vol reste sans mana");
			check(!server.computeOnServer(s -> player(s).getAbilities().flying), "Le mage vole encore sans mana");
			check(server.computeOnServer(s -> player(s).getAttached(MkAttachments.WIND_FLIGHT) == null),
					"Le vol du vent est encore marqué");
			// Le mana qui remonte un peu ne suffit pas à repartir ; une réserve pleine, si.
			context.waitTicks(40);
			check(!server.computeOnServer(s -> player(s).getAbilities().mayfly), "Le vol revient avec un filet de mana");
			server.runOnServer(s -> MagicState.set(player(s), MagicState.get(player(s)).withMana(Float.MAX_VALUE)));
			context.waitTicks(15);
			check(server.computeOnServer(s -> player(s).getAbilities().mayfly), "Le vol ne revient pas avec le mana");

			// En créatif, on ne touche pas au vol du jeu.
			server.runCommand("gamemode creative @a");
			context.waitTicks(25);
			check(server.computeOnServer(s -> player(s).getAbilities().mayfly), "Le vol du créatif a été retiré");
		}
	}
}
