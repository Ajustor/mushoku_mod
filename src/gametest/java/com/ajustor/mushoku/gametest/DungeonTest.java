package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.dungeon.DungeonBuilder;
import com.ajustor.mushoku.dungeon.DungeonLayout;
import com.ajustor.mushoku.dungeon.DungeonRank;
import com.ajustor.mushoku.dungeon.Dungeons;
import com.ajustor.mushoku.registry.MkAttachments;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;

import java.nio.file.Files;

/**
 * Les donjons : le portail ouvre une instance bâtie, les cercles y mènent d'une salle à l'autre, mourir
 * rejette dehors sans rien perdre, le portail se recharge, vaincre le gardien ouvre la sortie, et l'instance
 * vide s'efface (du serveur comme du disque). Un donjon refermé avec un joueur dedans le rend à son portail.
 */
public class DungeonTest implements FabricClientGameTest {
	private static final BlockPos GATE = new BlockPos(0, -60, 4);

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static boolean inDungeon(MinecraftServer s) {
		return Dungeons.isDungeon(player(s).level());
	}

	private static boolean atGate(MinecraftServer s) {
		ServerPlayer p = player(s);
		return p.level().dimension() == Level.OVERWORLD && p.blockPosition().closerThan(GATE, 3)
				&& p.getAttached(MkAttachments.DUNGEON_RETURN) == null;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 -60 0.5 0 10");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);
			server.runCommand("setblock 0 -60 4 mushoku:dungeon_gate[rank=3]");
			// Les portails des quatre rangs, côte à côte.
			for (int r = 0; r < 4; r++) {
				server.runCommand("setblock " + (r * 2 - 3) + " -60 8 mushoku:dungeon_gate[rank=" + r + "]");
			}
			server.runOnServer(s -> player(s).getInventory().add(new ItemStack(Items.DIAMOND, 3)));
			context.waitTicks(10);
			context.takeScreenshot("dungeon_gates");

			// Le portail ouvre une instance, bâtie.
			server.runOnServer(s -> Dungeons.use(player(s), GATE));
			context.waitTicks(40);
			check(server.computeOnServer(DungeonTest::inDungeon), "Le portail n'a pas mené au donjon");
			check(server.computeOnServer(s -> Dungeons.open() == 1), "Pas d'instance ouverte");
			ResourceKey<Level> first = server.computeOnServer(s -> player(s).level().dimension());
			check(server.computeOnServer(s -> !player(s).level().getBlockState(DungeonBuilder.origin(0)).isAir()), "La salle d'entrée n'est pas bâtie");
			check(server.computeOnServer(s -> player(s).level().getBlockState(DungeonBuilder.exitGate(0)).is(
					com.ajustor.mushoku.registry.MkBlocks.DUNGEON_GATE)), "Pas de portail de sortie à l'entrée");
			context.takeScreenshot("dungeon_entrance");

			// Un cercle de l'entrée mène à une autre salle.
			server.runOnServer(s -> {
				DungeonLayout layout = Dungeons.instance(player(s).level()).layout();
				DungeonLayout.Link link = layout.links().stream().filter(l -> l.a() == 0).findFirst().orElseThrow();
				BlockPos circle = DungeonBuilder.circle(layout, 0, link.slotA());
				player(s).teleportTo(circle.getX() + 0.5, circle.getY(), circle.getZ() + 0.5);
			});
			context.waitTicks(70);
			check(server.computeOnServer(s -> inDungeon(s) && Math.abs(player(s).getX()) > DungeonBuilder.SPACING / 2.0),
					"Le cercle n'a pas mené à une autre salle");
			context.takeScreenshot("dungeon_room");

			// Le rang du portail fait le donjon ; un cercle piégé ramène à l'entrée, sans retour.
			check(server.computeOnServer(s -> Dungeons.instance(player(s).level()).layout().rank() == DungeonRank.SAINT
					&& Dungeons.instance(player(s).level()).layout().rooms().size() == DungeonRank.SAINT.rooms()), "Le rang n'a pas fait le donjon");
			boolean trapped = server.computeOnServer(s -> {
				DungeonLayout layout = Dungeons.instance(player(s).level()).layout();
				if (layout.traps().isEmpty()) {
					return false;
				}
				DungeonLayout.Trap trap = layout.traps().getFirst();
				BlockPos circle = DungeonBuilder.circle(layout, trap.room(), trap.slot());
				player(s).teleportTo(circle.getX() + 0.5, circle.getY(), circle.getZ() + 0.5);
				return true;
			});
			if (trapped) {
				context.waitTicks(70);
				check(server.computeOnServer(s -> inDungeon(s) && player(s).blockPosition().closerThan(DungeonBuilder.landing(), 2)),
						"Le cercle piégé n'a pas ramené à l'entrée");
				context.takeScreenshot("dungeon_trap");
			}

			// Mourir : rejeté dehors, au portail, sans rien perdre ; l'instance vide s'efface.
			server.runOnServer(s -> player(s).hurtServer(player(s).level(), player(s).damageSources().generic(), 1000));
			context.waitTicks(20);
			check(server.computeOnServer(DungeonTest::atGate), "Le vaincu n'est pas revenu au portail");
			check(server.computeOnServer(s -> player(s).isAlive() && player(s).getInventory().countItem(Items.DIAMOND) == 3),
					"Le vaincu a perdu ses affaires");
			check(server.computeOnServer(s -> Dungeons.open() == 0 && s.getLevel(first) == null), "L'instance vide est restée");
			check(server.computeOnServer(s -> !Files.exists(s.getWorldPath(LevelResource.ROOT).resolve("dimensions")
					.resolve(first.identifier().getNamespace()).resolve(first.identifier().getPath()))), "Le dossier de l'instance est resté");

			// Le portail se recharge.
			server.runOnServer(s -> Dungeons.use(player(s), GATE));
			context.waitTicks(10);
			check(server.computeOnServer(s -> !inDungeon(s)), "Le portail s'est rouvert sans se recharger");

			// Vaincre le gardien : la sortie et le trésor apparaissent ; sortir referme l'instance.
			server.runCommand("gamemode creative @a");
			server.runCommand("difficulty normal");
			server.runOnServer(s -> Dungeons.use(player(s), GATE));
			context.waitTicks(20);
			check(server.computeOnServer(DungeonTest::inDungeon), "Le second donjon ne s'est pas ouvert");
			// Un tour des salles, depuis un coin, pour voir leurs décors.
			String dim = server.computeOnServer(s -> player(s).level().dimension().identifier().toString());
			DungeonLayout tour = server.computeOnServer(s -> Dungeons.instance(player(s).level()).layout());
			context.getInput().pressKey(options -> options.keyToggleGui);
			for (DungeonLayout.Room room : tour.rooms()) {
				BlockPos o = DungeonBuilder.origin(room.index());
				int corner = DungeonBuilder.half(room.kind()) - 3;
				server.runCommand("execute in " + dim + " run tp @a " + (o.getX() + corner) + " " + (o.getY() + 3) + " " + (o.getZ() + corner)
						+ " 135 15");
				context.waitTicks(15);
				context.takeScreenshot("dungeon_" + room.index() + "_" + room.kind().name().toLowerCase());
			}
			context.getInput().pressKey(options -> options.keyToggleGui);
			int guardianRoom = server.computeOnServer(s -> Dungeons.instance(player(s).level()).layout().guardian().index());
			BlockPos exit = DungeonBuilder.exitGate(guardianRoom);
			server.runOnServer(s -> player(s).teleportTo(exit.getX() + 0.5, exit.getY(), exit.getZ() + 5.5));
			context.waitTicks(20);
			check(server.computeOnServer(s -> !Dungeons.instance(player(s).level()).cleared()), "Le gardien n'est pas là");
			context.takeScreenshot("dungeon_guardian");
			server.runOnServer(s -> {
				var instance = Dungeons.instance(player(s).level());
				instance.level().getEntity(instance.guardian()).kill(instance.level());
			});
			context.waitTicks(40);
			check(server.computeOnServer(s -> Dungeons.instance(player(s).level()).cleared()), "Le gardien abattu n'a rien ouvert");
			check(server.computeOnServer(s -> player(s).level().getBlockState(exit).is(com.ajustor.mushoku.registry.MkBlocks.DUNGEON_GATE)
					&& player(s).level().getBlockState(exit.offset(0, 0, 3)).is(Blocks.CHEST)), "Pas de sortie ni de trésor");
			context.takeScreenshot("dungeon_cleared");
			server.runOnServer(s -> Dungeons.use(player(s), exit));
			context.waitTicks(20);
			check(server.computeOnServer(s -> atGate(s) && Dungeons.open() == 0), "La sortie n'a pas ramené au portail");

			// Un donjon refermé avec un joueur dedans le rend à son portail.
			server.runOnServer(s -> Dungeons.use(player(s), GATE));
			context.waitTicks(20);
			check(server.computeOnServer(DungeonTest::inDungeon), "Le troisième donjon ne s'est pas ouvert");
			server.runOnServer(s -> Dungeons.close(Dungeons.instanceOf(GlobalPos.of(Level.OVERWORLD, GATE))));
			context.waitTicks(20);
			check(server.computeOnServer(s -> atGate(s) && Dungeons.open() == 0), "Le joueur est resté dans un donjon refermé");

			// En paisible, le gardien s'en va : la sortie s'ouvre d'elle-même.
			server.runCommand("difficulty peaceful");
			server.runOnServer(s -> Dungeons.use(player(s), GATE));
			context.waitTicks(20);
			server.runOnServer(s -> {
				BlockPos room = DungeonBuilder.exitGate(Dungeons.instance(player(s).level()).layout().guardian().index());
				player(s).teleportTo(room.getX() + 0.5, room.getY(), room.getZ() + 5.5);
			});
			context.waitTicks(60);
			String state = server.computeOnServer(s -> {
				var instance = Dungeons.instance(player(s).level());
				var hydra = instance.level().getEntity(instance.guardian());
				return "cleared=" + instance.cleared() + " difficulty=" + instance.level().getDifficulty() + " hydra=" + hydra
						+ " player=" + player(s).blockPosition();
			});
			check(state.startsWith("cleared=true"), "En paisible, le donjon ne s'ouvre pas : " + state);
		}
	}
}
