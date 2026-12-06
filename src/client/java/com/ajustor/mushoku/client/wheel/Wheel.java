package com.ajustor.mushoku.client.wheel;

import com.ajustor.mushoku.magic.MagicData;
import com.ajustor.mushoku.magic.MagicState;
import com.ajustor.mushoku.magic.Spell;
import com.ajustor.mushoku.network.MkNetwork;
import com.ajustor.mushoku.registry.MkAttachments;
import com.ajustor.mushoku.sword.SwordArts;
import com.ajustor.mushoku.sword.SwordData;
import com.ajustor.mushoku.sword.Technique;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * La roue de choix rapide : huit cases, chacune un sort ou une technique d'épée. Tant que le joueur ne l'a
 * pas rangée, elle se remplit seule avec ses premiers sorts puis ses techniques.
 */
public final class Wheel {
	public static final int SLOTS = MkNetwork.SetWheel.SLOTS;

	/** Ce qu'une case contient : son id (« sword:… » pour une technique), son nom, sa couleur. */
	public record Entry(String id, Component name, int color) {
		public boolean technique() {
			return id.startsWith(Technique.WHEEL_PREFIX);
		}
	}

	private Wheel() {
	}

	/** Tout ce que le joueur peut mettre dans la roue : ses sorts, puis ses techniques. */
	public static List<Entry> available(Player player) {
		List<Entry> list = new ArrayList<>();
		for (Spell spell : MagicState.get(player).knownSpells()) {
			list.add(new Entry(spell.id(), spell.displayName(), spell.element().color()));
		}
		for (Technique t : SwordArts.get(player).techniques()) {
			list.add(new Entry(Technique.WHEEL_PREFIX + t.id(), t.displayName(), t.style().color()));
		}
		return list;
	}

	/** Une case de la roue, si ce qu'elle contient est toujours connu. */
	public static Optional<Entry> resolve(Player player, String id) {
		if (id == null || id.isEmpty()) {
			return Optional.empty();
		}
		if (id.startsWith(Technique.WHEEL_PREFIX)) {
			SwordData sword = SwordArts.get(player);
			return Technique.byId(id.substring(Technique.WHEEL_PREFIX.length())).filter(sword::knows)
					.map(t -> new Entry(id, t.displayName(), t.style().color()));
		}
		MagicData data = MagicState.get(player);
		return data.spell(id).map(s -> new Entry(id, s.displayName(), s.element().color()));
	}

	/** Les ids rangés par le joueur (toujours huit, vides compris). */
	public static List<String> slots(Player player) {
		List<String> stored = player.getAttachedOrElse(MkAttachments.WHEEL, List.of());
		List<String> slots = new ArrayList<>();
		for (int i = 0; i < SLOTS; i++) {
			slots.add(i < stored.size() ? stored.get(i) : "");
		}
		return slots;
	}

	/** Les huit cases à montrer : celles du joueur, ou par défaut ses premiers sorts et techniques. */
	public static List<Optional<Entry>> entries(Player player) {
		List<Optional<Entry>> entries = new ArrayList<>();
		List<String> slots = slots(player);
		boolean empty = slots.stream().allMatch(String::isEmpty);
		List<Entry> defaults = available(player);
		for (int i = 0; i < SLOTS; i++) {
			entries.add(empty
					? (i < defaults.size() ? Optional.of(defaults.get(i)) : Optional.empty())
					: resolve(player, slots.get(i)));
		}
		return entries;
	}

	/** Prépare ce que la case contient : le sort à lancer, ou la technique d'épée. */
	public static void choose(Player player, Entry entry) {
		if (entry.technique()) {
			ClientPlayNetworking.send(new MkNetwork.SelectTechnique(entry.id().substring(Technique.WHEEL_PREFIX.length())));
		} else {
			ClientPlayNetworking.send(new MkNetwork.SelectSpell(entry.id()));
		}
		player.sendOverlayMessage(entry.name().copy().withColor(entry.color()));
	}

	/**
	 * La case visée par la souris, à (dx, dy) du centre de la roue (y vers le bas), ou -1 si la souris
	 * est trop près du centre. La case 0 est en haut, et l'on tourne dans le sens des aiguilles d'une montre.
	 */
	public static int slotAt(double dx, double dy, int slots, double deadZone) {
		if (dx * dx + dy * dy < deadZone * deadZone) {
			return -1;
		}
		double angle = Math.atan2(dx, -dy);
		return Math.floorMod((int) Math.round(angle / (2 * Math.PI / slots)), slots);
	}

	/** Le centre de la case i, sur un cercle de ce rayon (même repère que {@link #slotAt}). */
	public static double[] slotCenter(int i, int slots, double radius) {
		double angle = i * 2 * Math.PI / slots;
		return new double[] {Math.sin(angle) * radius, -Math.cos(angle) * radius};
	}
}
