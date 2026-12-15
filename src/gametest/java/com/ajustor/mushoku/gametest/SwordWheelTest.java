package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.client.wheel.SpellWheelScreen;
import com.ajustor.mushoku.client.wheel.Wheel;
import com.ajustor.mushoku.client.wheel.WheelConfigScreen;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.registry.MkCharacters;
import com.ajustor.mushoku.sword.SwordArts;
import com.ajustor.mushoku.sword.SwordData;
import com.ajustor.mushoku.sword.Technique;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.client.KeyMapping;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * Les techniques d'épée et la roue de choix rapide : Ghislaine enseigne la Taille éclair, la technique porte
 * sur un zombie et fait monter la maîtrise, l'Épée de lumière ne s'apprend qu'après assez de pratique, le
 * Flux renvoie un coup, la roue se range et s'enregistre, et tout survit à la mort.
 */
public class SwordWheelTest implements FabricClientGameTest {
	private static final AABB AREA = new AABB(-50, -70, -50, 50, 0, 50);

	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static CharacterEntity ghislaine(MinecraftServer s) {
		return s.overworld().getEntities(MkCharacters.type(NovelCharacter.GHISLAINE), AREA, e -> true).getFirst();
	}

	private static Zombie zombie(MinecraftServer s, double x, double z) {
		Zombie zombie = EntityTypes.ZOMBIE.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
		zombie.setNoAi(true);
		zombie.setPos(x, -60, z);
		s.overworld().addFreshEntity(zombie);
		return zombie;
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty normal");
			server.runCommand("gamemode survival @a");
			server.runCommand("summon mushoku:ghislaine 0.5 -60 -3 {NoAI:1b}");
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);
			server.runOnServer(s -> player(s).setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD)));

			// Ghislaine enseigne la Taille éclair à qui vient l'épée à la main ; pas encore l'Épée de lumière.
			server.runOnServer(s -> player(s).interactOn(ghislaine(s), InteractionHand.MAIN_HAND, Vec3.ZERO));
			server.runOnServer(s -> player(s).interactOn(ghislaine(s), InteractionHand.MAIN_HAND, Vec3.ZERO));
			context.waitTicks(5);
			check(server.computeOnServer(s -> SwordArts.get(player(s)).knows(Technique.QUICK_STRIKE)), "Taille éclair pas apprise");
			check(!server.computeOnServer(s -> SwordArts.get(player(s)).knows(Technique.SWORD_OF_LIGHT)),
					"Épée de lumière apprise sans pratique");

			// La technique porte : le zombie est touché, le joueur a filé en avant, la maîtrise monte.
			server.runOnServer(s -> {
				Zombie z = zombie(s, 0.5, 3.5);
				SwordArts.use(player(s));
				check(z.getHealth() < z.getMaxHealth(), "La Taille éclair n'a pas touché");
				check(player(s).getZ() > 2, "Le joueur n'a pas filé en avant (z=" + player(s).getZ() + ")");
				check(SwordArts.get(player(s)).mastery(Technique.QUICK_STRIKE) > 0, "Pas de maîtrise gagnée");
			});
			context.waitTicks(3);
			context.takeScreenshot("sword_quick_strike");

			// Avec assez de pratique, Ghislaine enseigne l'Épée de lumière.
			server.runOnServer(s -> {
				SwordArts.set(player(s), SwordArts.get(player(s)).practice(Technique.QUICK_STRIKE, SwordData.TO_ADVANCE));
				player(s).interactOn(ghislaine(s), InteractionHand.MAIN_HAND, Vec3.ZERO);
			});
			check(server.computeOnServer(s -> SwordArts.get(player(s)).knows(Technique.SWORD_OF_LIGHT)), "Épée de lumière pas apprise");
			// L'aura de combat grandit avec la maîtrise, l'épée à la main.
			context.waitTicks(20);
			check(server.computeOnServer(s -> player(s).getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE)
					.getModifier(com.ajustor.mushoku.Mushoku.id("battle_aura")) != null), "Pas d'aura de combat");

			// Le Flux : le coup du zombie est détourné et lui revient.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				SwordArts.set(p, SwordArts.get(p).learn(Technique.FLOW).select(Technique.FLOW));
				Zombie z = zombie(s, p.getX() + 1.5, p.getZ());
				float before = p.getHealth();
				SwordArts.use(p);
				boolean hurt = p.hurtServer(s.overworld(), s.overworld().damageSources().mobAttack(z), 4);
				check(!hurt && p.getHealth() == before, "Le Flux n'a pas détourné le coup");
				check(z.getHealth() < z.getMaxHealth(), "Le Flux n'a pas renvoyé le coup");
			});

			// La roue : par défaut, les sorts et les techniques connus.
			server.runOnServer(s -> MagicState.set(player(s), MagicState.get(player(s)).learn(Spells.FIREBALL.id())));
			context.waitTicks(10);
			check(context.computeOnClient(mc -> Wheel.entries(mc.player).stream().filter(e -> e.isPresent()).count()) >= 4,
					"La roue par défaut est vide");
			context.setScreen(() -> new SpellWheelScreen(new KeyMapping("key.mushoku.test", 0,
					KeyMapping.Category.MISC)));
			context.waitTicks(5);
			context.takeScreenshot("wheel_open");

			// Ranger la roue : l'Épée de lumière en case 1, la Boule de feu en case 2.
			context.setScreen(() -> new WheelConfigScreen(null));
			context.waitTicks(5);
			context.runOnClient(mc -> {
				WheelConfigScreen screen = (WheelConfigScreen) mc.gui.screen();
				for (int i = 0; i < Wheel.SLOTS; i++) {
					screen.assign(i, "");
				}
				screen.assign(0, Technique.WHEEL_PREFIX + Technique.SWORD_OF_LIGHT.id());
				screen.assign(1, Spells.FIREBALL.id());
				screen.assign(2, "bogus_spell");
			});
			context.takeScreenshot("wheel_config");
			context.runOnClient(mc -> mc.gui.screen().onClose());
			context.waitTicks(10);
			List<String> wheel = server.computeOnServer(s -> player(s).getAttachedOrElse(MkAttachments.WHEEL, List.of()));
			check(wheel.size() == Wheel.SLOTS, "La roue n'a pas huit cases : " + wheel);
			check(wheel.get(0).equals("sword:sword_of_light") && wheel.get(1).equals(Spells.FIREBALL.id()), "Roue mal rangée : " + wheel);
			check(wheel.get(2).isEmpty(), "Le serveur a gardé un sort inconnu : " + wheel);

			// Plusieurs roues : une seconde, avec la Boule de feu en case 2 ; vidée, elle n'est plus gardée.
			context.runOnClient(mc -> {
				List<String> slots = new java.util.ArrayList<>(Wheel.slots(mc.player));
				slots = Wheel.swap(slots, 1, Wheel.SLOTS + 1);
				Wheel.save(slots);
			});
			// La roue part au serveur : on l'attend (la suite complète charge le jeu, dix ticks ne suffisent pas toujours).
			for (int i = 0; i < 100 && server.computeOnServer(s -> player(s).getAttachedOrElse(MkAttachments.WHEEL, List.of()))
					.size() < 2 * Wheel.SLOTS; i++) {
				context.waitTicks(1);
			}
			List<String> two = server.computeOnServer(s -> player(s).getAttachedOrElse(MkAttachments.WHEEL, List.of()));
			check(two.size() == 2 * Wheel.SLOTS && two.get(Wheel.SLOTS + 1).equals(Spells.FIREBALL.id()) && two.get(1).isEmpty(),
					"La seconde roue n'est pas gardée : " + two);
			context.runOnClient(mc -> Wheel.show(1));
			context.setScreen(() -> new SpellWheelScreen(new KeyMapping("key.mushoku.test", 0, KeyMapping.Category.MISC)));
			context.waitTicks(5);
			check(context.computeOnClient(mc -> ((SpellWheelScreen) mc.gui.screen()).wheel()) == 1, "La roue ne s'est pas rouverte sur la seconde");
			context.takeScreenshot("wheel_second");
			context.setScreen(() -> null);
			context.runOnClient(mc -> Wheel.save(Wheel.swap(Wheel.slots(mc.player), 1, Wheel.SLOTS + 1)));
			context.waitTicks(10);
			check(server.computeOnServer(s -> player(s).getAttachedOrElse(MkAttachments.WHEEL, List.of()).size()) == Wheel.SLOTS,
					"La roue vide du bout est restée");

			// Le terrain : épargné, un cratère de terre ne creuse rien ; abîmé, il creuse.
			server.runCommand("fill 20 -63 20 30 -58 30 minecraft:stone");
			context.waitTicks(2);
			server.runOnServer(s -> {
				player(s).setAttached(MkAttachments.SPARE_TERRAIN, true);
				com.ajustor.mushoku.world.Terrain.crater(s.overworld(), new net.minecraft.world.phys.Vec3(25.5, -58.5, 25.5), 3,
						com.ajustor.mushoku.magic.Element.EARTH, player(s));
			});
			context.waitTicks(40);
			check(server.computeOnServer(s -> s.overworld().getBlockState(new net.minecraft.core.BlockPos(25, -59, 25))
					.is(net.minecraft.world.level.block.Blocks.STONE)), "Le terrain épargné a été creusé");
			server.runOnServer(s -> {
				player(s).setAttached(MkAttachments.SPARE_TERRAIN, false);
				com.ajustor.mushoku.world.Terrain.crater(s.overworld(), new net.minecraft.world.phys.Vec3(25.5, -58.5, 25.5), 3,
						com.ajustor.mushoku.magic.Element.EARTH, player(s));
			});
			context.waitTicks(40);
			check(server.computeOnServer(s -> !s.overworld().getBlockState(new net.minecraft.core.BlockPos(25, -59, 25))
					.is(net.minecraft.world.level.block.Blocks.STONE)), "Le cratère n'a rien creusé");

			// Tout survit à la mort.
			server.runCommand("kill @a");
			context.waitTicks(20);
			server.runOnServer(s -> s.getPlayerList().respawn(player(s), false, Entity.RemovalReason.KILLED));
			context.waitTicks(20);
			check(server.computeOnServer(s -> SwordArts.get(player(s)).knows(Technique.SWORD_OF_LIGHT)), "Techniques perdues à la mort");
			check(server.computeOnServer(s -> player(s).getAttachedOrElse(MkAttachments.WHEEL, List.of()).size()) == Wheel.SLOTS,
					"Roue perdue à la mort");
		}
	}
}
