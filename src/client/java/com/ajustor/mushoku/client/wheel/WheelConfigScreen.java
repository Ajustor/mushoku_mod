package com.ajustor.mushoku.client.wheel;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ranger les roues de choix rapide : on choisit une case de la roue à gauche, puis un sort ou une technique
 * dans la liste à droite pour l'y mettre. Clic droit sur une case pour la vider. La molette sur la roue (ou
 * les flèches) passe d'une roue à l'autre ; après la dernière, une roue vide. « Terminé » enregistre.
 */
public class WheelConfigScreen extends Screen {
	private static final int RADIUS = 72;
	private static final int BOX_W = 90;
	private static final int BOX_H = 16;
	private static final int ROW = 13;
	private static final int LIST_W = 150;
	private static final int PANEL_W = 420;
	private static final int PANEL_H = 220;

	private final Screen parent;
	private List<String> slots;
	private List<Wheel.Entry> available = List.of();
	private int selected;
	private int scroll;
	private int wheel;

	public WheelConfigScreen(Screen parent) {
		super(Component.translatable("wheel.mushoku.config"));
		this.parent = parent;
	}

	private int left() {
		return width / 2 - PANEL_W / 2;
	}

	private int top() {
		return Math.max(8, height / 2 - PANEL_H / 2);
	}

	private int wheelX() {
		return left() + 126;
	}

	private int wheelY() {
		return top() + 116;
	}

	private int listX() {
		return left() + PANEL_W - LIST_W - 8;
	}

	private int listTop() {
		return top() + 34;
	}

	private int rows() {
		return (PANEL_H - 34 - 30) / ROW;
	}

