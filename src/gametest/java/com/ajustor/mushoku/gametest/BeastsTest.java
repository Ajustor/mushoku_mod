package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.monster.Beast;
import com.ajustor.mushoku.monster.BeastEntity;
import com.ajustor.mushoku.registry.MkBeasts;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.phys.AABB;

import java.util.List;

/**
 * Les monstres de l'œuvre : chacun se montre, puis on vérifie son trait. La meute de coyotes répond à l'appel,
 * le loup acide crache de loin, la tortue rentre dans sa carapace, l'hydre boit la magie, perd une tête sous
 * les coups, la garde perdue si on cautérise, et la voit repousser sinon.
 */
public class BeastsTest implements FabricClientGameTest {
	private static final BeastEntity[] HYDRA = new BeastEntity[1];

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
		s.overworld().addFreshEntity(e);
		return e;
	}

	private static List<BeastEntity> all(MinecraftServer s, Beast b) {
		return s.overworld().getEntities(MkBeasts.type(b), new AABB(-600, -80, -600, 600, 0, 600), e -> true);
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

			// La galerie : les quatre bêtes côte à côte.
			server.runOnServer(s -> {
				spawn(s, Beast.PAX_COYOTE, -6, 0, false);
				spawn(s, Beast.ACID_WOLF, -2, 0, false);
				spawn(s, Beast.ROCK_TURTLE, 3, 0, false);
				spawn(s, Beast.MANATITE_HYDRA, 10, 2, false);
			});
			server.runCommand("tp @a 2 -57 -12 0 15");
			context.waitTicks(40);
			context.takeScreenshot("beasts_lineup");
			server.runCommand("tp @a 10 -55 -6 0 20");
			context.waitTicks(20);
			context.takeScreenshot("beast_hydra");
			server.runCommand("kill @e[type=!player]");
			context.waitTicks(5);

			// La meute : frapper un coyote, c'est les avoir tous sur le dos. Le joueur arrive d'abord, pour que
			// la meute apparaisse dans une zone déjà chargée (sinon l'appel ne trouve pas encore les autres).
			server.runCommand("tp @a 102 -60 0");
			server.runCommand("gamemode survival @a");
			context.waitTicks(20);
			// On ne frappe et ne compte que cette meute : un coyote sauvage apparu au loin n'entendrait pas l'appel.
			List<BeastEntity> pack = server.computeOnServer(s -> {
				List<BeastEntity> spawned = new java.util.ArrayList<>();
				for (int i = 0; i < 4; i++) {
					spawned.add(spawn(s, Beast.PAX_COYOTE, 100 + i * 2, 6, true));
				}
				return spawned;
			});
			context.waitTicks(5);
			server.runOnServer(s -> pack.getFirst().hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), 1));
			context.waitTicks(10);
			check(server.computeOnServer(s -> pack.stream().filter(c -> c.isAlive() && c.getTarget() == player(s)).count()) >= 3,
					"La meute n'a pas répondu à l'appel");
			server.runCommand("kill @e[type=mushoku:pax_coyote]");
			server.runCommand("effect give @a resistance 60 4 true");

			// Le loup acide crache de loin : poison et brûlure.
			server.runOnServer(s -> spawn(s, Beast.ACID_WOLF, 200, 9, true));
			server.runCommand("tp @a 200 -60 0 0 0");
			context.waitTicks(80);
			check(server.computeOnServer(s -> player(s).hasEffect(MobEffects.POISON)), "Le loup acide n'a pas craché");
			server.runCommand("kill @e[type=mushoku:acid_wolf]");
			server.runCommand("effect clear @a");
			server.runCommand("gamemode creative @a");

			// La tortue rentre dans sa carapace et n'encaisse presque plus rien.
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BeastEntity turtle = spawn(s, Beast.ROCK_TURTLE, 300, 4, true);
				turtle.hurtServer(level, level.damageSources().playerAttack(player(s)), 4);
				check(turtle.inShell(), "La tortue n'est pas rentrée dans sa carapace");
				float before = turtle.getHealth();
				turtle.setInvulnerableTime(0);
				turtle.hurtServer(level, level.damageSources().playerAttack(player(s)), 10);
				check(before - turtle.getHealth() < 3, "La carapace n'a pas protégé la tortue");
			});
			server.runCommand("tp @a 300 -60 -4 0 25");
			context.waitTicks(30);
			context.takeScreenshot("beast_turtle_shell");

			// L'hydre : la magie glisse sur la manatite, les coups tranchent, le feu cautérise. Les coups sont espacés,
			// comme en jeu : un même coup dans le délai d'invulnérabilité ne compte pas.
			server.runCommand("tp @a 400 -56 -6 0 20");
			context.waitTicks(20);
			server.runOnServer(s -> {
				ServerLevel level = s.overworld();
				BeastEntity hydra = spawn(s, Beast.MANATITE_HYDRA, 400, 6, true);
				HYDRA[0] = hydra;
				float full = hydra.getHealth();
				hydra.hurtServer(level, level.damageSources().indirectMagic(player(s), player(s)), 50);
				check(hydra.getHealth() == full, "L'hydre n'a pas absorbé la magie");
				hydra.hurtServer(level, level.damageSources().playerAttack(player(s)), BeastEntity.SEVER_DAMAGE + 5);
				check(hydra.heads() == BeastEntity.HYDRA_HEADS - 1, "Pas de tête tranchée : " + hydra.heads());
				hydra.hurtServer(level, level.damageSources().onFire(), 1);
			});
			context.waitTicks(25);
			server.runOnServer(s -> {
				BeastEntity hydra = HYDRA[0];
				check(hydra.isAlive(), "Hydre disparue : " + hydra.getRemovalReason() + " pv=" + hydra.getHealth() + " pos=" + hydra.position());
				hydra.hurtServer(s.overworld(), s.overworld().damageSources().playerAttack(player(s)), BeastEntity.SEVER_DAMAGE + 5);
				check(hydra.heads() == BeastEntity.HYDRA_HEADS - 2, "Deuxième tête non tranchée : " + hydra.heads());
			});
			// Sans feu, la deuxième tête repousse ; la première, cautérisée, non.
			context.waitTicks(BeastEntity.REGROW_TICKS + 20);
			check(server.computeOnServer(s -> HYDRA[0].heads()) == BeastEntity.HYDRA_HEADS - 1,
					"La tête n'a pas repoussé, ou la tête cautérisée a repoussé");
			server.runCommand("tp @a 400 -56 -6 0 20");
			context.waitTicks(10);
			context.takeScreenshot("beast_hydra_wounded");
		}
	}
}
