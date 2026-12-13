package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.client.screen.SpellCreatorScreen;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.magic.Theory;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;

/**
 * L'écran de création annoté : la lecture des esprits et la fiche du sort, pour une attaque dont un mot
 * est écarté, un soin, et une incantation incomplète, à deux échelles d'interface. Les captures sont
 * dans build/run/clientGameTest/screenshots.
 */
public class SpellCreatorScreenTest implements FabricClientGameTest {
	private static final String VENIN = "Ô esprit du feu, que ta flamme et ton venin se rassemblent en une grande boule, Boule ardente !";
	private static final String HEAL = "Ô déesse de la vie, rends la santé à ce corps blessé, Souffle de vie";
	private static final String SIMPLE = "Ô esprit du feu, rassemble tes flammes en une boule ardente et frappe mon ennemi, Boule de Braise !";
	private static final String BROKEN = "une boule qui frappe fort";
	private static final String FUSION = "Ô esprit du feu, flamme ardente, unis-toi à la terre et à la roche en une boule, Boule de magma !";
	private static final String HINT = "Ô esprit du feu, flamme ardente, rassemble-toi en une boule et frappe la terre, Braise !";

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static void show(ClientGameTestContext context, String text, String shot) {
		context.runOnClient(mc -> ((SpellCreatorScreen) mc.gui.screen()).fill("", text));
		context.waitTicks(3);
		context.takeScreenshot(shot);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("gamemode survival @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(5);
			// Un mage qui connaît la Boule de feu et la théorie de base, pas celle de la grandeur.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicState.set(p, MagicState.get(p).learn(Spells.FIREBALL.id()).learn(Spells.HEALING.id()));
				for (Theory t : new Theory[] {Theory.INTRODUCTION, Theory.FIRE, Theory.FORMS, Theory.HEALING}) {
					Theory.learn(p, t);
				}
			});
			context.waitTicks(5);
			context.setScreen(() -> new SpellCreatorScreen(null));
			context.waitForScreen(SpellCreatorScreen.class);

			for (int scale : new int[] {2, 4}) {
				context.runOnClient(mc -> {
					mc.options.guiScale().set(scale);
					mc.resizeGui();
				});
				context.waitTicks(3);
				show(context, VENIN, "creator_venin_gui" + scale);
				check(!context.computeOnClient(mc -> ((SpellCreatorScreen) mc.gui.screen()).canCreate()),
						"Sort de puissance 2 créable sans le traité de la grandeur");
				show(context, HEAL, "creator_heal_gui" + scale);
				show(context, BROKEN, "creator_broken_gui" + scale);
				check(!context.computeOnClient(mc -> ((SpellCreatorScreen) mc.gui.screen()).canCreate()), "Incantation incomplète acceptée");
				show(context, SIMPLE, "creator_simple_gui" + scale);
				check(context.computeOnClient(mc -> ((SpellCreatorScreen) mc.gui.screen()).canCreate()), "Sort simple refusé à l'écran");
				show(context, HINT, "creator_fusion_hint_gui" + scale);
				// Feu mêlé de terre : il faut aussi connaître la terre.
				show(context, FUSION, "creator_fusion_locked_gui" + scale);
				check(!context.computeOnClient(mc -> ((SpellCreatorScreen) mc.gui.screen()).canCreate()),
						"Combinaison créable sans connaître la terre");
			}
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicState.set(p, MagicState.get(p).learn(Spells.EARTH_WALL.id()));
				Theory.learn(p, Theory.EARTH);
			});
			context.waitTicks(5);
			show(context, FUSION, "creator_fusion_gui4");
			check(context.computeOnClient(mc -> ((SpellCreatorScreen) mc.gui.screen()).canCreate()),
					"Combinaison refusée alors que les deux écoles sont connues");
		}
	}
}