	@Override
	protected void init() {
		if (slots == null) {
			// On part de ce que montrent les roues, valeurs par défaut comprises.
			slots = new ArrayList<>(Wheel.filled(minecraft.player));
			wheel = Math.clamp(Wheel.shown(), 0, wheelCount() - 1);
		}
		available = Wheel.available(minecraft.player);
		int bottom = top() + PANEL_H - 24;
		addRenderableWidget(Button.builder(Component.translatable("wheel.mushoku.clear"), b -> {
			for (int i = 0; i < Wheel.SLOTS; i++) {
				set(i, "");
			}
		}).bounds(left() + 8, bottom, 62, 20).build());
		// Sous la roue : passer à une autre.
		addRenderableWidget(Button.builder(Component.literal("<"), b -> turn(-1)).bounds(wheelX() - 50, bottom, 20, 20).build());
		addRenderableWidget(Button.builder(Component.literal(">"), b -> turn(1)).bounds(wheelX() + 30, bottom, 20, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(left() + PANEL_W - 98, bottom, 90, 20).build());
	}

	/** Ce que le joueur a rangé, à envoyer au serveur. */
	public List<String> slots() {
		return List.copyOf(slots);
	}

	public void assign(int slot, String id) {
		set(slot, id);
	}

	/** Les roues qu'on peut parcourir : celles rangées, et une vide au bout. */
	private int wheelCount() {
		return Math.min(Wheel.wheels(slots) + 1, Wheel.WHEELS);
	}

	private void turn(int delta) {
		wheel = Math.clamp(wheel + delta, 0, wheelCount() - 1);
	}

	private String get(int place) {
		int at = wheel * Wheel.SLOTS + place;
		return at < slots.size() ? slots.get(at) : "";
	}

	private void set(int place, String id) {
		int at = wheel * Wheel.SLOTS + place;
		while (slots.size() <= at) {
			slots.add("");
		}
		slots.set(at, id);
	}

	@Override
	public void onClose() {
		Wheel.save(slots);
		Wheel.show(wheel);
		minecraft.gui.setScreen(parent);
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int x0 = left(), y0 = top();
		graphics.fill(x0, y0, x0 + PANEL_W, y0 + PANEL_H, 0xF0201A14);
		graphics.outline(x0, y0, PANEL_W, PANEL_H, 0xFF6B5A3A);
		graphics.text(font, title, x0 + 8, y0 + 8, 0xFFFFD35C, false);
		graphics.text(font, Component.translatable("wheel.mushoku.config_hint"), x0 + 8, y0 + 18, 0xFF9A927E, false);

		// La roue.
		int cx = wheelX(), cy = wheelY();
		com.ajustor.mushoku.client.Ui.centered(graphics, font, Component.translatable("wheel.mushoku.page", wheel + 1, wheelCount()),
				cx, top() + PANEL_H - 18, 0xFFE8DCC0);
		for (int i = 0; i < Wheel.SLOTS; i++) {
			double[] c = Wheel.slotCenter(i, Wheel.SLOTS, RADIUS);
			int x = cx + (int) c[0] - BOX_W / 2, y = cy + (int) c[1] - BOX_H / 2;
			Optional<Wheel.Entry> entry = Wheel.resolve(minecraft.player, get(i));
			boolean sel = i == selected;
			boolean over = mouseX >= x && mouseX < x + BOX_W && mouseY >= y && mouseY < y + BOX_H;
			graphics.fill(x, y, x + BOX_W, y + BOX_H, sel ? 0xE0403420 : over ? 0xD0282018 : 0xC0141018);
			graphics.outline(x, y, BOX_W, BOX_H, sel ? 0xFFFFD35C : 0x806B5A3A);
			if (entry.isPresent()) {
				graphics.fill(x + 3, y + 3, x + 6, y + BOX_H - 3, entry.get().color());
				graphics.text(font, font.plainSubstrByWidth(entry.get().name().getString(), BOX_W - 12), x + 9, y + 4, 0xFFE8DCC0, false);
			} else {
				com.ajustor.mushoku.client.Ui.centered(graphics, font, Component.literal(String.valueOf(i + 1)), x + BOX_W / 2, y + 4, 0xFF6A6A6A);
			}
		}

		// La liste de ce qu'on peut y mettre.
		int lx = listX(), ly = listTop();
		graphics.fill(lx - 2, ly - 2, lx + LIST_W, ly + rows() * ROW, 0x60000000);
		if (available.isEmpty()) {
			graphics.textWithWordWrap(font, Component.translatable("wheel.mushoku.nothing"), lx, ly, LIST_W - 4, 0xFF9A927E, false);
		}
		for (int i = 0; i < rows() && i + scroll < available.size(); i++) {
			Wheel.Entry e = available.get(i + scroll);
			int y = ly + i * ROW;
			boolean over = mouseX >= lx && mouseX < lx + LIST_W && mouseY >= y && mouseY < y + ROW;
			if (over) {
				graphics.fill(lx - 2, y - 1, lx + LIST_W, y + ROW - 1, 0x30FFFFFF);
			}
			graphics.fill(lx, y + 2, lx + 4, y + 6, e.color());
			boolean placed = slots.subList(Math.min(slots.size(), wheel * Wheel.SLOTS), Math.min(slots.size(), (wheel + 1) * Wheel.SLOTS))
					.contains(e.id());
			String name = font.plainSubstrByWidth(e.name().getString(), LIST_W - 22);
			graphics.text(font, name, lx + 8, y, placed ? 0xFFFFD35C : 0xFFE8DCC0, false);
			if (e.technique()) {
				graphics.text(font, "⚔", lx + LIST_W - 10, y, e.color(), false);
			}
		}
		super.extractRenderState(graphics, mouseX, mouseY, a);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		double mx = event.x(), my = event.y();
		int cx = wheelX(), cy = wheelY();
		for (int i = 0; i < Wheel.SLOTS; i++) {
			double[] c = Wheel.slotCenter(i, Wheel.SLOTS, RADIUS);
			int x = cx + (int) c[0] - BOX_W / 2, y = cy + (int) c[1] - BOX_H / 2;
			if (mx >= x && mx < x + BOX_W && my >= y && my < y + BOX_H) {
				if (event.button() == 1) {
					set(i, "");
				}
				selected = i;
				return true;
			}
		}
		int lx = listX(), ly = listTop();
		if (mx >= lx && mx < lx + LIST_W && my >= ly && my < ly + rows() * ROW) {
			int i = (int) ((my - ly) / ROW) + scroll;
			if (i >= 0 && i < available.size()) {
				String id = available.get(i).id();
				// Une même chose n'occupe qu'une case d'une roue : on la déplace.
				for (int k = 0; k < Wheel.SLOTS; k++) {
					if (get(k).equals(id)) {
						set(k, "");
					}
				}
				set(selected, id);
				selected = (selected + 1) % Wheel.SLOTS;
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (x < listX() - 8) {
			// Sur la roue : on passe à une autre.
			if (scrollY != 0) {
				turn(scrollY < 0 ? 1 : -1);
			}
			return true;
		}
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, available.size() - rows()));
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
