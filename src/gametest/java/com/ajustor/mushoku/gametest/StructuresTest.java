package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.circle.MagicCircleBlock;
import com.ajustor.mushoku.registry.MkAdvancements;
import com.ajustor.mushoku.world.DemonStructures;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;

/**
 * Les lieux du continent démon, placés par commande sur un monde plat : chacun se bâtit, avec ses
 * blocs clés (le feu du village, le trône et le coffre du château, le cercle et le coffre des ruines).
 * Puis l'écran des progrès, pour voir l'arbre du mod.
 */
public class StructuresTest implements FabricClientGameTest {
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

			// Le village.
			server.runCommand("tp @a 0 -40 -16 0 35");
			context.waitTicks(40);
			server.runCommand("place feature mushoku:migurd_village 0 -60 0");
			context.waitTicks(20);
			check(server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(0, -60, 0)).is(Blocks.CAMPFIRE)),
					"Pas de feu au centre du village");
			context.takeScreenshot("place_migurd_village");

			// Le château.
			server.runCommand("tp @a 100 -30 -30 0 30");
			context.waitTicks(40);
			server.runCommand("place feature mushoku:demon_castle 100 -60 0");
			context.waitTicks(20);
			check(server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(100, -50, 0)).is(Blocks.CRYING_OBSIDIAN)),
					"Pas de donjon au château");
			check(server.computeOnServer(s -> s.overworld().getBlockEntity(new BlockPos(102, -60, -3)) instanceof ChestBlockEntity chest
					&& DemonStructures.CASTLE_LOOT.equals(chest.getLootTable())), "Pas de coffre au pied du trône");
			context.takeScreenshot("place_demon_castle");

			// Les ruines.
			server.runCommand("tp @a 200 -52 -9 0 40");
			context.waitTicks(40);
			server.runCommand("place feature mushoku:demon_ruin 200 -60 0");
			context.waitTicks(20);
			// Au centre : le cercle des anciens mages, ou (une fois sur quatre) un portail ancien vers un donjon.
			check(server.computeOnServer(s -> {
				var center = s.overworld().getBlockState(new BlockPos(200, -60, 0));
				return center.getBlock() instanceof MagicCircleBlock || center.is(com.ajustor.mushoku.registry.MkBlocks.DUNGEON_GATE);
			}), "Ni cercle ni portail au centre des ruines");
			context.takeScreenshot("place_demon_ruin");

			// Les nouveaux sorts de haut rang : Flash Over embrase la cible, Violent Storm et la perturbation partent.
			server.runCommand("tp @a 300.5 -60 0.5 0 12");
			server.runCommand("summon zombie 300.5 -60 8 {NoAI:1b,PersistenceRequired:1b}");
			context.waitTicks(30);
			server.runOnServer(s -> com.ajustor.mushoku.magic.Casting.release(s.getPlayerList().getPlayers().getFirst(),
					com.ajustor.mushoku.magic.Spells.FLASH_OVER, 1f));
			context.waitTicks(8);
			context.takeScreenshot("flash_over");
			context.waitTicks(30);
			check(server.computeOnServer(s -> s.overworld().getEntitiesOfClass(net.minecraft.world.entity.monster.zombie.Zombie.class,
					new net.minecraft.world.phys.AABB(290, -70, -10, 310, -40, 20), z -> z.getHealth() >= z.getMaxHealth()).isEmpty()),
					"Flash Over n'a pas touché le zombie");
			server.runOnServer(s -> com.ajustor.mushoku.magic.Casting.release(s.getPlayerList().getPlayers().getFirst(),
					com.ajustor.mushoku.magic.Spells.VIOLENT_STORM, 1f));
			context.waitTicks(40);
			context.takeScreenshot("violent_storm");
			server.runOnServer(s -> com.ajustor.mushoku.magic.Casting.release(s.getPlayerList().getPlayers().getFirst(),
					com.ajustor.mushoku.magic.Spells.DISTURB_MAGIC, 1f));
			context.waitTicks(10);

			// L'arbre des progrès.
			server.runOnServer(s -> MkAdvancements.award(s.getPlayerList().getPlayers().getFirst(), "choose_race"));
			context.waitTicks(10);
			context.setScreen(() -> new net.minecraft.client.gui.screens.advancements.AdvancementsScreen(
					net.minecraft.client.Minecraft.getInstance().player.connection.getAdvancements()));
			context.waitTicks(20);
			context.takeScreenshot("advancements");
			context.setScreen(() -> null);
		}
	}
}
