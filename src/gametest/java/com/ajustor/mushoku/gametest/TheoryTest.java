package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.item.TheoryBookItem;
import com.ajustor.mushoku.magic.Casting;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.magic.Theory;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Les traités de théorie : un traité s'ouvre dans le lecteur de livres, sa lecture l'apprend pour toujours,
 * et sans la théorie on ne peut pas composer de sort dans le grimoire.
 */
public class TheoryTest implements FabricClientGameTest {
	private static final String INCANTATION = "Ô esprit du feu, rassemble tes flammes en une boule ardente et frappe mon ennemi, Boule de Braise !";

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static int customSpells(MinecraftServer s) {
		return MagicState.get(player(s)).customSpells().size();
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode survival @a");
			context.waitTicks(20);
			// Un mage qui connaît déjà la Boule de feu, mais aucune théorie.
			server.runOnServer(s -> MagicState.set(player(s), MagicState.get(player(s)).learn(Spells.FIREBALL.id())));

			server.runOnServer(s -> Casting.create(player(s), "Boule de Braise", INCANTATION));
			context.waitTicks(5);
			check(server.computeOnServer(TheoryTest::customSpells) == 0, "Sort créé sans la théorie");

			// Lire les traités : l'introduction, le feu, les formes.
			for (Theory theory : new Theory[] {Theory.INTRODUCTION, Theory.FIRE, Theory.FORMS}) {
				server.runOnServer(s -> {
					ServerPlayer p = player(s);
					p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MkItems.THEORY_BOOKS.get(theory)));
					p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
				});
			}
			context.waitTicks(5);
			check(server.computeOnServer(s -> Theory.known(player(s)).size()) == 3, "Les traités n'ont pas été appris");
			// Le progrès « Théorie » est accordé, et l'arbre du mod est chargé.
			check(server.computeOnServer(s -> {
				var holder = s.getAdvancements().get(com.ajustor.mushoku.Mushoku.id("theory"));
				return holder != null && player(s).getAdvancements().getOrStartProgress(holder).isDone();
			}), "Progrès « Théorie » non accordé");
			check(server.computeOnServer(s -> s.getAdvancements().get(com.ajustor.mushoku.Mushoku.id("demon_eye")) != null),
					"Progrès du continent démon introuvable");

			// Le livre s'ouvre côté client.
			context.runOnClient(mc -> TheoryBookItem.opener.accept(Theory.FIRE));
			context.waitForScreen(BookViewScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("theory_fire_book");
			context.setScreen(() -> null);

			server.runOnServer(s -> Casting.create(player(s), "Boule de Braise", INCANTATION));
			context.waitTicks(5);
			check(server.computeOnServer(TheoryTest::customSpells) == 1, "Sort refusé malgré la théorie");

			// Un sort amplifié demande le traité de la grandeur.
			server.runOnServer(s -> Casting.create(player(s), "Grand Brasier",
					"Ô esprit du feu, que tes flammes forment une immense boule et réduisent tout en cendres, Grand Brasier !"));
			context.waitTicks(5);
			check(server.computeOnServer(TheoryTest::customSpells) == 1, "Sort amplifié créé sans le traité de la grandeur");

			// La théorie survit à la mort.
			server.runCommand("kill @a");
			context.waitTicks(20);
			server.runOnServer(s -> s.getPlayerList().respawn(player(s), false, net.minecraft.world.entity.Entity.RemovalReason.KILLED));
			context.waitTicks(20);
			check(server.computeOnServer(s -> Theory.known(player(s)).size()) == 3, "Théorie perdue à la mort");
		}
	}
}
