package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.guild.GuildHalls;
import com.ajustor.mushoku.registry.MkBlocks;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.levelgen.structure.pools.StructurePoolElement;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Le hall de la guilde : il est parmi les maisons des cinq villages ; chacun de ses cinq styles se bâtit, avec le
 * tableau des quêtes, la réceptionniste (qui reste derrière son comptoir) et deux aventuriers ; la version isolée se
 * place ; et un village de plaine finit par en bâtir un.
 */
public class GuildHallTest implements FabricClientGameTest {
	/** Un tableau trouvé dans le village. */
	private static volatile BlockPos FOUND;

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static List<CharacterEntity> staff(MinecraftServer s, AABB box, NovelCharacter c) {
		return s.overworld().getEntitiesOfClass(CharacterEntity.class, box, e -> e.character() == c);
	}

	private static boolean hasBoard(MinecraftServer s, BlockPos from, BlockPos to) {
		for (BlockPos p : BlockPos.betweenClosed(from, to)) {
			if (s.overworld().getBlockState(p).is(MkBlocks.GUILD_BOARD)) {
				return true;
			}
		}
		return false;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("gamemode creative @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);

			// Parmi les maisons des cinq villages.
			String missing = server.computeOnServer(s -> {
				var pools = s.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
				for (String v : GuildHalls.VILLAGES) {
					StructureTemplatePool pool = pools.getValue(Identifier.withDefaultNamespace("village/" + v + "/houses"));
					if (pool == null || !GuildHalls.contains(pool, v)) {
						return v;
					}
				}
				return null;
			});
			check(missing == null, "Pas de hall de guilde parmi les maisons du village " + missing);

			// Chaque style se bâtit, avec son tableau et son personnel.
			int x = 0;
			for (String v : GuildHalls.VILLAGES) {
				int bx = x;
				server.runCommand("tp @a " + (bx - 6) + " -55 5.5 -90 15");
				context.waitTicks(30);
				server.runCommand("place template mushoku:guild_hall/" + v + " " + bx + " -61 0");
				context.waitTicks(10);
				check(server.computeOnServer(s -> s.overworld().getBlockState(new BlockPos(bx + 7, -60, 2)).is(MkBlocks.GUILD_BOARD)),
						"Pas de tableau dans le hall " + v);
				AABB hall = new AABB(bx, -61, 0, bx + 13, -50, 11);
				check(server.computeOnServer(s -> staff(s, hall, NovelCharacter.GUILD_RECEPTIONIST).size()) == 1,
						"Pas de réceptionniste dans le hall " + v);
				check(server.computeOnServer(s -> staff(s, hall, NovelCharacter.ADVENTURER_SWORDSMAN).size()
						+ staff(s, hall, NovelCharacter.ADVENTURER_MAGE).size()) == 2, "Pas d'aventuriers dans le hall " + v);
				context.takeScreenshot("guild_hall_" + v);
				x += 40;
			}
			// La réceptionniste reste derrière son comptoir, armée et persistante (on revient au premier hall).
			server.runCommand("tp @a 2.5 -60 5.5 -90 5");
			context.waitTicks(200);
			AABB first = new AABB(0, -62, 0, 13, -50, 11);
			check(server.computeOnServer(s -> staff(s, new AABB(9, -62, 2, 12, -55, 9), NovelCharacter.GUILD_RECEPTIONIST).size()) == 1,
					"La réceptionniste a quitté son comptoir");
			check(server.computeOnServer(s -> staff(s, first, NovelCharacter.ADVENTURER_SWORDSMAN).size()
					+ staff(s, first, NovelCharacter.ADVENTURER_MAGE).size()) == 2, "Les aventuriers ont quitté le hall");
			check(server.computeOnServer(s -> staff(s, first, NovelCharacter.ADVENTURER_SWORDSMAN)
					.getFirst().getMainHandItem().is(net.minecraft.world.item.Items.IRON_SWORD)), "L'épéiste n'a pas son épée");
			check(server.computeOnServer(s -> staff(s, first, NovelCharacter.GUILD_RECEPTIONIST)
					.getFirst().isPersistenceRequired()), "La réceptionniste peut disparaître");
			context.takeScreenshot("guild_hall_inside");

			// La version isolée.
			server.runCommand("tp @a 600 -50 -20 0 30");
			context.waitTicks(40);
			server.runCommand("place structure mushoku:guild_hall_plains 600 -60 0");
			context.waitTicks(20);
			check(server.computeOnServer(s -> hasBoard(s, new BlockPos(580, -62, -20), new BlockPos(620, -50, 20))),
					"Le hall isolé ne s'est pas bâti");

			// Un village de plaine finit par bâtir un hall (le poids est forcé, pour ne pas dépendre du hasard).
			server.runOnServer(s -> {
				StructureTemplatePool pool = s.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL)
						.getValue(Identifier.withDefaultNamespace("village/plains/houses"));
				StructurePoolElement hall = ((com.ajustor.mushoku.mixin.StructureTemplatePoolAccessor) pool).mushoku$templates().stream()
						.filter(e -> e.toString().contains(GuildHalls.template("plains"))).findFirst().orElseThrow();
				for (int i = 0; i < 400; i++) {
					((com.ajustor.mushoku.mixin.StructureTemplatePoolAccessor) pool).mushoku$templates().add(hall);
				}
			});
			server.runCommand("tp @a 1200 -20 0 0 60");
			context.waitTicks(60);
			server.runCommand("place structure minecraft:village_plains 1200 -60 0");
			context.waitTicks(40);
			int halls = server.computeOnServer(s -> {
				int n = 0;
				for (BlockPos p : BlockPos.betweenClosed(new BlockPos(1080, -61, -120), new BlockPos(1320, -58, 120))) {
					if (s.overworld().getBlockState(p).is(MkBlocks.GUILD_BOARD)) {
						n++;
						FOUND = p.immutable();
					}
				}
				System.out.println("VILLAGE halls=" + n);
				return n;
			});
			check(halls > 0, "Le village n'a bâti aucun hall de guilde");
			BlockPos b = FOUND;
			server.runCommand("tp @a " + (b.getX() + 14) + " " + (b.getY() + 9) + " " + (b.getZ() + 14) + " facing " + b.getX() + " "
					+ b.getY() + " " + b.getZ());
			context.waitTicks(60);
			context.takeScreenshot("guild_hall_village");
		}
	}
}
