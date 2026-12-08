package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.monster.BeastEntity;
import com.ajustor.mushoku.registry.MkBeasts;
import com.ajustor.mushoku.registry.MkBlocks;
import com.ajustor.mushoku.world.GoblinCamp;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Les créatures de fantasy et le camp gobelin : la galerie des six créatures ; le camp posé (sa bande, son totem,
 * son coffre) et inscrit dans la génération des plaines ; le totem qui appelle des renforts sans dépasser la
 * limite ; l'archer qui tire sans blesser les siens ; le chaman qui enflamme sa cible sans mettre le feu au
 * camp ; le tréant que le feu blesse deux fois plus ; et les apparitions dans les forêts et les plaines.
 */
public class FantasyMobsTest implements FabricClientGameTest {
	private static final BlockPos CAMP = new BlockPos(200, -60, 0);

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static BeastEntity spawn(MinecraftServer s, Beast b, double x, double z, boolean ai) {
		BeastEntity e = MkBeasts.type(b).create(s.overworld(), EntitySpawnReason.COMMAND);
		e.setNoAi(!ai);
		e.setPersistenceRequired();
		e.snapTo(x, -60, z, 180, 0);
		e.setYBodyRot(180);
		e.setYHeadRot(180);
		s.overworld().addFreshEntity(e);
		return e;
	}

	private static List<BeastEntity> goblins(MinecraftServer s, BlockPos around, int r) {
		return s.overworld().getEntitiesOfClass(BeastEntity.class, new AABB(around).inflate(r, 20, r), e -> e.isAlive() && e.beast().goblin());
	}

	private static int fires(ServerLevel level, BlockPos around, int r) {
		int n = 0;
		for (BlockPos p : BlockPos.betweenClosed(around.offset(-r, -2, -r), around.offset(r, 6, r))) {
			if (level.getBlockState(p).is(Blocks.FIRE)) {
				n++;
			}
		}
		return n;
	}

	private static boolean spawnsIn(MinecraftServer s, net.minecraft.resources.ResourceKey<Biome> biome, EntityType<?> type) {
		Biome b = s.registryAccess().lookupOrThrow(Registries.BIOME).getValueOrThrow(biome);
		return b.getAttributes().applyModifier(net.minecraft.world.attribute.EnvironmentAttributes.NATURAL_MOB_SPAWNS,
				net.minecraft.world.level.biome.MobSpawnSettings.EMPTY).getMobsInCategory(MobCategory.MONSTER).unwrap().stream().anyMatch(w -> w.value().type() == type);
	}

