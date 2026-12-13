package com.ajustor.mushoku.client.wheel;

import com.ajustor.mushoku.client.Ui;
import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;

import java.util.List;
import java.util.Optional;

/**
 * Les roues de choix rapide, ouvertes tant que leur touche est tenue : on vise une case avec la souris, et
 * on relâche la touche (ou on clique) pour la prendre. Un appui bref laisse la roue ouverte jusqu'au clic.
 * Les chiffres 1 à 8 choisissent sans viser. La molette passe d'une roue à l'autre ; après la dernière, une
 * roue vide attend qu'on y range quelque chose. Le clic droit tenu emporte une case : on la pose sur une
 * autre (elles s'échangent), sur cette roue ou sur une autre, molette en main.
 * Le jeu ne s'arrête pas pendant qu'on choisit.
 */
public class SpellWheelScreen extends Screen {
	private static final int RADIUS = 78;
	private static final int BOX_W = 104;
	private static final int BOX_H = 18;
	private static final int DEAD_ZONE = 22;
	/** Un clic droit qui bouge moins que ça choisit, au lieu d'emporter la case. */
	private static final double DRAG_START = 4;

	private final KeyMapping key;
	/** Toutes les cases, roue après roue. */
	private List<String> slots = List.of();
	private int wheel;
	private int hovered = -1;
	/** La case emportée au clic droit (sa place dans {@link #slots}), ou -1. */
	private int dragged = -1;
	private boolean dragMoved;
	private double dragFromX;
	private double dragFromY;
	/** Ticks passés ouverte : un relâchement très rapide est un simple appui, qui laisse la roue ouverte. */
	private int age;

	public SpellWheelScreen(KeyMapping key) {
		super(Component.translatable("wheel.mushoku.title"));
		this.key = key;
	}

	@Override
	protected void init() {
		slots = Wheel.filled(minecraft.player);
		wheel = Math.clamp(Wheel.shown(), 0, wheelCount() - 1);
	}

	/** Les roues qu'on peut parcourir : celles rangées, et une vide au bout pour en commencer une autre. */
	private int wheelCount() {
		return Math.min(Wheel.wheels(slots) + 1, Wheel.WHEELS);
	}

	private Optional<Wheel.Entry> at(int index) {
		return index >= 0 && index < slots.size() ? Wheel.resolve(minecraft.player, slots.get(index)) : Optional.empty();
	}

	private int index(int place) {
		return place < 0 ? -1 : wheel * Wheel.SLOTS + place;
	}

	private boolean dragging() {
		return dragged >= 0 && dragMoved;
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
		// Le moyeu.
		graphics.fill(cx - 20, cy - 20, cx + 20, cy + 20, 0xA0101018);
		graphics.outline(cx - 20, cy - 20, 40, 40, 0xFF6B5A3A);
		for (int i = 0; i < Wheel.SLOTS; i++) {
			double[] c = Wheel.slotCenter(i, Wheel.SLOTS, RADIUS);
			int x = cx + (int) c[0] - BOX_W / 2, y = cy + (int) c[1] - BOX_H / 2;
			int index = index(i);
			Optional<Wheel.Entry> entry = dragging() && index == dragged ? Optional.empty() : at(index);
			boolean over = i == hovered;
			int border = entry.map(Wheel.Entry::color).orElse(0xFF4A4A4A);
			graphics.fill(x, y, x + BOX_W, y + BOX_H, over ? 0xE0302820 : 0xC0141018);
			graphics.outline(x, y, BOX_W, BOX_H, over ? 0xFFFFD35C : (border & 0xFFFFFF) | 0xA0000000);
			graphics.text(font, String.valueOf(i + 1), x - 7, y + 5, 0xFF8A8270, true);
			if (entry.isPresent()) {
				box(graphics, entry.get(), x, y, over);
			} else {
				Ui.centered(graphics, font, Component.literal("—"), x + BOX_W / 2, y + 5, 0xFF6A6A6A);
			}
		}
		if (dragging()) {
			at(dragged).ifPresent(e -> {
				graphics.fill(mouseX - BOX_W / 2, mouseY - BOX_H / 2, mouseX + BOX_W / 2, mouseY + BOX_H / 2, 0xE0302820);
				graphics.outline(mouseX - BOX_W / 2, mouseY - BOX_H / 2, BOX_W, BOX_H, 0xFF9CC8FF);
				box(graphics, e, mouseX - BOX_W / 2, mouseY - BOX_H / 2, true);
			});
		}
		Ui.centered(graphics, font, Component.literal((wheel + 1) + "/" + wheelCount()), cx, cy - 4, 0xFFE8DCC0);
		Optional<Wheel.Entry> pointed = dragging() ? at(dragged) : at(index(hovered));
		Component center = pointed.map(Wheel.Entry::name).orElse(Component.translatable("wheel.mushoku.hint"));
		Ui.centered(graphics, font, center, cx, cy + RADIUS + BOX_H + 6, 0xFFFFFFFF);
		Ui.centered(graphics, font, Component.translatable("wheel.mushoku.hint.arrange"), cx, cy + RADIUS + BOX_H + 18, 0xFFA8A8A8);
		super.extractRenderState(graphics, mouseX, mouseY, a);
	}

