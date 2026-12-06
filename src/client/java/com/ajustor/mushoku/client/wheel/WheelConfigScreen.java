package com.ajustor.mushoku.client.wheel;

import com.ajustor.mushoku.network.MkNetwork;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Ranger la roue de choix rapide : on choisit une case de la roue à gauche, puis un sort ou une technique
 * dans la liste à droite pour l'y mettre. Clic droit sur une case pour la vider. « Terminé » enregistre.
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
			// On part de ce que montre la roue, valeurs par défaut comprises.
			slots = new ArrayList<>();
			for (Optional<Wheel.Entry> e : Wheel.entries(minecraft.player)) {
				slots.add(e.map(Wheel.Entry::id).orElse(""));
			}
		}
		available = Wheel.available(minecraft.player);
		int bottom = top() + PANEL_H - 24;
		addRenderableWidget(Button.builder(Component.translatable("wheel.mushoku.clear"), b -> {
			slots.replaceAll(s -> "");
		}).bounds(left() + 8, bottom, 90, 20).build());
		addRenderableWidget(Button.builder(Component.translatable("gui.done"), b -> onClose())
				.bounds(left() + PANEL_W - 98, bottom, 90, 20).build());
	}

	/** Ce que le joueur a rangé, à envoyer au serveur. */
	public List<String> slots() {
		return List.copyOf(slots);
	}

	public void assign(int slot, String id) {
		slots.set(slot, id);
	}

	@Override
	public void onClose() {
		ClientPlayNetworking.send(new MkNetwork.SetWheel(List.copyOf(slots)));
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
		for (int i = 0; i < Wheel.SLOTS; i++) {
			double[] c = Wheel.slotCenter(i, Wheel.SLOTS, RADIUS);
			int x = cx + (int) c[0] - BOX_W / 2, y = cy + (int) c[1] - BOX_H / 2;
			Optional<Wheel.Entry> entry = Wheel.resolve(minecraft.player, slots.get(i));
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
			boolean placed = slots.contains(e.id());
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
					slots.set(i, "");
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
				// Une même chose n'occupe qu'une case : on la déplace.
				slots.replaceAll(s -> s.equals(id) ? "" : s);
				slots.set(selected, id);
				selected = (selected + 1) % Wheel.SLOTS;
				return true;
			}
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, Math.max(0, available.size() - rows()));
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}
}