	private static void waitUntil(ClientGameTestContext context, TestServerContext server, java.util.function.Predicate<MinecraftServer> ok,
			int ticks, String message) {
		for (int i = 0; i < ticks; i += 2) {
			if (server.computeOnServer(ok::test)) {
				return;
			}
			context.waitTicks(2);
		}
		throw new AssertionError(message);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty normal");
			server.runCommand("gamemode creative @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);

			// La galerie.
			server.runOnServer(s -> {
				spawn(s, Beast.GOBLIN, -7, 0, false);
				spawn(s, Beast.GOBLIN_ARCHER, -5.5, 0, false);
				spawn(s, Beast.GOBLIN_SHAMAN, -4, 0, false);
				spawn(s, Beast.HOBGOBLIN, -1.5, 0, false);
				spawn(s, Beast.OGRE, 2.5, 0, false);
				spawn(s, Beast.TREANT, 7, 0, false);
			});
			server.runCommand("tp @a 0 -58 -11 0 12");
			context.waitTicks(40);
			context.takeScreenshot("fantasy_lineup");
			server.runCommand("tp @a -4 -59 -4 0 20");
			context.waitTicks(20);
			context.takeScreenshot("fantasy_goblins");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(5);

			// Le tréant : le feu le blesse deux fois plus.
			server.runOnServer(s -> {
				BeastEntity t = spawn(s, Beast.TREANT, 40, 0, false);
				t.hurtServer(s.overworld(), s.overworld().damageSources().onFire(), 5);
				check(t.getMaxHealth() - t.getHealth() == 10, "Le feu devrait blesser le tréant deux fois plus : " + t.getHealth());
				t.discard();
			});

			// Les apparitions et le camp sont inscrits dans la génération du monde.
			server.runOnServer(s -> {
				check(spawnsIn(s, Biomes.FOREST, MkBeasts.type(Beast.TREANT)), "Pas de tréant dans les forêts");
				check(spawnsIn(s, Biomes.PLAINS, MkBeasts.type(Beast.OGRE)), "Pas d'ogre dans les plaines");
				check(!spawnsIn(s, Biomes.PLAINS, MkBeasts.type(Beast.GOBLIN)), "Les gobelins ne devraient venir que des camps");
				Biome plains = s.registryAccess().lookupOrThrow(Registries.BIOME).getValueOrThrow(Biomes.PLAINS);
				boolean camp = plains.getGenerationSettings().features().stream().flatMap(h -> h.stream())
						.anyMatch(f -> f.unwrapKey().map(k -> k.equals(GoblinCamp.PLACED)).orElse(false));
				check(camp, "Le camp gobelin n'est pas dans la génération des plaines");
			});

			// Le camp, posé à l'écart.
			server.runCommand("tp @a 200 -40 -20");
			context.waitTicks(20);
			server.runCommand("place feature mushoku:goblin_camp " + CAMP.getX() + " " + CAMP.getY() + " " + CAMP.getZ());
			context.waitTicks(20);
			int band = server.computeOnServer(s -> goblins(s, CAMP, 16).size());
			check(band >= 6, "La bande du camp est trop petite : " + band);
			check(server.computeOnServer(s -> goblins(s, CAMP, 16).stream().anyMatch(g -> g.beast() == Beast.HOBGOBLIN)), "Pas de chef");
			BlockPos totem = server.computeOnServer(s -> {
				for (BlockPos p : BlockPos.betweenClosed(CAMP.offset(-4, -3, -4), CAMP.offset(4, 4, 4))) {
					if (s.overworld().getBlockState(p).is(MkBlocks.GOBLIN_TOTEM)) {
						return p.immutable();
					}
				}
				return null;
			});
			check(totem != null, "Pas de totem au camp");
			check(server.computeOnServer(s -> {
				for (BlockPos p : BlockPos.betweenClosed(CAMP.offset(-10, -3, -10), CAMP.offset(10, 4, 10))) {
					if (s.overworld().getBlockState(p).is(Blocks.CHEST)) {
						return true;
					}
				}
				return false;
			}), "Pas de coffre au camp");
			// En vol, pour voir le camp d'en haut.
			server.runOnServer(s -> {
				player(s).getAbilities().flying = true;
				player(s).onUpdateAbilities();
			});
			server.runCommand("tp @a 200 -42 -17 0 48");
			context.waitTicks(30);
			context.takeScreenshot("goblin_camp");
			server.runCommand("tp @a 191 -56 -8 -45 22");
			context.waitTicks(20);
			context.takeScreenshot("goblin_camp_tents");

			// Le totem : vidé, le camp se repeuple, sans jamais dépasser la limite.
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(5);
			int first = server.computeOnServer(s -> GoblinCamp.reinforce(s.overworld(), totem, s.overworld().getRandom()));
			check(first > 0, "Le totem n'a appelé personne");
			server.runOnServer(s -> {
				for (int i = 0; i < 12; i++) {
					GoblinCamp.reinforce(s.overworld(), totem, s.overworld().getRandom());
				}
				int n = GoblinCamp.census(s.overworld(), totem);
				check(n <= GoblinCamp.CAP, "Trop de gobelins autour du totem : " + n);
				check(n >= GoblinCamp.CAP - 1, "Le totem n'a pas rempli le camp : " + n);
			});
			server.runCommand("difficulty peaceful");
			context.waitTicks(5);
			check(server.computeOnServer(s -> GoblinCamp.reinforce(s.overworld(), totem, s.overworld().getRandom())) == 0,
					"Le totem appelle des gobelins en paisible");
			server.runCommand("difficulty normal");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(5);

			// L'archer tire, le chaman enflamme sa cible ; aucun gobelin ne s'en prend à un autre, et le camp ne brûle pas.
			server.runCommand("gamemode survival @a");
			server.runCommand("effect give @a minecraft:resistance 600 4 true");
			server.runCommand("tp @a 300 -60 0");
			context.waitTicks(5);
			server.runOnServer(s -> {
				spawn(s, Beast.GOBLIN_ARCHER, 300, 10, true);
				spawn(s, Beast.GOBLIN_ARCHER, 302, 11, true);
				spawn(s, Beast.GOBLIN, 301, 7, true);
				spawn(s, Beast.GOBLIN_SHAMAN, 299, 9, true);
			});
			waitUntil(context, server, s -> !s.overworld().getEntities(net.minecraft.world.entity.EntityTypes.ARROW, new AABB(new BlockPos(300, -60, 0)).inflate(30), e -> true).isEmpty(),
					300, "L'archer n'a pas tiré");
			waitUntil(context, server, s -> player(s).getRemainingFireTicks() > 0, 400, "Le chaman n'a pas enflammé sa cible");
			context.waitTicks(100);
			server.runOnServer(s -> {
				for (BeastEntity g : goblins(s, new BlockPos(300, -60, 0), 30)) {
					check(!(g.getTarget() instanceof BeastEntity), g.beast() + " s'en prend à un autre gobelin");
				}
				check(fires(s.overworld(), new BlockPos(300, -60, 5), 12) == 0, "Le trait de feu a mis le feu au sol");
			});
			context.takeScreenshot("goblin_attack");
		}
	}
}
