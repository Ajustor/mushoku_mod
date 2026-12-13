package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.entity.SpellProjectile;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.Fusion;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.SpellEffects;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.magic.SpellRank;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;

/**
 * Les combinaisons en jeu : une explosion d'eau mêlée de terre englue (lenteur forte), la même sans
 * terre ne le fait pas ; une boule de terre mêlée de vent aveugle ce qu'elle touche.
 */
public class FusionCastTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static LivingEntity cow(MinecraftServer s) {
		var cows = s.overworld().getEntitiesOfClass(LivingEntity.class, new AABB(-20, -70, -20, 20, -40, 20),
				e -> e.isAlive() && e.getType() == net.minecraft.world.entity.EntityTypes.COW);
		return cows.isEmpty() ? null : cows.getFirst();
	}

	private static void freshCow(TestSingleplayerContext world, ClientGameTestContext context) {
		var server = world.getServer();
		server.runCommand("kill @e[type=cow]");
		server.runCommand("summon cow 3.5 -60 0.5 {NoAI:1b,attributes:[{id:\"minecraft:max_health\",base:200}],Health:200f}");
		context.waitTicks(5);
	}

	private static int slowness(MinecraftServer s) {
		MobEffectInstance effect = cow(s).getEffect(MobEffects.SLOWNESS);
		return effect == null ? -1 : effect.getAmplifier();
	}

	private static Spell burst(Element secondary) {
		return new Spell("custom_fusion_test", Element.WATER, SpellRank.BEGINNER, SpellForm.BURST, 1, 0, 0, 20, "Test", secondary);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty peaceful");
			server.runCommand("gamemode survival @a");
			server.runCommand("tp @a 0.5 -60 0.5 -90 0");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);

			// Sans combinaison : l'explosion d'eau frappe, mais n'englue pas.
			freshCow(world, context);
			server.runOnServer(s -> SpellEffects.cast(player(s), burst(null), 1f));
			context.waitTicks(5);
			check(server.computeOnServer(s -> cow(s).getHealth() < 200), "L'explosion d'eau n'a pas frappé");
			check(server.computeOnServer(FusionCastTest::slowness) < 3, "L'eau seule englue");

			// Eau mêlée de terre : la boue englue.
			freshCow(world, context);
			server.runOnServer(s -> SpellEffects.cast(player(s), burst(Element.EARTH), 1f));
			context.waitTicks(5);
			int slow = server.computeOnServer(FusionCastTest::slowness);
			check(slow == 3, "La boue n'a pas englué (lenteur " + slow + ")");
			context.takeScreenshot("fusion_mud_burst");

			// Une boule de terre mêlée de vent : le sable aveugle ce qu'elle touche.
			freshCow(world, context);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				LivingEntity target = cow(s);
				SpellProjectile shot = new SpellProjectile(s.overworld(), p, Element.EARTH, SpellForm.BALL, 1, 4).fuse(Fusion.SANDSTORM);
				shot.setPos(target.getX() - 2.5, target.getY() + 0.6, target.getZ());
				shot.setDeltaMovement(0.8, 0, 0);
				s.overworld().addFreshEntity(shot);
			});
			context.waitTicks(15);
			check(server.computeOnServer(s -> cow(s).getHealth() < 200), "La boule de terre n'a pas touché");
			check(server.computeOnServer(s -> cow(s).hasEffect(MobEffects.BLINDNESS)), "Le sable n'a pas aveuglé");
		}
	}
}
