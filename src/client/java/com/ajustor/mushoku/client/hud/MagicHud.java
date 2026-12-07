package com.ajustor.mushoku.client.hud;

import com.ajustor.mushoku.client.chant.ChantController;
import com.ajustor.mushoku.client.chant.IncantationMatcher;
import com.ajustor.mushoku.client.voice.VoiceModels;
import com.ajustor.mushoku.client.voice.VoiceRecognizer;
import com.ajustor.mushoku.Mushoku;
import com.ajustor.mushoku.magic.DemonEye;
import com.ajustor.mushoku.magic.IncantationParser;
import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.chat.Style;
import net.minecraft.network.chat.TextColor;
import net.minecraft.util.FormattedCharSequence;

import java.util.List;

/**
 * Ce que le mage voit en jeu : sa réserve de mana et le sort préparé, en bas à gauche ; et pendant
 * l'incantation, le texte au milieu de l'écran, qui se dévoile mot à mot (récitation) ou s'illumine à
 * mesure qu'il est dit (voix).
 */
public final class MagicHud {
	private static final int BAR_WIDTH = 92;
	private static final int MANA = 0xFF3F7FFF;
	private static final int MANA_DARK = 0xFF1A2B5C;
	private static final int BACKDROP = 0xA0000000;
	private static final int SAID = 0xFFFFD35C;
	private static final int NEXT = 0xFFFFFFFF;
	private static final int TO_SAY = 0xFF8A8A9A;
	private static final int PANEL_WIDTH = 280;
	private static final Identifier DEMON_EYE = Mushoku.id("textures/gui/demon_eye.png");

	/** La réserve affichée glisse vers la vraie, pour que la barre ne saute pas. */
	private static float shownMana = -1;

	private MagicHud() {
	}

	public static void extract(GuiGraphicsExtractor graphics, DeltaTracker delta) {
		Minecraft mc = Minecraft.getInstance();
		if (mc.player == null) {
			return;
		}
		MagicData data = MagicState.get(mc.player);
		Font font = mc.font;
		int height = graphics.guiHeight();
		int width = graphics.guiWidth();
		manaBar(graphics, font, data, 6, height - 16);
		if (DemonEye.has(mc.player)) {
			// L'œil de Kishirika, au-dessus de la barre de mana.
			graphics.blit(RenderPipelines.GUI_TEXTURED, DEMON_EYE, BAR_WIDTH - 12, height - 30, 0, 0, 18, 18, 18, 18);
		}
		selectedSpell(graphics, font, data, 6, height - 28);
		technique(graphics, font, mc, 6, height - 40);
		if (ChantController.active()) {
			chant(graphics, font, width, height);
		}
		if (VoiceModels.downloading != null) {
			String pct = Math.round(Math.max(0, VoiceModels.progress) * 100) + "%";
			graphics.text(font, Component.translatable("voice.mushoku.downloading", VoiceModels.downloading.code(), pct),
					6, 6, 0xFFFFFFFF, false);
		}
	}

	private static void manaBar(GuiGraphicsExtractor graphics, Font font, MagicData data, int x, int y) {
		float target = data.mana();
		shownMana = shownMana < 0 ? target : shownMana + (target - shownMana) * 0.25f;
		float ratio = data.maxMana() <= 0 ? 0 : Math.clamp(shownMana / data.maxMana(), 0, 1);
		graphics.fill(x - 1, y - 1, x + BAR_WIDTH + 1, y + 6, BACKDROP);
		graphics.fill(x, y, x + BAR_WIDTH, y + 5, MANA_DARK);
		graphics.fillGradient(x, y, x + Math.round(BAR_WIDTH * ratio), y + 5, 0xFF7FB2FF, MANA);
		String value = Math.round(data.mana()) + " / " + Math.round(data.maxMana());
		graphics.text(font, value, x + BAR_WIDTH + 4, y - 1, 0xFFB8D0FF, false);
	}

	private static void selectedSpell(GuiGraphicsExtractor graphics, Font font, MagicData data, int x, int y) {
		Spell spell = data.spell(data.selected()).orElse(null);
		if (spell == null) {
			return;
		}
		Component name = spell.displayName().copy().withColor(spell.element().color());
		graphics.text(font, name, x, y, 0xFFFFFFFF, false);
		// Un petit losange violet : ce sort peut se lancer sans incantation.
		if (data.mastery(spell.id()) >= MagicData.SILENT_THRESHOLD) {
			int w = font.width(name);
			graphics.text(font, "◆", x + w + 3, y, 0xFFC890FF, false);
		}
	}

