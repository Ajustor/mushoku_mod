package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.academy.Academies;
import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.character.NovelCharacter;
import com.ajustor.mushoku.guild.GuildHalls;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.magic.Theory;
import com.ajustor.mushoku.registry.MkComponents;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.entity.ChiseledBookShelfBlockEntity;
import net.minecraft.world.level.levelgen.structure.pools.StructureTemplatePool;
import net.minecraft.world.phys.AABB;

import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * L'académie de magie : l'école de magie est parmi les maisons des cinq villages, chaque style se bâtit avec son
 * professeur et ses tomes ; la grande académie se bâtit avec ses cinq professeurs, et sa bibliothèque range un tome de
 * chaque sort du mod et tous les traités. Un tome enseigne son sort sans se consumer, mais pas au-dessus du niveau du
 * lecteur ; le professeur de feu enseigne le feu, un sort après l'autre ; les professeurs restent dans leur classe.
 */
public class AcademyTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static List<CharacterEntity> people(MinecraftServer s, AABB box, NovelCharacter c) {
		return s.overworld().getEntitiesOfClass(CharacterEntity.class, box, e -> e.character() == c);
	}

	/** Tout ce que rangent les bibliothèques sculptées de cette zone : les sorts des tomes, et les autres livres. */
	private static Set<String> books(MinecraftServer s, BlockPos from, BlockPos to) {
		Set<String> found = new HashSet<>();
		for (BlockPos p : BlockPos.betweenClosed(from, to)) {
			if (s.overworld().getBlockEntity(p) instanceof ChiseledBookShelfBlockEntity shelf) {
				for (int i = 0; i < shelf.getContainerSize(); i++) {
					ItemStack st = shelf.getItem(i);
					if (st.is(MkItems.SPELL_TOME)) {
						found.add("spell:" + st.get(MkComponents.SCROLL_SPELL));
					} else if (!st.isEmpty()) {
						found.add(BuiltInRegistries.ITEM.getKey(st.getItem()).toString());
					}
				}
			}
		}
		return found;
	}

	/** Le premier tome rangé dans cette zone qui enseigne ce sort. */
	private static ItemStack takeTome(MinecraftServer s, BlockPos from, BlockPos to, Spell spell) {
		for (BlockPos p : BlockPos.betweenClosed(from, to)) {
			if (s.overworld().getBlockEntity(p) instanceof ChiseledBookShelfBlockEntity shelf) {
				for (int i = 0; i < shelf.getContainerSize(); i++) {
					ItemStack st = shelf.getItem(i);
					if (st.is(MkItems.SPELL_TOME) && spell.id().equals(st.get(MkComponents.SCROLL_SPELL))) {
						return shelf.removeItem(i, 1);
					}
				}
			}
		}
		return ItemStack.EMPTY;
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

			// L'école de chaque professeur est parmi les maisons des cinq villages.
			String missing = server.computeOnServer(s -> {
				var pools = s.registryAccess().lookupOrThrow(Registries.TEMPLATE_POOL);
				for (String v : GuildHalls.VILLAGES) {
					StructureTemplatePool pool = pools.getValue(Identifier.withDefaultNamespace("village/" + v + "/houses"));
					for (String school : Academies.SCHOOLS) {
						if (pool == null || !Academies.contains(pool, v, school)) {
							return v + "/" + school;
						}
					}
				}
				return null;
			});
			check(missing == null, "Pas d'école de magie parmi les maisons du village " + missing);

			// Chaque style de village se bâtit avec son professeur ; au village de plaine, les cinq professeurs.
			int x = 0;
			for (String v : GuildHalls.VILLAGES) {
				for (String school : v.equals("plains") ? Academies.SCHOOLS : new String[]{"fire"}) {
					int bx = x;
					server.runCommand("tp @a " + (bx - 6) + " -55 5.5 -90 15");
					context.waitTicks(20);
					server.runCommand("place template mushoku:magic_school/" + v + "_" + school + " " + bx + " -61 0");
					context.waitTicks(10);
					AABB room = new AABB(bx, -61, 0, bx + 13, -50, 11);
					NovelCharacter prof = NovelCharacter.valueOf("PROFESSOR_" + school.toUpperCase());
					check(server.computeOnServer(s -> people(s, room, prof).size()) == 1, "Pas de professeur dans l'école " + v + "_" + school);
					Set<String> shelf = server.computeOnServer(s -> books(s, new BlockPos(bx, -61, 0), new BlockPos(bx + 12, -55, 10)));
					check(shelf.contains("mushoku:theory_introduction"), "Pas de traité dans l'école " + v + "_" + school + " : " + shelf);
					check(shelf.stream().anyMatch(b -> b.startsWith("spell:")), "Pas de tome dans l'école " + v + "_" + school);
					if (school.equals("fire")) {
						check(shelf.contains("spell:fireball") && shelf.contains("spell:fire_wall") && !shelf.contains("spell:flash_over"),
								"L'école de feu n'a pas les bons tomes : " + shelf);
						context.takeScreenshot("magic_school_" + v);
					}
					x += 20;
				}
			}

			// La grande académie : cinq professeurs, et tous les livres dans la bibliothèque.
			int ax = 400;
			server.runCommand("tp @a " + (ax - 30) + " -50 15.5 -90 12");
			context.waitTicks(40);
			server.runCommand("place template mushoku:magic_academy " + ax + " -61 0");
			context.waitTicks(30);
			context.takeScreenshot("magic_academy");
			AABB academy = new AABB(ax, -61, 0, ax + 31, -40, 31);
			for (NovelCharacter prof : NovelCharacter.PROFESSORS) {
				check(server.computeOnServer(s -> people(s, academy, prof).size()) == 1, "Pas de " + prof + " dans l'académie");
			}
			BlockPos libFrom = new BlockPos(ax + 20, -61, 1), libTo = new BlockPos(ax + 29, -55, 29);
			Set<String> library = server.computeOnServer(s -> books(s, libFrom, libTo));
			for (Spell spell : Spells.all()) {
				check(library.contains("spell:" + spell.id()), "Pas de tome de " + spell.id() + " dans la bibliothèque (relancer tools/academy.py)");
			}
			for (Theory t : Theory.values()) {
				check(library.contains("mushoku:theory_" + t.id()), "Pas de traité " + t.id() + " dans la bibliothèque");
			}
			server.runCommand("tp @a " + (ax + 21) + " -60 15.5 -90 5");
			context.waitTicks(20);
			context.takeScreenshot("magic_academy_library");
			server.runCommand("tp @a " + (ax + 4.5) + " -60 10.5 180 5");
			context.waitTicks(20);
			context.takeScreenshot("magic_academy_classroom");

			// Un tome enseigne son sort et reste ; un tome trop haut pour le lecteur ne lui apprend rien.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.setGameMode(GameType.SURVIVAL);
				MagicState.set(p, MagicState.get(p).forget(Spells.FIREBALL.id()).forget(Spells.FLASH_OVER.id()));
				ItemStack fireball = takeTome(s, libFrom, libTo, Spells.FIREBALL);
				check(!fireball.isEmpty(), "Pas de tome de Boule de feu à prendre");
				p.setItemInHand(InteractionHand.MAIN_HAND, fireball);
				fireball.use(p.level(), p, InteractionHand.MAIN_HAND);
				check(MagicState.get(p).learned().contains(Spells.FIREBALL.id()), "Le tome n'a pas enseigné la Boule de feu");
				check(p.getItemInHand(InteractionHand.MAIN_HAND).is(MkItems.SPELL_TOME), "Le tome s'est consumé");
				check(fireball.getHoverName().getString().contains(Spells.FIREBALL.displayName().getString()),
						"Le tome ne porte pas le nom de son sort : " + fireball.getHoverName().getString());
				ItemStack saint = takeTome(s, libFrom, libTo, Spells.FLASH_OVER);
				p.setItemInHand(InteractionHand.MAIN_HAND, saint);
				saint.use(p.level(), p, InteractionHand.MAIN_HAND);
				check(!MagicState.get(p).learned().contains(Spells.FLASH_OVER.id()), "Un sort saint appris sans le niveau");
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			});

			// Le professeur de feu : la Boule de feu est sue, il demande de la travailler, puis enseigne l'Éclat de flammes.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				CharacterEntity prof = people(s, academy, NovelCharacter.PROFESSOR_FIRE).getFirst();
				prof.interact(p, InteractionHand.MAIN_HAND, prof.position());
				check(!MagicState.get(p).learned().contains(Spells.FLAME_BURST.id()), "Éclat de flammes enseigné sans entraînement");
				MagicState.set(p, MagicState.get(p).withMastery(Spells.FIREBALL.id(), 30));
				prof.interact(p, InteractionHand.MAIN_HAND, prof.position());
				check(MagicState.get(p).learned().contains(Spells.FLAME_BURST.id()), "Le professeur de feu n'a pas enseigné l'Éclat de flammes");
				check(NovelCharacter.PROFESSOR_FIRE.curriculum().contains(Spells.FLASH_OVER), "Le professeur de feu n'enseigne pas toute son école");
			});

			// Les professeurs restent dans leur classe.
			server.runCommand("gamemode creative @a");
			server.runCommand("tp @a " + (ax + 10) + " -60 15.5 0 0");
			context.waitTicks(200);
			for (NovelCharacter prof : NovelCharacter.PROFESSORS) {
				check(server.computeOnServer(s -> people(s, academy, prof).size()) == 1, prof + " a quitté l'académie");
				check(server.computeOnServer(s -> people(s, academy, prof).getFirst().isPersistenceRequired()), prof + " peut disparaître");
			}

			// La version isolée se place.
			server.runCommand("tp @a 1000 -40 -20 0 30");
			context.waitTicks(40);
			server.runCommand("place structure mushoku:magic_academy 1000 -60 0");
			context.waitTicks(20);
			check(!server.computeOnServer(s -> books(s, new BlockPos(960, -62, -40), new BlockPos(1040, -50, 40))).isEmpty(),
					"L'académie isolée ne s'est pas bâtie");
		}
	}
}
