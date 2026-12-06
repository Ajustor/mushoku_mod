package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.circle.CircleType;
import com.ajustor.mushoku.circle.MagicCircleBlockEntity;
import com.ajustor.mushoku.circle.MagicCircles;
import com.ajustor.mushoku.client.fx.CircleRenderer;
import com.ajustor.mushoku.magic.Casting;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;

/**
 * Les cercles magiques : le client les suit et les dessine ; l'amplification renforce un sort lancé au
 * centre et pas à côté ; un sort lancé dans un cercle de scellement y reste puis part quand on le touche ;
 * deux cercles reliés à la craie font passer de l'un à l'autre ; un cercle effacé disparaît du client.
 */
public class CircleTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static MagicCircleBlockEntity circle(MinecraftServer s, BlockPos pos) {
		return (MagicCircleBlockEntity) s.overworld().getBlockEntity(pos);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode creative @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			BlockPos amp = new BlockPos(0, -60, 4), seal = new BlockPos(6, -60, 4), tpA = new BlockPos(-6, -60, 4),
					tpB = new BlockPos(-20, -60, 20);
			server.runCommand("setblock 0 -60 4 mushoku:amplification_circle");
			server.runCommand("setblock 6 -60 4 mushoku:seal_circle");
			server.runCommand("setblock -6 -60 4 mushoku:teleport_circle");
			server.runCommand("setblock -20 -60 20 mushoku:teleport_circle");
			server.runCommand("setblock 4 -61 0 minecraft:sand");
			server.runCommand("fill -2 -61 2 8 -61 6 minecraft:sand");
			server.runCommand("tp @a 1.5 -57 -2 -20 40");
			context.waitTicks(30);
			check(context.computeOnClient(mc -> CircleRenderer.tracked()) == 4, "Le client ne suit pas les quatre cercles");

			// L'amplification : plus fort au centre, inchangé à trois blocs.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicState.set(p, MagicState.get(p).learn(Spells.FIREBALL.id()));
				p.teleportTo(0.5, -60, 4.5);
				float inside = Casting.powerMultiplier(p, MagicState.get(p), Spells.FIREBALL);
				float cost = Casting.cost(p, MagicState.get(p), Spells.FIREBALL, false);
				p.teleportTo(3.8, -60, 4.5);
				float outside = Casting.powerMultiplier(p, MagicState.get(p), Spells.FIREBALL);
				float costOut = Casting.cost(p, MagicState.get(p), Spells.FIREBALL, false);
				check(Math.abs(inside / outside - MagicCircles.AMPLIFY_POWER) < 1e-3, "Amplification : " + inside + " / " + outside);
				check(cost < costOut, "Le cercle n'allège pas le coût");
			});

			// Le scellement : le sort reste dans le cercle, puis part quand on le touche.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.teleportTo(6.5, -60, 4.5);
				p.setXRot(0);
				check(MagicCircles.trySeal(p, Spells.FIREBALL, 1.2f), "Le sort n'a pas été scellé");
				check(circle(s, seal).sealed(), "Le cercle n'est pas plein");
				check(!MagicCircles.trySeal(p, Spells.FIREBALL, 1.2f), "Un cercle plein a scellé un second sort");
			});
			server.runCommand("tp @a 6.5 -57 0 0 50");
			context.waitTicks(10);
			context.takeScreenshot("circles");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				MagicCircles.touch(p, circle(s, seal));
				check(!circle(s, seal).sealed(), "Le sort n'est pas parti");
			});

			// La téléportation : la craie relie les deux cercles, puis on passe de l'un à l'autre.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				ItemStack chalk = new ItemStack(MkItems.MAGIC_CHALK, 2);
				p.setItemInHand(InteractionHand.MAIN_HAND, chalk);
				for (BlockPos pos : new BlockPos[] {tpA, tpB}) {
					s.overworld().getBlockState(pos).useItemOn(chalk, s.overworld(), p, InteractionHand.MAIN_HAND,
							new BlockHitResult(Vec3.atCenterOf(pos), net.minecraft.core.Direction.UP, pos, false));
				}
				check(circle(s, tpA).link().isPresent() && circle(s, tpB).link().isPresent(), "Les cercles ne sont pas reliés");
				p.teleportTo(-5.5, -60, 4.5);
			});
			server.waitFor(s -> player(s).blockPosition().distManhattan(tpB) <= 2, MagicCircles.TELEPORT_TICKS + 40);
			context.waitTicks(MagicCircles.TELEPORT_TICKS + 20);
			check(server.computeOnServer(s -> player(s).blockPosition().distManhattan(tpB) <= 2), "Le cercle a renvoyé le joueur");

			// Effacer un cercle défait le lien de son jumeau, et le client cesse de le dessiner.
			server.runCommand("setblock -20 -60 20 minecraft:air destroy");
			context.waitTicks(10);
			check(!server.computeOnServer(s -> circle(s, tpA).link().isPresent()), "Le jumeau garde un lien vers un cercle effacé");
			check(context.computeOnClient(mc -> CircleRenderer.tracked()) == 3, "Le client suit encore le cercle effacé");
		}
	}
}