	/** La technique d'épée prête, au-dessus du sort, quand on tient une épée. */
	private static void technique(GuiGraphicsExtractor graphics, Font font, Minecraft mc, int x, int y) {
		if (!com.ajustor.mushoku.sword.SwordArts.holdsSword(mc.player)) {
			return;
		}
		com.ajustor.mushoku.sword.SwordData sword = com.ajustor.mushoku.sword.SwordArts.get(mc.player);
		sword.ready().ifPresent(t -> graphics.text(font, Component.literal("⚔ ").append(t.displayName())
				.append(Component.literal(" " + Math.round(sword.mastery(t)) + "%").withColor(0xFF9A927E))
				.append(Component.translatable("sword.mushoku.aura_hud", Math.round(com.ajustor.mushoku.sword.SwordArts.aura(sword) * 100)).withColor(0xFFFFB060))
				.withColor(t.style().color()), x, y, 0xFFFFFFFF, false));
	}

	private static void chant(GuiGraphicsExtractor graphics, Font font, int width, int height) {
		Spell spell = ChantController.spell();
		IncantationMatcher matcher = ChantController.matcher();
		if (spell == null || matcher == null) {
			return;
		}
		boolean voice = ChantController.mode() == ChantController.Mode.VOICE;
		int done = ChantController.wordsDone();
		MutableComponent text = Component.empty();
		int index = 0;
		for (String token : ChantController.text().split("\\s+")) {
			int count = IncantationParser.words(token).size();
			int color;
			if (voice) {
				boolean said = count > 0 && index < matcher.expected().size() && matcher.matched(index);
				color = said ? SAID : index == done ? NEXT : TO_SAY;
			} else {
				// Récitation : les mots apparaissent un à un ; ceux à venir restent à peine visibles.
				color = index < done ? SAID : index == done ? NEXT : 0x30FFFFFF;
			}
			text.append(Component.literal(token + " ").withStyle(Style.EMPTY.withColor(TextColor.fromRgb(color & 0xFFFFFF))));
			index += count;
		}
		List<FormattedCharSequence> lines = font.split(text, PANEL_WIDTH);
		int lineHeight = font.lineHeight + 2;
		int top = height / 2 + 30;
		int panelHeight = lines.size() * lineHeight + 26;
		int left = width / 2 - PANEL_WIDTH / 2 - 8;
		graphics.fill(left, top - 16, left + PANEL_WIDTH + 16, top + panelHeight - 10, BACKDROP);
		graphics.outline(left, top - 16, PANEL_WIDTH + 16, panelHeight + 6, (spell.element().color() & 0xFFFFFF) | 0x80000000);
		com.ajustor.mushoku.client.Ui.centered(graphics, font, spell.displayName().copy().withColor(spell.element().color()), width / 2, top - 12, 0xFFFFFFFF);
		for (int i = 0; i < lines.size(); i++) {
			com.ajustor.mushoku.client.Ui.centered(graphics, font, lines.get(i), width / 2, top + i * lineHeight, 0xFFFFFFFF);
		}
		// La progression, et pour la voix, le volume du micro.
		int barY = top + lines.size() * lineHeight + 2;
		int total = Math.max(1, matcher.expected().size());
		int filled = Math.round(PANEL_WIDTH * Math.min(1f, (float) done / total));
		graphics.fill(left + 8, barY, left + 8 + PANEL_WIDTH, barY + 2, 0xFF303040);
		graphics.fill(left + 8, barY, left + 8 + filled, barY + 2, spell.element().color());
		if (voice) {
			int meter = Math.round(60 * VoiceRecognizer.level());
			graphics.text(font, "🎤", left + 8, barY + 5, 0xFFFFFFFF, false);
			graphics.fill(left + 20, barY + 8, left + 80, barY + 10, 0xFF303040);
			graphics.fill(left + 20, barY + 8, left + 20 + meter, barY + 10, 0xFF60E060);
		} else {
			graphics.text(font, Component.translatable("chant.mushoku.reciting"), left + 8, barY + 5, 0xFFA0A0B0, false);
		}
	}
}
