package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.compat.hearthborn.HearthbornCompat;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/**
 * Le lien avec un compagnon : recruté, il grandit en combattant ensemble, et se garde dans la sauvegarde. Avec
 * Hearthborn ({@code -PmushokuHearthborn}) : Roxy recrutée devient une humaine de Hearthborn (migurde, femme) ; elle
 * refuse son maître tant que le lien est faible, puis accepte de le fréquenter, de l'épouser, et d'avoir un enfant,
 * hybride. Paul, pas recruté, n'est pas un humain de Hearthborn.
 */
public class CompanionBondTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static CharacterEntity find(MinecraftServer s, String id) {
		return s.overworld().getEntitiesOfClass(CharacterEntity.class, s.getPlayerList().getPlayers().getFirst()
				.getBoundingBox().inflate(16), c -> c.character().id().equals(id)).getFirst();
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	/** Un clic droit (debout) sur Roxy, ceci en main ; rend ce qu'il reste en main. */
	private static ItemStack talk(MinecraftServer s, ItemStack held) {
		ServerPlayer p = player(s);
		p.setItemInHand(InteractionHand.MAIN_HAND, held);
		CharacterEntity roxy = find(s, "roxy");
		roxy.interact(p, InteractionHand.MAIN_HAND, roxy.position());
		return p.getMainHandItem();
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamerule spawn_mobs false");
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			server.runCommand("summon mushoku:roxy 0 -60 3 {NoAI:1b}");
			server.runCommand("summon mushoku:paul 2 -60 3 {NoAI:1b}");
			context.waitTicks(30);
			context.setScreen(() -> null);

			// Recrutée (accroupi, clic droit) : un lien de zéro.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setShiftKeyDown(true);
				CharacterEntity roxy = find(s, "roxy");
				roxy.interact(p, InteractionHand.MAIN_HAND, roxy.position());
				p.setShiftKeyDown(false);
			});
			check(server.computeOnServer(s -> find(s, "roxy").hasOwner() && find(s, "roxy").bond() == 0), "Roxy n'est pas recrutée");

			// Un ennemi vaincu ensemble : le lien grandit.
			server.runOnServer(s -> {
				Zombie zombie = EntityTypes.ZOMBIE.create(s.overworld(), net.minecraft.world.entity.EntitySpawnReason.COMMAND);
				CharacterEntity roxy = find(s, "roxy");
				roxy.killedEntity(s.overworld(), zombie, s.overworld().damageSources().mobAttack(roxy));
			});
			check(server.computeOnServer(s -> find(s, "roxy").bond()) == 2, "Le combat n'a pas renforcé le lien");

			// Discuter : deux points, une fois par jour.
			server.runOnServer(s -> talk(s, ItemStack.EMPTY));
			server.runOnServer(s -> talk(s, ItemStack.EMPTY));
			check(server.computeOnServer(s -> find(s, "roxy").bond()) == 4, "Discuter n'a pas renforcé le lien une seule fois");
			// Des cadeaux : deux points, cinq pour son préféré (un livre) ; trois par jour.
			server.runOnServer(s -> talk(s, new ItemStack(Items.COOKED_BEEF)));
			server.runOnServer(s -> talk(s, new ItemStack(Items.BOOK)));
			server.runOnServer(s -> talk(s, new ItemStack(Items.BREAD)));
			check(server.computeOnServer(s -> find(s, "roxy").bond()) == 13, "Les cadeaux n'ont pas renforcé le lien : "
					+ server.computeOnServer(s -> find(s, "roxy").bond()));
			check(server.computeOnServer(s -> player(s).getMainHandItem().isEmpty()), "Le cadeau n'a pas été donné");
			int kept = server.computeOnServer(s -> talk(s, new ItemStack(Items.BREAD)).getCount());
			check(kept == 1 && server.computeOnServer(s -> find(s, "roxy").bond()) == 13, "Un quatrième cadeau a été accepté");

			// Sa maison : Éris, recrutée et laissée en attente, prend le lit qu'on lui montre et y dort la nuit.
			server.runCommand("setblock 6 -60 6 minecraft:red_bed[facing=south,part=foot]");
			server.runCommand("setblock 6 -60 7 minecraft:red_bed[facing=south,part=head]");
			server.runCommand("summon mushoku:eris 3 -60 4");
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
				p.setShiftKeyDown(true);
				CharacterEntity eris = find(s, "eris");
				eris.interact(p, InteractionHand.MAIN_HAND, eris.position());
				eris.interact(p, InteractionHand.MAIN_HAND, eris.position());
				p.gameMode.useItemOn(p, s.overworld(), ItemStack.EMPTY, InteractionHand.MAIN_HAND, new net.minecraft.world.phys.BlockHitResult(
						net.minecraft.world.phys.Vec3.atCenterOf(new net.minecraft.core.BlockPos(6, -60, 6)), net.minecraft.core.Direction.UP,
						new net.minecraft.core.BlockPos(6, -60, 6), false));
				p.setShiftKeyDown(false);
			});
			check(server.computeOnServer(s -> find(s, "eris").home().map(h -> h.pos().equals(new net.minecraft.core.BlockPos(6, -60, 7)))
					.orElse(false)), "Éris n'a pas pris le lit pour maison");
			server.runCommand("tp @e[type=mushoku:eris] 0 -60 12");
			server.runCommand("time set midnight");
			for (int i = 0; i < 20 && !server.computeOnServer(s -> find(s, "eris").isSleeping()); i++) {
				context.waitTicks(20);
			}
			check(server.computeOnServer(s -> find(s, "eris").isSleeping()), "Éris n'est pas rentrée dormir");
			server.runCommand("tp @a 6.5 -60 3.5 0 30");
			context.waitTicks(20);
			context.takeScreenshot("companion_asleep");
			server.runCommand("time set day");
			context.waitTicks(5);
			check(!server.computeOnServer(s -> find(s, "eris").isSleeping()), "Éris ne se réveille pas le jour venu");
			server.runCommand("time set noon");

			boolean hearthborn = HearthbornCompat.loaded();
			if (hearthborn) {
				String problem = server.computeOnServer(Hb::before);
				check(problem == null, String.valueOf(problem));
			} else {
				check(!HearthbornCompat.isHearthbornItem(new ItemStack(Items.POPPY)), "Un objet vanilla pris pour Hearthborn");
			}

			// Le lien se lit dans la sauvegarde (ici, écrit par /data).
			server.runCommand("data merge entity @e[type=mushoku:roxy,limit=1] {Bond:85}");
			context.waitTicks(2);
			check(server.computeOnServer(s -> find(s, "roxy").bond()) == 85, "Le lien n'est pas lu depuis la sauvegarde");

			if (hearthborn) {
				profile(context, server, "companion_before");
				String problem = server.computeOnServer(Hb::marry);
				check(problem == null, String.valueOf(problem));
				context.waitTicks(40);
				check(server.computeOnServer(s -> com.ajustor.hearthborn.api.HearthbornApi.get().pregnancyDay(find(s, "roxy")) > 0),
						"Roxy n'attend pas d'enfant");
				// Au sixième jour, son ventre s'est arrondi : le rendu de Mushoku le dessine (vue de profil).
				for (int day = 0; day < 7; day++) {
					server.runCommand("time add 24000");
					context.waitTicks(40);
				}
				check(server.computeOnServer(s -> com.ajustor.hearthborn.api.HearthbornApi.get().pregnancyDay(find(s, "roxy"))) >= 7,
						"La grossesse de Roxy n'avance pas");
				profile(context, server, "companion_pregnant");
				for (int day = 0; day < 12 && Hb.BORN.isEmpty(); day++) {
					server.runCommand("time add 24000");
					context.waitTicks(40);
				}
				problem = server.computeOnServer(Hb::born);
				check(problem == null, String.valueOf(problem));
				context.takeScreenshot("companion_family");
			}
		}
	}

	/** Roxy, toujours au même endroit, vue des quatre côtés (le ventre se voit de profil) ; Paul écarté. */
	private static void profile(ClientGameTestContext context, net.fabricmc.fabric.api.client.gametest.v1.context.TestServerContext server,
			String name) {
		server.runCommand("tp @e[type=mushoku:paul] 12 -60 -8");
		server.runCommand("tp @e[type=mushoku:roxy] 0.5 -60 3.5 0 0");
		String[] views = {"3.5 -59.4 3.5 90 5", "2.5 -59.4 5.5 135 10", "-1.5 -59.4 5.5 -135 10"};
		context.runOnClient(mc -> {
			if (!mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
		for (int i = 0; i < views.length; i++) {
			server.runCommand("tp @a " + views[i]);
			context.waitTicks(10);
			context.takeScreenshot(name + "_" + i);
		}
		context.runOnClient(mc -> {
			if (mc.gui.hud.isHidden()) {
				mc.gui.hud.toggle();
			}
		});
	}

	/** Ce qui nomme Hearthborn : chargé seulement s'il est installé. */
	private static final class Hb {
		static final List<LivingEntity> BORN = new CopyOnWriteArrayList<>();
		static final List<List<LivingEntity>> PARENTS = new CopyOnWriteArrayList<>();

		private static com.ajustor.hearthborn.api.HearthbornApi.Services api() {
			return com.ajustor.hearthborn.api.HearthbornApi.get();
		}

		private static com.ajustor.hearthborn.api.HearthbornHuman of(net.minecraft.world.entity.Entity e) {
			return com.ajustor.hearthborn.api.Humans.of(e).orElseThrow();
		}

		static String before(MinecraftServer s) {
			com.ajustor.hearthborn.api.event.HearthbornEvents.CHILD_BORN.register((child, parents, adopted) -> {
				BORN.add(child.asEntity());
				PARENTS.add(parents.stream().map(com.ajustor.hearthborn.api.HearthbornHuman::asEntity).toList());
			});
			CharacterEntity roxy = find(s, "roxy");
			if (com.ajustor.hearthborn.api.Humans.of(find(s, "paul")).isPresent()) {
				return "Paul, pas recruté, est un humain de Hearthborn";
			}
			var human = com.ajustor.hearthborn.api.Humans.of(roxy);
			if (human.isEmpty()) {
				return "Roxy recrutée n'est pas un humain de Hearthborn";
			}
			if (human.get().sex() != com.ajustor.hearthborn.api.Sex.FEMALE) {
				return "Roxy n'a pas un corps de femme : " + human.get().appearance();
			}
			if (!human.get().race().map(r -> r.id().equals("mushoku:migurd")).orElse(false)) {
				return "Roxy n'est pas migurde : " + human.get().genome();
			}
			// Sa taille reste celle du roman (le rendu la donne) : Hearthborn n'y ajoute rien.
			double scale = roxy.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.SCALE);
			if (Math.abs(scale - 1.0) > 1e-6) {
				return "Hearthborn change la taille de Roxy : " + scale;
			}
			// Le joueur a un corps d'homme : c'est elle qui portera l'enfant.
			ServerPlayer p = player(s);
			var look = api().appearance(p);
			api().setAppearance(p, new com.ajustor.hearthborn.api.Appearance(com.ajustor.hearthborn.api.Sex.MALE,
					look.shoulders(), look.hips(), 0.1, look.hair(), look.facialHair(), look.outfit(), false, true));
			api().propose(of(p), human.get(), com.ajustor.hearthborn.api.family.Request.COURT);
			return api().partner(p).isEmpty() ? null : "Avec un lien faible, Roxy n'aurait pas dû accepter";
		}

		static String marry(MinecraftServer s) {
			ServerPlayer p = player(s);
			CharacterEntity roxy = find(s, "roxy");
			for (var step : com.ajustor.hearthborn.api.family.Request.values()) {
				api().propose(of(p), of(roxy), step);
				if (step == com.ajustor.hearthborn.api.family.Request.MARRY && api().stage(p)
						.filter(com.ajustor.hearthborn.api.family.Request.MARRY::equals).isEmpty()) {
					return "Roxy et le joueur ne sont pas mariés : " + api().stage(p);
				}
			}
			return null;
		}

		static String born(MinecraftServer s) {
			if (BORN.isEmpty()) {
				return "L'enfant de Roxy n'est pas né";
			}
			LivingEntity child = BORN.getFirst();
			if (PARENTS.getFirst().stream().noneMatch(e -> e instanceof CharacterEntity)) {
				return "Roxy n'est pas parmi les parents : " + PARENTS.getFirst();
			}
			var race = api().raceOf(child).map(r -> r.id()).orElse("?");
			return race.equals("mushoku:half_migurd") ? null : "L'enfant n'est pas à moitié migurd : " + race;
		}
	}
}
