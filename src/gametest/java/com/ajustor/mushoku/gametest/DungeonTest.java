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
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.ajustor.mushoku.dungeon.portal.DungeonPortalEntity;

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

	/** Le passage levé devant la pierre, s'il y en a un. */
	private static DungeonPortalEntity portal(MinecraftServer s) {
		return s.overworld().getEntitiesOfClass(DungeonPortalEntity.class, new AABB(GATE).inflate(4)).stream().findFirst().orElse(null);
	}

	/** Touche la pierre, attend que le passage s'ouvre, et le franchit en marchant. */
	private static void enter(ClientGameTestContext context, TestSingleplayerContext world, boolean shots) {
		var server = world.getServer();
		server.runOnServer(s -> Dungeons.use(player(s), GATE));
		context.waitTicks(25);
		check(server.computeOnServer(s -> portal(s) != null && portal(s).state() == DungeonPortalEntity.CHARGING),
				"La pierre n'a pas levé de passage");
		if (shots) {
			context.takeScreenshot("portal_charging");
		}
		context.waitTicks(DungeonPortalEntity.CHARGE_TICKS - 25 + 3);
		if (shots) {
			context.takeScreenshot("portal_opening");
		}
		context.waitTicks(20);
		check(server.computeOnServer(s -> portal(s).state() == DungeonPortalEntity.OPEN), "Le passage ne s'est pas ouvert");
		if (shots) {
			// De face, à quelques pas, puis de biais : on voit le donjon au travers.
			server.runOnServer(s -> {
				DungeonPortalEntity p = portal(s);
				Vec3 at = p.position().subtract(Vec3.atLowerCornerOf(p.facing().getUnitVec3i()).scale(4.5));
				player(s).teleportTo(s.overworld(), at.x, at.y, at.z, java.util.Set.of(), p.facing().toYRot(), 5, false);
			});
			context.waitTicks(10);
			context.takeScreenshot("portal_view");
			server.runOnServer(s -> {
				DungeonPortalEntity p = portal(s);
				Vec3 f = Vec3.atLowerCornerOf(p.facing().getUnitVec3i());
				Vec3 l = Vec3.atLowerCornerOf(p.facing().getCounterClockWise().getUnitVec3i());
				Vec3 at = p.position().subtract(f.scale(3)).add(l.scale(2.5));
				player(s).teleportTo(s.overworld(), at.x, at.y, at.z, java.util.Set.of(), p.facing().toYRot() + 35, 0, false);
			});
			context.waitTicks(10);
			context.takeScreenshot("portal_view_side");
		}
		// Le client a déjà l'autre côté, tel qu'il est au serveur.
		if (shots) {
			ResourceKey<Level> there = server.computeOnServer(s -> Dungeons.instanceOf(GlobalPos.of(Level.OVERWORLD, GATE)).level().dimension());
			String serverBlock = server.computeOnServer(s -> s.getLevel(there).getBlockState(DungeonBuilder.origin(0)).toString());
			String clientBlock = context.computeOnClient(mc -> {
				var remote = com.ajustor.mushoku.client.portal.RemoteLevels.get(there);
				return remote == null ? "absent" : remote.getBlockState(DungeonBuilder.origin(0)).toString();
			});
			check(serverBlock.equals(clientBlock), "Le client n'a pas l'autre côté : " + clientBlock + " au lieu de " + serverBlock);
		}
		// On marche au travers.
		server.runOnServer(s -> {
			DungeonPortalEntity p = portal(s);
			Vec3 at = p.position().subtract(Vec3.atLowerCornerOf(p.facing().getUnitVec3i()).scale(1.2));
			player(s).teleportTo(s.overworld(), at.x, at.y, at.z, java.util.Set.of(), p.facing().toYRot(), 0, false);
		});
		context.waitTicks(3);
		server.runOnServer(s -> {
			DungeonPortalEntity p = portal(s);
			Vec3 at = p.position().add(Vec3.atLowerCornerOf(p.facing().getUnitVec3i()).scale(0.3));
			player(s).teleportTo(at.x, at.y, at.z);
		});
		// Pas d'écran de chargement : la lueur du passage en tient lieu, le temps que l'autre côté arrive.
		for (int k = 0; k < 10; k++) {
			context.waitTick();
			check(!context.computeOnClient(mc -> mc.gui.screen() instanceof net.minecraft.client.gui.screens.LevelLoadingScreen),
					"Un écran de chargement est apparu en franchissant le passage");
			if (shots && k < 4) {
				context.takeScreenshot("portal_crossing_" + k);
			}
			if (k == 2) {
				check(context.computeOnClient(mc -> mc.getConnection().hasClientLoaded() && mc.gui.screen() == null),
						"Le joueur attend encore l'autre côté");
			}
		}
		if (shots) {
			// Retourné, dans la salle d'entrée : le passage du retour montre le dehors.
			server.runOnServer(s -> {
				Vec3 a = DungeonBuilder.portalAnchor();
				Vec3 f = Vec3.atLowerCornerOf(DungeonBuilder.PORTAL_FACING.getUnitVec3i());
				Vec3 at = a.add(f.scale(4.5));
				player(s).teleportTo(player(s).level(), at.x, at.y, at.z, java.util.Set.of(), DungeonBuilder.PORTAL_FACING.getOpposite().toYRot(), 5, false);
			});
			context.waitTicks(15);
			context.takeScreenshot("portal_return_view");
		}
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
			enter(context, world, true);
			check(server.computeOnServer(DungeonTest::inDungeon), "Le portail n'a pas mené au donjon");
			check(server.computeOnServer(s -> Dungeons.open() == 1), "Pas d'instance ouverte");
			ResourceKey<Level> first = server.computeOnServer(s -> player(s).level().dimension());
			check(server.computeOnServer(s -> !player(s).level().getBlockState(DungeonBuilder.origin(0)).isAir()), "La salle d'entrée n'est pas bâtie");
			check(server.computeOnServer(s -> player(s).level().getBlockState(DungeonBuilder.exitGate(0)).is(
					com.ajustor.mushoku.registry.MkBlocks.DUNGEON_GATE)), "Pas de portail de sortie à l'entrée");
			context.takeScreenshot("dungeon_entrance");

			// Les murs du donjon sont inaltérables : un cratère de terre n'y creuse rien.
			String floor = server.computeOnServer(s -> player(s).level().getBlockState(DungeonBuilder.origin(0).east(3)).toString());
			server.runOnServer(s -> com.ajustor.mushoku.world.Terrain.crater(player(s).level(),
					net.minecraft.world.phys.Vec3.atCenterOf(DungeonBuilder.origin(0).east(3)), 3, com.ajustor.mushoku.magic.Element.EARTH, player(s)));
			context.waitTicks(30);
			check(server.computeOnServer(s -> player(s).level().getBlockState(DungeonBuilder.origin(0).east(3)).toString()).equals(floor),
					"Un sort a abîmé le donjon");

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
			check(server.computeOnServer(s -> portal(s) == null), "Le portail s'est rouvert sans se recharger");

			// Vaincre le gardien : la sortie et le trésor apparaissent ; sortir referme l'instance.
			server.runCommand("gamemode creative @a");
			server.runCommand("difficulty normal");
			enter(context, world, false);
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
			String guardianState = server.computeOnServer(s -> {
				var instance = Dungeons.instance(player(s).level());
				return "cleared=" + instance.cleared() + " uuid=" + instance.guardian() + " difficulty=" + instance.level().getDifficulty();
			});
			check(guardianState.startsWith("cleared=false"), "Le gardien n'est pas là : " + guardianState);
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
			// La pierre ne ramène pas : on ressort par le passage levé devant elle.
			server.runOnServer(s -> Dungeons.use(player(s), exit));
			context.waitTicks(5);
			check(server.computeOnServer(DungeonTest::inDungeon), "La pierre du donjon a ramené dehors");
			context.waitTicks(DungeonPortalEntity.CHARGE_TICKS + 20);
			server.runOnServer(s -> {
				DungeonPortalEntity p = player(s).level().getEntitiesOfClass(DungeonPortalEntity.class, new AABB(exit).inflate(4)).getFirst();
				Vec3 f = Vec3.atLowerCornerOf(p.facing().getUnitVec3i());
				Vec3 at = p.position().subtract(f.scale(4.5));
				player(s).teleportTo(player(s).level(), at.x, at.y, at.z, java.util.Set.of(), p.facing().toYRot(), 5, false);
			});
			context.waitTicks(10);
			context.takeScreenshot("portal_exit_view");
			server.runOnServer(s -> {
				DungeonPortalEntity p = player(s).level().getEntitiesOfClass(DungeonPortalEntity.class, new AABB(exit).inflate(4)).getFirst();
				Vec3 at = p.position().subtract(Vec3.atLowerCornerOf(p.facing().getUnitVec3i()).scale(1.2));
				player(s).teleportTo(at.x, at.y, at.z);
			});
			context.waitTicks(3);
			server.runOnServer(s -> {
				DungeonPortalEntity p = player(s).level().getEntitiesOfClass(DungeonPortalEntity.class, new AABB(exit).inflate(4)).getFirst();
				Vec3 at = p.position().add(Vec3.atLowerCornerOf(p.facing().getUnitVec3i()).scale(0.3));
				player(s).teleportTo(at.x, at.y, at.z);
			});
			context.waitTicks(20);
			check(server.computeOnServer(s -> atGate(s) && Dungeons.open() == 0), "La sortie n'a pas ramené au portail");

			// Un donjon refermé avec un joueur dedans le rend à son portail.
			enter(context, world, false);
			check(server.computeOnServer(DungeonTest::inDungeon), "Le troisième donjon ne s'est pas ouvert");
			server.runOnServer(s -> Dungeons.close(Dungeons.instanceOf(GlobalPos.of(Level.OVERWORLD, GATE))));
			context.waitTicks(20);
			check(server.computeOnServer(s -> atGate(s) && Dungeons.open() == 0), "Le joueur est resté dans un donjon refermé");

			// En paisible, le gardien s'en va : la sortie s'ouvre d'elle-même.
			server.runCommand("difficulty peaceful");
			enter(context, world, false);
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