	private void box(GuiGraphicsExtractor graphics, Wheel.Entry e, int x, int y, boolean over) {
		graphics.fill(x + 3, y + 3, x + 6, y + BOX_H - 3, e.color());
		String name = font.plainSubstrByWidth(e.name().getString(), BOX_W - (e.technique() ? 22 : 12));
		graphics.text(font, name, x + 9, y + 5, over ? 0xFFFFFFFF : 0xFFE8DCC0, false);
		if (e.technique()) {
			graphics.text(font, "⚔", x + BOX_W - 9, y + 5, e.color(), false);
		}
	}

	/** Prend la case, s'il y a quelque chose dedans, et ferme la roue. */
	private void choose(int index) {
		Optional<Wheel.Entry> entry = at(index);
		onClose();
		entry.ifPresent(e -> Wheel.choose(minecraft.player, e));
	}

	/** Pose la case emportée sur cette place de la roue affichée : les deux s'échangent. */
	private void drop(int place) {
		int from = dragged;
		dragged = -1;
		if (from < 0 || place < 0 || index(place) == from) {
			return;
		}
		slots = Wheel.swap(slots, from, index(place));
		Wheel.save(slots);
	}

	@Override
	public void onClose() {
		Wheel.show(wheel);
		super.onClose();
	}

	@Override
	public boolean keyReleased(KeyEvent event) {
		if (key.matches(event)) {
			if (dragging()) {
				// On lâche la touche la case en main : elle est posée, rien n'est choisi.
				drop(hovered);
				onClose();
			} else if (age > 3 || hovered >= 0) {
				choose(index(hovered));
			}
			return true;
		}
		return super.keyReleased(event);
	}

	@Override
	public boolean keyPressed(KeyEvent event) {
		if (event.key() >= InputConstants.KEY_1 && event.key() < InputConstants.KEY_1 + Wheel.SLOTS) {
			choose(index(event.key() - InputConstants.KEY_1));
			return true;
		}
		return super.keyPressed(event);
	}

	@Override
	public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
		if (scrollY != 0) {
			wheel = Math.clamp(wheel + (scrollY < 0 ? 1 : -1), 0, wheelCount() - 1);
		}
		return true;
	}

	@Override
	public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
		if (key.matchesMouse(event)) {
			return super.mouseClicked(event, doubleClick);
		}
		int place = Wheel.slotAt(event.x() - width / 2.0, event.y() - height / 2.0, Wheel.SLOTS, DEAD_ZONE);
		if (place < 0) {
			onClose();
			return true;
		}
		if (event.button() == InputConstants.MOUSE_BUTTON_RIGHT) {
			// Peut-être un choix, peut-être un rangement : on le saura au relâcher.
			dragged = index(place);
			dragMoved = false;
			dragFromX = event.x();
			dragFromY = event.y();
			return true;
		}
		choose(index(place));
		return true;
	}

	@Override
	public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
		if (dragged >= 0 && Math.hypot(event.x() - dragFromX, event.y() - dragFromY) >= DRAG_START) {
			dragMoved = true;
		}
		return true;
	}

	@Override
	public boolean mouseReleased(MouseButtonEvent event) {
		if (key.matchesMouse(event) && !dragging() && (age > 3 || hovered >= 0)) {
			choose(index(hovered));
			return true;
		}
		if (event.button() != InputConstants.MOUSE_BUTTON_RIGHT || dragged < 0) {
			return super.mouseReleased(event);
		}
		if (dragMoved) {
			drop(Wheel.slotAt(event.x() - width / 2.0, event.y() - height / 2.0, Wheel.SLOTS, DEAD_ZONE));
		} else {
			choose(dragged);
		}
		dragged = -1;
		return true;
	}

	@Override
	public boolean isPauseScreen() {
		return false;
	}

	/** Pour les tests : viser une case. */
	public int hovered() {
		return hovered;
	}

	/** Pour les tests : la roue affichée. */
	public int wheel() {
		return wheel;
	}
}
