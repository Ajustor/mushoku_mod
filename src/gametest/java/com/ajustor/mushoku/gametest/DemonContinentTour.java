package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.world.DemonContinent;
import com.mojang.datafixers.util.Pair;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Embarque pour le continent démon et prend une vue de chacun de ses biomes, puis des peuples qui y vivent.
 */
public class DemonContinentTour implements FabricClientGameTest {
	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode creative @a");
			context.waitTicks(20);
			context.setScreen(() -> null);
			boolean sailed = server.computeOnServer(s -> DemonContinent.sail(s.getPlayerList().getPlayers().getFirst()));
			if (!sailed) {
				throw new AssertionError("La traversée a échoué");
			}
			world.getConnection().waitForChunksRender();
			context.waitTicks(40);
			context.takeScreenshot("demon_arrival");

			// Les peuples du continent, au royaume démoniaque.
			server.runCommand("difficulty normal");
			server.runCommand("execute as @p at @s run tp @s ~ ~ ~ 0 15");
			String[] demons = {"migurd", "demon_warrior", "demon_brute"};
			for (int i = 0; i < demons.length; i++) {
				server.runCommand("execute at @p run summon mushoku:" + demons[i] + " ^" + (i * 1.6 - 1.6) + " ^ ^4 {NoAI:1b,Rotation:[180f,0f]}");
			}
			context.waitTicks(30);
			context.takeScreenshot("demon_peoples");


			for (ResourceKey<Biome> biome : new ResourceKey[]{DemonContinent.KINGDOM, DemonContinent.FOREST,
					DemonContinent.WASTES, DemonContinent.HIGHLANDS}) {
				BlockPos pos = server.computeOnServer(s -> {
					ServerLevel level = s.getLevel(DemonContinent.LEVEL);
					Pair<BlockPos, Holder<Biome>> found = level.findClosestBiome3d(b -> b.is(biome),
							s.getPlayerList().getPlayers().getFirst().blockPosition().atY(80), 6400, 32, 64);
					if (found == null) {
						return null;
					}
					level.getChunk(found.getFirst().getX() >> 4, found.getFirst().getZ() >> 4);
					return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING, found.getFirst());
				});
				if (pos == null) {
					throw new AssertionError("Biome introuvable : " + biome.identifier());
				}
				server.runCommand("execute in mushoku:demon_continent run tp @a " + pos.getX() + " " + (pos.getY() + 25) + " "
						+ pos.getZ() + " 30 15");
				world.getConnection().waitForChunksRender();
				context.waitTicks(30);
				context.takeScreenshot("biome_" + biome.identifier().getPath());
			}

		}
	}
}
