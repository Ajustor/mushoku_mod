package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.client.hud.ChargeHud;
import com.ajustor.mushoku.magic.Casting;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Un projectile lancé reste prêt dans la main sans coûter de mana ; accroupi, on y verse son mana et la charge
 * monte d'un palier toutes les trois secondes. Un cristal magique rend du mana ; la réserve de mana se puise.
 */
public class ChargeHoldTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(net.minecraft.server.MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode survival @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			server.runCommand("tp @a 0 -60 0 0 0");
			// Une petite réserve, pour que la récupération ne masque pas ce que coûte la charge.
			server.runOnServer(s -> MagicState.update(player(s), d -> d.learn("water_ball").withMaxMana(40).withMana(40)));
			context.waitTicks(10);

			server.runOnServer(s -> Casting.startChant(player(s), "water_ball"));
			context.waitTicks(40);
			server.runOnServer(s -> {
				Casting.chantProgress(player(s), 1f);
				Casting.cast(player(s), "water_ball", false, false);
			});
			context.waitTicks(15);
			server.runOnServer(s -> MagicState.update(player(s), d -> d.withMana(20)));
			float before = server.computeOnServer(s -> MagicState.get(player(s)).mana());
			// Tenu sans rien verser : le sort reste prêt, sans coûter de mana, mais rien ne revient non plus.
			context.waitTicks(60);
			float held = server.computeOnServer(s -> MagicState.get(player(s)).mana());
			check(held == before, "Le mana bouge pendant qu'on tient le sort : " + before + " → " + held);
			check(context.computeOnClient(mc -> ChargeHud.charge()) < 1.05f, "La charge monte sans qu'on verse de mana");
			check(server.computeOnServer(s -> Casting.channel(player(s)).held()), "Le sort prêt s'est éteint");

			// Accroupi : on verse le mana, la charge monte d'un palier en trois secondes. Concentré sur le sort, le
			// mage ne récupère rien : seul ce qu'il verse compte.
			server.runOnServer(s -> MagicState.update(player(s), d -> d.withMaxMana(100).withMana(50)));
			context.getInput().holdKey(options -> options.keyShift);
			context.waitTicks(60);
			float charge = context.computeOnClient(mc -> ChargeHud.charge());
			float poured = server.computeOnServer(s -> MagicState.get(player(s)).mana());
			context.getInput().releaseKey(options -> options.keyShift);
			check(charge > 1.7f && charge < 2.3f, "Charge après trois secondes accroupi : " + charge);
			// 50 − 8 versés = 42 ; avec la récupération normale on serait à 48, avec le bonus de repos à 54.
			check(poured < 44, "Le repos rembourse ce qu'on verse dans le sort : " + poured);
			context.takeScreenshot("charge_held");
			server.runOnServer(s -> Casting.stopChant(player(s)));
			context.waitTicks(20);

			// Le cristal magique rend son mana.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicState.update(p, d -> d.withMaxMana(200).withMana(10));
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MkItems.MAGIC_CRYSTAL, 2));
				MkItems.MAGIC_CRYSTAL.use(p.level(), p, InteractionHand.MAIN_HAND);
			});
			check(server.computeOnServer(s -> MagicState.get(player(s)).mana()) >= 59, "Le cristal n'a pas rendu son mana");
			check(server.computeOnServer(s -> player(s).getMainHandItem().getCount()) == 1, "Le cristal n'a pas été consommé");

			// Le manuel de magie apprend ses sorts, puis se consume comme un parchemin.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MkItems.MAGIC_TEXTBOOK));
				MkItems.MAGIC_TEXTBOOK.use(p.level(), p, InteractionHand.MAIN_HAND);
			});
			check(server.computeOnServer(s -> MagicState.get(player(s)).learned().contains("fireball")), "Le manuel n'a rien appris");
			check(server.computeOnServer(s -> player(s).getMainHandItem().isEmpty()), "Le manuel n'a pas été consommé");

			// Les livres du mod se rangent dans une bibliothèque sculptée.
			server.runCommand("setblock 0 -60 2 minecraft:chiseled_bookshelf[facing=north]");
			boolean shelved = server.computeOnServer(s -> {
				ServerPlayer p = player(s);
				net.minecraft.core.BlockPos pos = new net.minecraft.core.BlockPos(0, -60, 2);
				p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(MkItems.THEORY_BOOKS.get(com.ajustor.mushoku.magic.Theory.FIRE)));
				p.gameMode.useItemOn(p, s.overworld(), p.getMainHandItem(), InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
						new net.minecraft.world.phys.Vec3(0.5, -59.25, 2), net.minecraft.core.Direction.NORTH, pos, false));
				return s.overworld().getBlockEntity(pos) instanceof net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity shelf
						&& !shelf.isEmpty();
			});
			check(shelved, "Le traité ne se range pas dans la bibliothèque");
			check(server.computeOnServer(s -> new ItemStack(MkItems.MAGIC_TEXTBOOK).is(net.minecraft.tags.ItemTags.BOOKSHELF_BOOKS)),
					"Le manuel ne se range pas dans la bibliothèque");
		}
	}
}
