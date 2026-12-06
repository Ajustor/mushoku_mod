package com.ajustor.mushoku.client.screen;

import com.ajustor.mushoku.magic.Element;
import com.ajustor.mushoku.network.MkNetwork;
import com.ajustor.mushoku.race.Race;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.Map;

/**
 * Le choix de la race, à la première venue : la liste des six races à gauche, et à droite la fiche
 * de celle qu'on survole (ou qu'on a choisie) : son histoire, son corps, son mana et ses écoles de
 * prédilection. Tout est mis en page à la largeur de l'écran, rien ne déborde. Le choix est définitif
 * (seul un opérateur peut le changer).
 */
public class RaceScreen extends Screen {
	private static final int LIST_W = 110;
	private static final int PANEL_MAX_W = 240;
	private static final int TOP = 40;
	private Race chosen;
	private Button confirm;

	public RaceScreen() {
		super(Component.translatable("race.mushoku.title"));
	}

	@Override
	protected void init() {
		confirm = addRenderableWidget(Button.builder(Component.translatable("race.mushoku.confirm"), b -> {
			if (chosen != null) {
				ClientPlayNetworking.send(new MkNetwork.ChooseRace(chosen));
				onClose();
			}
		}).bounds(width / 2 - 60, height - 26, 120, 20).build());
		confirm.active = chosen != null;
	}

	private int panelW() {
		return Math.max(120, Math.min(PANEL_MAX_W, width - LIST_W - 30));
	}

	private int listX() {
		return width / 2 - (LIST_W + 8 + panelW()) / 2;
	}

	private int panelX() {
		return listX() + LIST_W + 8;
	}

	private int bottom() {
		return height - 32;
	}

	private int entryH() {
		return Math.max(12, Math.min(24, (bottom() - TOP) / Race.values().length - 2));
	}

	private int entryY(int i) {
		return TOP + i * (entryH() + 2);
	}

	private Race hovered(double mouseX, double mouseY) {
		int x = listX();
		Race[] races = Race.values();
		for (int i = 0; i < races.length; i++) {
			int y = entryY(i);
			if (mouseX >= x && mouseX < x + LIST_W && mouseY >= y && mouseY < y + entryH()) {
				return races[i];
			}
		}
		return null;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		super.extractRenderState(graphics, mouseX, mouseY, a);
		com.ajustor.mushoku.client.Ui.centered(graphics, font, title, width / 2, 10, 0xFFFFE0A0);
		Component subtitle = Component.translatable("race.mushoku.subtitle");
		if (font.width(subtitle) <= width - 20) {
			com.ajustor.mushoku.client.Ui.centered(graphics, font, subtitle, width / 2, 23, 0xFFA0A0A0);
		}

		Race over = hovered(mouseX, mouseY);
		Race[] races = Race.values();
		int lx = listX();
		int h = entryH();
		for (int i = 0; i < races.length; i++) {
			Race race = races[i];
			int y = entryY(i);
			boolean selected = race == chosen;
			graphics.fill(lx, y, lx + LIST_W, y + h, selected ? 0xD0303860 : race == over ? 0xC0282838 : 0xB0101018);
			graphics.outline(lx, y, LIST_W, h, selected ? 0xFFFFD35C : race == over ? 0xFF9CC8FF : 0xFF404050);
			graphics.text(font, race.displayName(), lx + 6, y + (h - 8) / 2, selected ? 0xFFFFD35C : 0xFFFFFFFF, false);
		}

		Race shown = over != null ? over : chosen;
		int px = panelX(), pw = panelW(), top = TOP, bottom = bottom();
		graphics.fill(px, top, px + pw, bottom, 0xC00C0C14);
		graphics.outline(px, top, pw, bottom - top, 0xFF404050);
		if (shown == null) {
			graphics.textWithWordWrap(font, Component.translatable("race.mushoku.hint"), px + 8, top + 8, pw - 16,
					0xFF808090, false);
			return;
		}
		int x = px + 8, w = pw - 16, y = top + 7;
		graphics.text(font, shown.displayName(), x, y, 0xFFFFE0A0, false);
		y += 13;
		graphics.textWithWordWrap(font, shown.description(), x, y, w, 0xFFB8B8C0, false);
		y += font.split(shown.description(), w).size() * 9 + 6;

		y = stat(graphics, x, y, Component.translatable("race.mushoku.mana", shown.baseMana()), 0xFF7FB2FF);
		y = stat(graphics, x, y, Component.translatable("race.mushoku.regen", percent(shown.regen() - 1)),
				tone(shown.regen() - 1));
		y = stat(graphics, x, y, Component.translatable("race.mushoku.health", signed(shown.extraHealth())),
				tone(shown.extraHealth()));
		if (shown.speed() != 0) {
			y = stat(graphics, x, y, Component.translatable("race.mushoku.speed", percent(shown.speed())), tone(shown.speed()));
		}
		if (shown.scale() != 1) {
			y = stat(graphics, x, y, Component.translatable("race.mushoku.size", percent(shown.scale() - 1)), 0xFFD0D0D0);
		}
		if (shown.attack() != 0) {
			y = stat(graphics, x, y, Component.translatable("race.mushoku.attack", signed(shown.attack())), tone(shown.attack()));
		}
		if (shown.learning() != 1) {
			y = stat(graphics, x, y, Component.translatable("race.mushoku.learning_rate", percent(shown.learning() - 1)),
					0xFFFFD35C);
		}
		y += 4;
		if (y + 9 < bottom) {
			graphics.text(font, Component.translatable("race.mushoku.affinities"), x, y, 0xFFE0E0E0, false);
			y += 11;
		}
		if (shown.affinities().isEmpty() && y + 9 < bottom) {
			graphics.text(font, Component.translatable("race.mushoku.affinities.none"), x + 4, y, 0xFF808090, false);
		}
		// Une affinité par ligne, sur deux colonnes si la place manque en hauteur.
		int col = 0, rowY = y;
		for (Map.Entry<Element, Float> e : shown.affinities().entrySet()) {
			Component label = e.getKey().displayName().copy().append(" " + percent(e.getValue()));
			int cx = x + 4 + col * (w / 2);
			if (rowY + 9 >= bottom) {
				if (col == 1) {
					break;
				}
				col = 1;
				rowY = y;
				cx = x + 4 + w / 2;
			}
			graphics.text(font, label, cx, rowY, e.getKey().color(), false);
			rowY += 10;
		}
	}

	private int stat(GuiGraphicsExtractor graphics, int x, int y, Component text, int color) {
		if (y + 9 < bottom()) {
			graphics.text(font, text, x, y, color, false);
		}
		return y + 10;
	}

	private static int tone(float value) {
		return value > 0 ? 0xFF8FE88F : value < 0 ? 0xFFFF8F8F : 0xFFD0D0D0;
	}

	private static String percent(float fraction) {
		int p = Math.round(fraction * 100);
		return (p >= 0 ? "+" : "") + p + " %";
	}

	private static String signed(int value) {
		return value >= 0 ? "+" + value : String.valueOf(value);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		Race race = hovered(event.x(), event.y());
		if (race != null) {
			chosen = race;
			confirm.active = true;
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
