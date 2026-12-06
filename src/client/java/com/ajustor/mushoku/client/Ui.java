package com.ajustor.mushoku.client;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;

/** Petits outils de dessin : les textes du mod s'écrivent sans ombre, pour rester lisibles. */
public final class Ui {
	private Ui() {
	}

	/** Un texte centré sur x, sans ombre. */
	public static void centered(GuiGraphicsExtractor graphics, Font font, Component text, int x, int y, int color) {
		graphics.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	public static void centered(GuiGraphicsExtractor graphics, Font font, String text, int x, int y, int color) {
		graphics.text(font, text, x - font.width(text) / 2, y, color, false);
	}

	public static void centered(GuiGraphicsExtractor graphics, Font font, net.minecraft.util.FormattedCharSequence text, int x, int y,
			int color) {
		graphics.text(font, text, x - font.width(text) / 2, y, color, false);
	}
}
