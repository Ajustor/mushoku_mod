package com.ajustor.mushoku.gametest;

import com.ajustor.mushoku.client.screen.GuildScreen;
import com.ajustor.mushoku.guild.AdventurerData;
import com.ajustor.mushoku.guild.Guild;
import com.ajustor.mushoku.guild.Quest;
import com.ajustor.mushoku.network.MkNetwork.GuildAction.Action;
import com.ajustor.mushoku.registry.MkItems;
import net.fabricmc.fabric.api.client.gametest.v1.FabricClientGameTest;
import net.fabricmc.fabric.api.client.gametest.v1.context.ClientGameTestContext;
import net.fabricmc.fabric.api.client.gametest.v1.context.TestSingleplayerContext;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

import java.util.List;

/**
 * La guilde des aventuriers de bout en bout : le tableau posé dans le monde, l'inscription, une quête prise,
 * accomplie et rendue (récompense et points), et l'écran de la guilde à chaque étape.
 */
public class GuildTest implements FabricClientGameTest {
	private static void check(boolean ok, String message) {
		if (!ok) {
			throw new AssertionError(message);
		}
	}

	@Override
	public void runTest(ClientGameTestContext context) {
		try (TestSingleplayerContext world = context.worldBuilder().create()) {
			var server = world.getServer();
			server.runCommand("time set noon");
			server.runCommand("difficulty normal");
			server.runCommand("gamemode creative @a");
			server.runCommand("setblock 0 -60 3 mushoku:guild_board[facing=north]");
			server.runCommand("tp @a 0.5 -60 0.5 0 5");
			context.waitTicks(30);
			context.setScreen(() -> null);
			context.waitTicks(10);
			context.takeScreenshot("guild_board_block");

			// Avant l'inscription.
			server.runOnServer(s -> Guild.open(s.getPlayerList().getPlayers().getFirst()));
			context.waitForScreen(GuildScreen.class);
			context.waitTicks(5);
			context.takeScreenshot("guild_intro");

			// L'inscription : la carte arrive.
			server.runOnServer(s -> Guild.act(s.getPlayerList().getPlayers().getFirst(), Action.REGISTER, ""));
			context.waitTicks(10);
			check(server.computeOnServer(s -> Guild.data(s.getPlayerList().getPlayers().getFirst()).registered()), "Pas inscrit");
			check(server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().countItem(MkItems.ADVENTURER_CARD) == 1),
					"Pas de carte d'aventurier");

			// On prend toutes les quêtes possibles, puis on accomplit la première.
			List<Quest> offers = server.computeOnServer(s -> Guild.offers(s.getPlayerList().getPlayers().getFirst()));
			for (Quest q : offers) {
				server.runOnServer(s -> Guild.act(s.getPlayerList().getPlayers().getFirst(), Action.ACCEPT, q.id()));
			}
			context.waitTicks(10);
			check(server.computeOnServer(s -> Guild.data(s.getPlayerList().getPlayers().getFirst()).active().size())
					== AdventurerData.MAX_ACTIVE, "On devrait avoir trois quêtes");
			context.takeScreenshot("guild_quests");

			Quest first = offers.getFirst();
			if (first.kind() == Quest.Kind.GATHER) {
				server.runCommand("give @a " + first.target() + " " + first.count());
			} else {
				// La chasse : on fait apparaître les créatures et on les abat.
				for (int i = 0; i < first.count(); i++) {
					server.runCommand("summon " + first.target() + " 0 -60 8 {NoAI:1b}");
					server.runCommand("damage @e[type=" + first.target() + ",limit=1,sort=nearest] 9999 minecraft:player_attack by @p");
					context.waitTicks(2);
				}
			}
			context.waitTicks(10);
			int before = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.EMERALD));
			context.takeScreenshot("guild_ready");
			server.runOnServer(s -> Guild.act(s.getPlayerList().getPlayers().getFirst(), Action.TURN_IN, first.id()));
			context.waitTicks(10);
			AdventurerData after = server.computeOnServer(s -> Guild.data(s.getPlayerList().getPlayers().getFirst()));
			int emeralds = server.computeOnServer(s -> s.getPlayerList().getPlayers().getFirst().getInventory().countItem(Items.EMERALD));
			check(after.completed() == 1, "La quête n'a pas été rendue (" + first + ")");
			check(emeralds - before >= first.reward() - (first.target().equals("minecraft:emerald") ? first.count() : 0),
					"Pas de récompense");
			check(after.active().size() == AdventurerData.MAX_ACTIVE - 1, "La quête rendue est toujours en cours");
			context.takeScreenshot("guild_turned_in");
		}
	}
}
