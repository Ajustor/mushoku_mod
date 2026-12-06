package com.ajustor.mushoku.client.screen;

import com.ajustor.mushoku.guild.AdventurerData;
import com.ajustor.mushoku.guild.AdventurerRank;
import com.ajustor.mushoku.guild.Guild;
import com.ajustor.mushoku.guild.Quest;
import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/**
 * Le tableau de la guilde des aventuriers. Sans inscription : une invitation à s'inscrire. Ensuite : la
 * carte de l'aventurier (rang, points jusqu'au rang suivant), les quêtes du jour à prendre, et les quêtes
 * en cours, avec leur avancement, à rendre ou à abandonner.
 */
public class GuildScreen extends Screen {
	private static final int PANEL_W = 320;
	private static final int ROW_H = 18;
	private static final int PAPER = 0xF0E8DCC0;
	private static final int PAPER_DARK = 0xF0C8B898;
	private static final int INK = 0xFF3A2E24;
	private static final int INK_SOFT = 0xFF6A5A48;

	private List<Quest> offers;
	private AdventurerData shown;

	public GuildScreen(List<Quest> offers) {
		super(Component.translatable("guild.mushoku.title"));
		this.offers = offers;
	}

	/** Le serveur a renvoyé le tableau (après une action) : on le redessine. */
	public void update(List<Quest> offers) {
		this.offers = offers;
		rebuildWidgets();
	}

	private AdventurerData data() {
		return minecraft.player == null ? AdventurerData.DEFAULT : Guild.data(minecraft.player);
	}

	private int left() {
		return (width - PANEL_W) / 2;
	}

	/** Le panneau est centré verticalement, à sa hauteur réelle. */
	private int top() {
		int total = shown != null && shown.registered()
				? 58 + Math.max(1, offers.size()) * ROW_H + 18 + AdventurerData.MAX_ACTIVE * ROW_H + 8
				: 140;
		return Math.max(6, (height - total) / 2);
	}

	private static void send(MkNetwork.GuildAction.Action action, String quest) {
		ClientPlayNetworking.send(new MkNetwork.GuildAction(action, quest));
	}

	@Override
	protected void init() {
		shown = data();
		int x = left(), y = top();
		if (!shown.registered()) {
			addRenderableWidget(Button.builder(Component.translatable("guild.mushoku.register"),
					b -> send(MkNetwork.GuildAction.Action.REGISTER, "")).bounds(width / 2 - 60, y + 110, 120, 20).build());
			return;
		}
		// Les quêtes du jour : « Prendre ».
		int oy = offersTop();
		for (int i = 0; i < offers.size(); i++) {
			Quest q = offers.get(i);
			Button take = addRenderableWidget(Button.builder(Component.translatable("guild.mushoku.take"),
					b -> send(MkNetwork.GuildAction.Action.ACCEPT, q.id())).bounds(x + PANEL_W - 58, oy + i * ROW_H, 52, 16).build());
			take.active = !shown.has(q.id()) && !shown.done().contains(q.id()) && shown.active().size() < AdventurerData.MAX_ACTIVE
					&& q.rank().ordinal() <= shown.rank().ordinal() + 1;
		}
		// Les quêtes en cours : « Rendre » et « × ».
		int ay = activeTop();
		for (int i = 0; i < shown.active().size(); i++) {
			AdventurerData.Active a = shown.active().get(i);
			Button give = addRenderableWidget(Button.builder(Component.translatable("guild.mushoku.turn_in"),
					b -> send(MkNetwork.GuildAction.Action.TURN_IN, a.quest().id())).bounds(x + PANEL_W - 80, ay + i * ROW_H, 52, 16).build());
			give.active = ready(a);
			addRenderableWidget(Button.builder(Component.literal("×"),
					b -> send(MkNetwork.GuildAction.Action.ABANDON, a.quest().id())).bounds(x + PANEL_W - 22, ay + i * ROW_H, 16, 16).build());
		}
	}

	private int offersTop() {
		return top() + 52 + 10;
	}

	private int activeTop() {
		return offersTop() + Math.max(1, offers.size()) * ROW_H + 14;
	}

	/** Une quête de chasse est prête quand le compte y est ; une quête de récolte, quand on a les objets sur soi. */
	private int progress(AdventurerData.Active a) {
		if (a.quest().kind() == Quest.Kind.HUNT) {
			return a.progress();
		}
		Item item = BuiltInRegistries.ITEM.getValue(Identifier.parse(a.quest().target()));
		return Math.min(a.quest().count(), minecraft.player.getInventory().countItem(item));
	}

	private boolean ready(AdventurerData.Active a) {
		return progress(a) >= a.quest().count();
	}

