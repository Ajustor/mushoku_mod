package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.race.Race;
import com.ajustor.mushoku.race.RaceEffects;
import com.ajustor.mushoku.registry.MkAttachments;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.CameraType;

/**
 * L'apparence du joueur suit sa race : on choisit chaque race tour à tour, le client reçoit la race (visible de
 * tous) et on photographie le joueur de face, en vue à la troisième personne.
 */
public class RaceLooksTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode creative @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			server.runCommand("tp @a 0 -60 0 0 0");
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.THIRD_PERSON_FRONT));
			context.waitTicks(10);
			check(context.computeOnClient(mc -> mc.player.getAttached(MkAttachments.RACE)) == null,
					"Une race avant d'avoir choisi");
			for (Race race : Race.values()) {
				server.runOnServer(s -> {
					var p = s.getPlayerList().getPlayers().getFirst();
					MagicState.update(p, data -> data.withRace(race));
					RaceEffects.apply(p);
				});
				context.waitTicks(10);
				check(context.computeOnClient(mc -> mc.player.getAttached(MkAttachments.RACE)) == race,
						"Le client ne voit pas la race " + race);
				context.takeScreenshot("race_look_" + race.getSerializedName());
			}
			context.runOnClient(mc -> mc.options.setCameraType(CameraType.FIRST_PERSON));
		}
	}
}
