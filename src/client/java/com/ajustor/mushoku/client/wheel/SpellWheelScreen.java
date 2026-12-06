package com.ajustor.mushoku.client.wheel;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;

/**
 * La roue de choix rapide, ouverte tant que sa touche est tenue : on vise une case avec la souris, et on
 * relâche la touche (ou on clique) pour la prendre. Un appui bref laisse la roue ouverte jusqu'au clic.
 */
public class SpellWheelScreen extends Screen {
	private static final int RADIUS = 78;
	private static final int BOX_W = 104;
	private static final int BOX_H = 18;
	private static final int DEAD_ZONE = 22;

	private final KeyMapping key;
	private List<Optional<Wheel.Entry>> entries = List.of();
	private int hovered = -1;
	/** Ticks passés ouverte : un relâchement très rapide est un simple appui, qui laisse la roue ouverte. */
	private int age;

	public SpellWheelScreen(KeyMapping key) {
		super(Component.translatable("wheel.mushoku.title"));
		this.key = key;
	}

	@Override
	protected void init() {
		entries = Wheel.entries(minecraft.player);
	}

	@Override
	public void tick() {
		age++;
	}

	@Override
	public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
		int cx = width / 2, cy = height / 2;
		hovered = Wheel.slotAt(mouseX - cx, mouseY - cy, Wheel.SLOTS, DEAD_ZONE);
		graphics.fill(0, 0, width, height, 0x60000000);
		// Le moyeu : la case visée, en grand.
		graphics.fill(cx - 20, cy - 20, cx + 20, cy + 20, 0xA0101018);
		graphics.outline(cx - 20, cy - 20, 40, 40, 0xFF6B5A3A);
		for (int i = 0; i < Wheel.SLOTS; i++) {
			double[] c = Wheel.slotCenter(i, Wheel.SLOTS, RADIUS);
			int x = cx + (int) c[0] - BOX_W / 2, y = cy + (int) c[1] - BOX_H / 2;
			Optional<Wheel.Entry> entry = entries.get(i);
			boolean over = i == hovered;
			int border = entry.map(e -> e.color()).orElse(0xFF4A4A4A);
			graphics.fill(x, y, x + BOX_W, y + BOX_H, over ? 0xE0302820 : 0xC0141018);
			graphics.outline(x, y, BOX_W, BOX_H, over ? 0xFFFFD35C : (border & 0xFFFFFF) | 0xA0000000);
			if (entry.isPresent()) {
				Wheel.Entry e = entry.get();
				graphics.fill(x + 3, y + 3, x + 6, y + BOX_H - 3, e.color());
				String name = font.plainSubstrByWidth(e.name().getString(), BOX_W - (e.technique() ? 22 : 12));
				graphics.text(font, name, x + 9, y + 5, over ? 0xFFFFFFFF : 0xFFE8DCC0, false);
				if (e.technique()) {
					graphics.text(font, "⚔", x + BOX_W - 9, y + 5, e.color(), false);
				}
			} else {
				com.ajustor.mushoku.client.Ui.centered(graphics, font, Component.literal("—"), x + BOX_W / 2, y + 5, 0xFF6A6A6A);
			}
		}
		Component center = hovered >= 0 && entries.get(hovered).isPresent()
				? entries.get(hovered).get().name()
				: Component.translatable("wheel.mushoku.hint");
		com.ajustor.mushoku.client.Ui.centered(graphics, font, center, cx, cy + RADIUS + BOX_H + 6, 0xFFFFFFFF);
		super.extractRenderState(graphics, mouseX, mouseY, a);
	}

	/** Prend la case visée, s'il y en a une, et ferme la roue. */
	private void confirm() {
		if (hovered >= 0 && entries.get(hovered).isPresent()) {
			Wheel.choose(minecraft.player, entries.get(hovered).get());
		}
		onClose();
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (key.matches(event)) {
			if (age > 3 || hovered >= 0) {
				confirm();
			}
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (key.matchesMouse(event) && (age > 3 || hovered >= 0)) {
			confirm();
			return true;
		}
		return super.mouseReleased(event);
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (!key.matchesMouse(event)) {
			confirm();
			return true;
		}
		return super.mouseClicked(event, doubleClick);
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Pour les tests : viser une case. */
	public int hovered() {
		return hovered;
	}
}
