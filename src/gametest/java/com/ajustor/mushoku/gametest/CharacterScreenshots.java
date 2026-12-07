package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.NovelCharacter;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;

/**
 * Place chaque personnage du roman devant la caméra et prend des captures de face, de trois quarts, de dos et de profil,
 * pour vérifier son modèle, sa texture et l'objet qu'il tient.
 */
public class CharacterScreenshots implements FabricClientGameTest {
	private static void shot(ClientGameTestContext context, TestSingleplayerContext world, String name, double x, double z,
			float yaw, float pitch) {
		world.getServer().runCommand("tp @a " + x + " -60 " + z + " " + yaw + " " + pitch);
		context.waitTicks(10);
		context.takeScreenshot(name);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			world.getServer().runCommand("time set noon");
			world.getServer().runCommand("difficulty peaceful");
			int x = 0;
			for (NovelCharacter c : NovelCharacter.values()) {
				world.getServer().runCommand("summon mushoku:" + c.id() + " " + x + " -60 0 {NoAI:1b,Rotation:[180f,0f]}");
				x += 10;
			}
			// Les bâtons et baguettes, alignés à l'écart des personnages.
			String[] staves = {"wand", "graduation_wand", "ranoa_wand", "apprentice_staff", "mage_staff", "roxy_staff",
					"healer_staff", "aqua_heartia", "saint_staff", "magic_crystal", "magic_textbook"};
			for (int i = 0; i < staves.length; i++) {
				world.getServer().runCommand("summon item_display " + (-40 + i * 1.1) + " -59 0 {item:{id:\"mushoku:" + staves[i]
						+ "\",count:1},item_display:\"gui\",transformation:{left_rotation:[0f,0f,0f,1f],"
						+ "right_rotation:[0f,0f,0f,1f],translation:[0f,0f,0f],scale:[1.2f,1.2f,1.2f]}}");
			}
			context.waitTicks(40);
			// Ferme le choix de race du mod.
			context.setScreen(() -> null);
			shot(context, world, "staves", -40 + (staves.length - 1) * 0.55, -6.4, 0, 8);
			x = 0;
			for (NovelCharacter c : NovelCharacter.values()) {
				float k = Math.max(1, c.scale());
				shot(context, world, c.id() + "_front", x + 0.5, -3.2 * k, 0, 12 / k);
				shot(context, world, c.id() + "_side", x + 0.5 + 2.8 * k, -1.6 * k, 60, 12 / k);
				shot(context, world, c.id() + "_back", x + 0.5, 3.2 * k, 180, 12 / k);
				shot(context, world, c.id() + "_profile", x + 0.5 + 3.0 * k, 0.5, 90, 12 / k);
				x += 10;
			}
		}
	}
}
