package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.client.screen.GrimoireScreen;
import com.ajustor.mushoku.magic.CustomSpell;
import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.SpellForm;
import com.ajustor.mushoku.magic.Spells;
import com.ajustor.mushoku.magic.Transcription;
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
 * Partager son savoir : on transcrit un sort qu'on maîtrise sur un parchemin vierge (il en coûte le
 * parchemin et du mana), puis le parchemin enseigne ce sort à qui le lit, même un sort inventé.
 * Sans maîtrise suffisante, ou sans parchemin vierge, rien ne s'écrit.
 */
public class ScrollShareTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	private static ServerPlayer player(MinecraftServer s) {
		return s.getPlayerList().getPlayers().getFirst();
	}

	private static int count(ServerPlayer p, net.minecraft.world.item.Item item) {
		int n = 0;
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			ItemStack stack = p.getInventory().getItem(i);
			if (stack.is(item)) {
				n += stack.getCount();
			}
		}
		return n;
	}

	private static ItemStack firstScroll(ServerPlayer p) {
		for (int i = 0; i < p.getInventory().getContainerSize(); i++) {
			if (p.getInventory().getItem(i).is(MkItems.SPELL_SCROLL)) {
				return p.getInventory().getItem(i);
			}
		}
		return ItemStack.EMPTY;
	}

	private static void read(ServerPlayer p, ItemStack scroll) {
		p.setItemInHand(InteractionHand.MAIN_HAND, scroll);
		p.getMainHandItem().use(p.level(), p, InteractionHand.MAIN_HAND);
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("gamemode survival @a");
			context.waitForScreen(com.ajustor.mushoku.client.screen.RaceScreen.class);
			context.setScreen(() -> null);
			context.waitTicks(10);
			String fireball = Spells.FIREBALL.id();

			// Sans maîtrise, la Boule de feu ne s'écrit pas.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getInventory().add(new ItemStack(MkItems.BLANK_SCROLL, 3));
				MagicState.set(p, MagicState.get(p).learn(fireball));
				Transcription.transcribe(p, fireball);
				check(count(p, MkItems.SPELL_SCROLL) == 0, "Sort transcrit sans maîtrise");
				check(count(p, MkItems.BLANK_SCROLL) == 3, "Parchemin vierge perdu pour rien");
			});

			// Maîtrisée, elle s'écrit : un parchemin vierge et du mana en moins, un parchemin signé en plus.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicData data = MagicState.get(p).withMastery(fireball, 60);
				MagicState.set(p, data.withMana(data.maxMana()));
				float before = MagicState.get(p).mana();
				Transcription.transcribe(p, fireball);
				check(count(p, MkItems.BLANK_SCROLL) == 2, "Le parchemin vierge n'a pas servi");
				ItemStack scroll = firstScroll(p);
				check(fireball.equals(scroll.get(MkComponents.SCROLL_SPELL)), "Pas de parchemin de Boule de feu");
				check(p.getName().getString().equals(scroll.get(MkComponents.SCROLL_AUTHOR)), "Parchemin non signé");
				check(MagicState.get(p).mana() < before, "La transcription n'a rien coûté");
			});

			// Un autre mage (ici, le même qui a oublié) l'apprend en le lisant.
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				MagicState.set(p, MagicState.get(p).forget(fireball));
				check(!MagicState.get(p).learned().contains(fireball), "Le sort n'a pas été oublié");
				read(p, firstScroll(p).copy());
				check(MagicState.get(p).learned().contains(fireball), "Le parchemin n'a pas enseigné son sort");
			});

			// Un sort inventé se partage aussi, avec son incantation.
			CustomSpell invented = new CustomSpell("custom_0", "Braise", "Ô flamme, deviens braise et frappe, Braise !",
					Element.FIRE, SpellForm.BALL, 1, 8, 8);
			server.runOnServer(s -> {
				ServerPlayer p = player(s);
				p.getInventory().clearContent();
				p.getInventory().add(new ItemStack(MkItems.BLANK_SCROLL));
				MagicData data = MagicState.get(p).addCopy(invented);
				String id = data.customSpells().getLast().id();
				MagicState.set(p, data.withMastery(id, 60).withMana(data.maxMana()));
				Transcription.transcribe(p, id);
				ItemStack scroll = firstScroll(p).copy();
				check(scroll.get(MkComponents.SCROLL_CUSTOM) != null, "Le sort inventé n'est pas sur le parchemin");
				MagicState.set(p, MagicState.get(p).forget(id));
				check(MagicState.get(p).customSpells().isEmpty(), "Le sort inventé n'a pas été oublié");
				read(p, scroll);
				check(MagicState.get(p).knowsCustom(invented), "Le sort inventé n'a pas été appris");
				// Sans parchemin vierge, plus rien ne s'écrit.
				p.getInventory().clearContent();
				Transcription.transcribe(p, fireball);
				check(count(p, MkItems.SPELL_SCROLL) == 0, "Sort transcrit sans parchemin vierge");
			});

			// Le bouton du grimoire.
			context.setScreen(GrimoireScreen::new);
			context.waitTicks(10);
			context.takeScreenshot("grimoire_transcribe");
			context.setScreen(() -> null);
		}
	}
}