	@Override
	public void tick() {
		// Le dossier arrive du serveur un peu après l'action : on suit.
		if (!data().equals(shown)) {
			rebuildWidgets();
		}
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int x = left(), y = top();
		AdventurerData data = shown;
		int bottom = data.registered() ? activeTop() + AdventurerData.MAX_ACTIVE * ROW_H + 4 : y + 140;
		// Le panneau : une grande feuille sur un cadre de bois.
		graphics.fill(x - 6, y - 6, x + PANEL_W + 6, bottom + 6, 0xFF5A3E26);
		graphics.fill(x - 4, y - 4, x + PANEL_W + 4, bottom + 4, 0xFF7A5634);
		graphics.fill(x, y, x + PANEL_W, bottom, PAPER);
		com.ajustor.mushoku.client.Ui.centered(graphics, font, title, width / 2, y + 6, INK);

		if (!data.registered()) {
			graphics.textWithWordWrap(font, Component.translatable("guild.mushoku.intro"), x + 12, y + 26, PANEL_W - 24, INK_SOFT, false);
			super.extractRenderState(graphics, mouseX, mouseY, a);
			return;
		}

		// La carte d'aventurier.
		AdventurerRank rank = data.rank();
		graphics.fill(x + 8, y + 18, x + PANEL_W - 8, y + 46, PAPER_DARK);
		graphics.outline(x + 8, y + 18, PANEL_W - 16, 28, INK_SOFT);
		graphics.fill(x + 12, y + 21, x + 34, y + 43, rank.color());
		com.ajustor.mushoku.client.Ui.centered(graphics, font, Component.literal(rank.name()), x + 23, y + 28, 0xFF1A1410);
		graphics.text(font, minecraft.player.getName(), x + 40, y + 21, INK, false);
		graphics.text(font, Component.translatable("guild.mushoku.completed", data.completed()), x + 40, y + 33, INK_SOFT, false);
		if (rank != AdventurerRank.S) {
			int bx = x + PANEL_W - 110, bw = 96;
			float ratio = data.points() / (float) rank.pointsToNext();
			graphics.text(font, Component.translatable("guild.mushoku.next_rank", rank.next().name()), bx, y + 21, INK_SOFT, false);
			graphics.fill(bx, y + 33, bx + bw, y + 39, 0xFF8A7A60);
			graphics.fill(bx, y + 33, bx + Math.round(bw * ratio), y + 39, rank.next().color());
		}

		// Les quêtes du jour.
		int oy = offersTop();
		graphics.text(font, Component.translatable("guild.mushoku.board"), x + 8, oy - 11, INK, false);
		for (int i = 0; i < offers.size(); i++) {
			Quest q = offers.get(i);
			int ry = oy + i * ROW_H;
			boolean taken = data.has(q.id()) || data.done().contains(q.id());
			quest(graphics, q, x, ry, taken);
			graphics.text(font, Component.translatable("guild.mushoku.pay", q.reward()), x + PANEL_W - 104, ry + 4, 0xFF2A7A3A, false);
		}

		// Les quêtes en cours.
		int ay = activeTop();
		graphics.text(font, Component.translatable("guild.mushoku.mine", data.active().size(), AdventurerData.MAX_ACTIVE),
				x + 8, ay - 11, INK, false);
		if (data.active().isEmpty()) {
			graphics.text(font, Component.translatable("guild.mushoku.none"), x + 12, ay + 4, INK_SOFT, false);
		}
		for (int i = 0; i < data.active().size(); i++) {
			AdventurerData.Active act = data.active().get(i);
			int ry = ay + i * ROW_H;
			quest(graphics, act.quest(), x, ry, false);
			String count = progress(act) + "/" + act.quest().count();
			graphics.text(font, count, x + PANEL_W - 86 - font.width(count), ry + 4, ready(act) ? 0xFF2A7A3A : INK_SOFT, false);
		}
		super.extractRenderState(graphics, mouseX, mouseY, a);
	}

	/** Une ligne de quête : le rang, l'icône de la cible, l'intitulé. */
	private void quest(GuiGraphicsExtractor graphics, Quest q, int x, int y, boolean faded) {
		graphics.fill(x + 6, y, x + PANEL_W - 6, y + ROW_H - 2, faded ? 0x40000000 : 0x30FFFFFF);
		graphics.fill(x + 8, y + 2, x + 20, y + 14, q.rank().color());
		com.ajustor.mushoku.client.Ui.centered(graphics, font, Component.literal(q.rank().name()), x + 14, y + 4, 0xFF1A1410);
		ItemStack icon = q.kind() == Quest.Kind.GATHER
				? BuiltInRegistries.ITEM.getValue(Identifier.parse(q.target())).getDefaultInstance()
				: new ItemStack(net.minecraft.world.item.Items.IRON_SWORD);
		graphics.item(icon, x + 24, y);
		graphics.text(font, q.title(), x + 44, y + 4, faded ? INK_SOFT : INK, false);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
