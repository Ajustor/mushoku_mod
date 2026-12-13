package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.block.ManaReserveBlockEntity;
import com.ajustor.mushoku.compat.create.ManaMotorBlockEntity;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * Lié au vent, le moteur tourne et coûte ; réglé plus vite, il coûte plus ; au loin, double ; sans mana,
 * il cale ; une réserve posée contre lui le relance. Un moteur dont le mage n'est pas là tourne sur sa
 * réserve.
 */
final class ManaMotorScene {
	private static final BlockPos MOTOR = new BlockPos(2, -60, 0);
	private static final BlockPos ABSENT = new BlockPos(2, -60, 6);

	private ManaMotorScene() {
	}

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static ManaMotorBlockEntity motor(MinecraftServer s, BlockPos pos) {
		return (ManaMotorBlockEntity) s.overworld().getBlockEntity(pos);
	}

	static void run(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 -60 0.5 -90 20");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);

			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicState.set(p, MagicState.get(p).learn(Spells.GALE.id()).withMastery(Spells.GALE.id(), 60).withMana(MagicState.get(p).maxMana()));
			});
			server.runCommand("setblock 2 -60 0 mushoku:mana_motor[facing=east]");
			server.runCommand("setblock 3 -60 0 create:shaft[axis=x]");
			server.runCommand("setblock 4 -60 0 create:shaft[axis=x]");
			context.waitTicks(5);

			// Sans mage, il ne tourne pas.
			context.waitTicks(25);
			check(server.computeOnServer(s -> motor(s, MOTOR).getSpeed() == 0), "Un moteur sans mage tourne");

			// Lié au vent : il tourne, et coûte.
			server.runOnServer(s -> motor(s, MOTOR).bind(player(s), Element.WIND));
			context.waitTicks(30);
			check(server.computeOnServer(s -> Math.abs(motor(s, MOTOR).getSpeed()) == 16), "Le moteur lié ne tourne pas à 16");
			float slow = server.computeOnServer(s -> motor(s, MOTOR).cost());
			check(slow > 0, "Le moteur ne coûte rien");
			check(server.computeOnServer(s -> Math.abs(((com.zurrtum.create.content.kinetics.base.KineticBlockEntity)
					s.overworld().getBlockEntity(new BlockPos(4, -60, 0))).getSpeed()) == 16), "L'arbre n'est pas entraîné");
			context.takeScreenshot("mana_motor_running");

			// Plus vite, plus cher.
			server.runOnServer(s -> motor(s, MOTOR).generatedSpeed.setValue(256));
			context.waitTicks(30);
			float fast = server.computeOnServer(s -> motor(s, MOTOR).cost());
			check(fast > slow * 10, "Plus vite ne coûte pas plus (" + slow + " -> " + fast + ")");
			check(server.computeOnServer(s -> Math.abs(motor(s, MOTOR).getSpeed()) == 256), "Le moteur n'a pas accéléré");

			// Au loin : double.
			server.runCommand("tp @a 60.5 -60 0.5");
			context.waitTicks(30);
			float far = server.computeOnServer(s -> motor(s, MOTOR).cost());
			check(Math.abs(far - 2 * fast) < 0.01f, "De loin, le prix n'a pas doublé (" + fast + " -> " + far + ")");
			check(server.computeOnServer(s -> motor(s, MOTOR).source() == ManaMotorBlockEntity.Source.MAGE_FAR), "Source pas « au loin »");

			// Sans mana : il cale.
			server.runOnServer(s -> MagicState.set(player(s), MagicState.get(player(s)).withMana(0)));
			context.waitTicks(30);
			check(server.computeOnServer(s -> !motor(s, MOTOR).running() && motor(s, MOTOR).getSpeed() == 0), "Le moteur tourne sans mana");

			// Une réserve contre lui : il repart, sur elle.
			server.runCommand("setblock 2 -59 0 mushoku:mana_reserve");
			server.runOnServer(s -> ((ManaReserveBlockEntity) s.overworld().getBlockEntity(new BlockPos(2, -59, 0))).fill(500));
			context.waitTicks(30);
			check(server.computeOnServer(s -> motor(s, MOTOR).source() == ManaMotorBlockEntity.Source.RESERVE), "La réserve n'a pas pris le relais");
			check(server.computeOnServer(s -> ((ManaReserveBlockEntity) s.overworld().getBlockEntity(new BlockPos(2, -59, 0))).mana() < 500),
					"La réserve ne s'est pas vidée");

			// Un moteur dont le mage n'est pas en ligne tourne sur sa réserve.
			server.runCommand("setblock 2 -60 6 mushoku:mana_motor[facing=east]{owner:[I;1,2,3,4],owner_name:\"Absent\",school:\"earth\",ScrollValue:64}");
			server.runCommand("setblock 2 -59 6 mushoku:mana_reserve");
			server.runOnServer(s -> ((ManaReserveBlockEntity) s.overworld().getBlockEntity(new BlockPos(2, -59, 6))).fill(200));
			context.waitTicks(30);
			check(server.computeOnServer(s -> motor(s, ABSENT).running() && motor(s, ABSENT).source() == ManaMotorBlockEntity.Source.RESERVE),
					"Le moteur d'un mage absent ne tourne pas sur sa réserve");
			server.runCommand("tp @a -3.5 -58.5 3 -90 18");
			context.waitTicks(10);
			context.takeScreenshot("mana_motor_reserve");
		}
	}
}
