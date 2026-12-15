package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.character.CharacterEntity;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.registry.MkComponents;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;

/**
 * Les parchemins des coffres démons enseignent bien un sort (le format 26.3 des tables de butin :
 * {@code modifier}, et non plus {@code functions}, sinon le sort et les quantités sont perdus en silence),
 * et Rudeus enseigne la terre, un sort après l'autre.
 */
public class ScrollLootTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamerule spawn_mobs false");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);
			for (int i = 0; i < 10; i++) {
				server.runCommand("loot give @a loot mushoku:chests/demon_ruin");
				server.runCommand("loot give @a loot mushoku:chests/demon_castle");
			}
			context.waitTicks(5);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				int scrolls = 0, crystals = 0, crystalStacks = 0;
				String first = null;
				for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
					ItemStack st = p.getInventory().getItem(i);
					if (st.is(MkItems.SPELL_SCROLL)) {
						scrolls++;
						String id = st.get(MkComponents.SCROLL_SPELL);
						check(id != null && Spells.get(id).isPresent(), "Parchemin démon sans sort : " + st.getComponentsPatch());
						first = first == null ? id : first;
					} else if (st.is(MkItems.MAGIC_CRYSTAL)) {
						crystals += st.getCount();
						crystalStacks++;
					}
				}
				check(scrolls > 1, "Aucun parchemin dans les coffres démons");
				check(crystals > crystalStacks, "Les quantités du butin sont ignorées");
				// En créatif (sans prérequis), le parchemin enseigne son sort.
				p.getAbilities().instabuild = true;
				p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
				ItemStack one = MkItems.scroll(Spells.get(first).orElseThrow());
				p.setItemInHand(InteractionHand.MAIN_HAND, one);
				one.use(p.level(), p, InteractionHand.MAIN_HAND);
				check(MagicState.get(p).learned().contains(first), "Le parchemin démon n'a rien appris : " + first);
				MagicState.set(p, MagicState.get(p).forget(first));
				p.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
				p.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
			});

			// Rudeus : la Balle de pierre d'abord, puis le Canon de pierre une fois la première travaillée.
			server.runCommand("tp @a 0.5 -60 0.5 0 0");
			server.runCommand("summon mushoku:rudeus 0.5 -60 3 {NoAI:1b,Rotation:[180f,0f]}");
			context.waitTicks(30);
			context.takeScreenshot("rudeus");
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				CharacterEntity rudeus = s.overworld().getEntitiesOfClass(CharacterEntity.class, p.getBoundingBox().inflate(16),
						c -> c.character().id().equals("rudeus")).getFirst();
				rudeus.interact(p, InteractionHand.MAIN_HAND, rudeus.position());
				check(MagicState.get(p).learned().contains(Spells.STONE_BULLET.id()), "Rudeus n'a pas enseigné la Balle de pierre");
				rudeus.interact(p, InteractionHand.MAIN_HAND, rudeus.position());
				check(!MagicState.get(p).learned().contains(Spells.STONE_CANNON.id()), "Canon de pierre enseigné sans entraînement");
				MagicState.set(p, MagicState.get(p).withMastery(Spells.STONE_BULLET.id(), 30));
				rudeus.interact(p, InteractionHand.MAIN_HAND, rudeus.position());
				check(MagicState.get(p).learned().contains(Spells.STONE_CANNON.id()), "Rudeus n'a pas enseigné le Canon de pierre");
			});
		}
	}
}
